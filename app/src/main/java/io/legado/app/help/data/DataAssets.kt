package io.legado.app.help.data

import io.legado.app.core.data.health.DataHealthProbe
import io.legado.app.core.data.source.AssetResolver
import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.data.source.ManifestCatalog
import io.legado.app.core.pack.PackManifest
import io.legado.app.core.pack.PackStore
import io.legado.app.core.pack.wire.PackAssetSource
import io.legado.app.core.pack.wire.PackAssetResolver
import io.legado.app.core.pack.wire.PackWired
import io.legado.app.core.pack.wire.PackWiring
import io.legado.app.core.port.ClockPort
import splitties.init.appCtx
import java.io.InputStream

/**
 * 全 App 唯一的「数据资产读取入口」。
 *
 * 为什么要它：`assets/` 里 5.4 GB 语料不可能全塞进 APK（实测 debug 包 2.89 GB，内置闸预算 25MB〔总规格 §4.1，2026-12-18 定稿；旧 160MiB 口径已作废〕），
 * 大语料改为按需安装的数据包；但全仓 67 处 `context.assets.open("...")` 都是直读路径，
 * 一旦目录被排除就会在运行时抛 FileNotFoundException。本件把「包优先、内置回落、缺失可判」收口成一处，
 * 调用点只换一行即可，且缺失时返 null 而不是崩。
 *
 * 读取优先级（[source]，由 core 的 [PackAssetSource] 实现）：
 * 1. 已安装数据包里的成员文件；
 * 2. APK 内置 assets（开箱即用的精选小样、清单、字体、模板等）；
 * 3. 都没有 → 返 null 并计入 [missSnapshot]，供「数据馆」页面提示需要下载哪一片。
 *
 * 线程口径：装配惰性且只做一次；miss 记录加锁，读侧无锁遍历快照。
 * 失败口径：装配任一步异常都回落「只有内置源」的最小链，保证启动不因数据缺件崩在装配段。
 */
object DataAssets {

    /** 缺失路径最多记这么多条：只用于提示与诊断，不做无限增长。 */
    private const val MAX_MISS = 256

    private val missLock = Any()
    private val missed = LinkedHashSet<String>()

    /** 落盘口：包目录与下载临时件都落 `filesDir/pack/...`。 */
    private val disk: FilePackDisk by lazy { FilePackDisk(appCtx.filesDir) }

    /** 内置源：APK assets。 */
    private val builtin: AssetSource by lazy { BuiltinAssetSource(appCtx) }

    /** 清单：`assets/data_packs/manifest.json`；缺件时回落空清单（available=false），不抛。 */
    val manifest: PackManifest by lazy {
        runCatching { PackManifest.load(builtin) }.getOrElse { PackManifest.empty("清单装配异常：${it.message}") }
    }

    /** 已装片索引：`pack/installed.json` 的内存镜像。 */
    val store: PackStore by lazy {
        runCatching {
            PackStore(disk, object : ClockPort {
                override fun nowMillis(): Long = System.currentTimeMillis()
            }, manifest)
        }.getOrElse {
            // 索引建不起来时给一个空盘实现，App 仍可只用内置资产跑起来。
            PackStore(FilePackDisk(appCtx.filesDir), object : ClockPort {
                override fun nowMillis(): Long = System.currentTimeMillis()
            }, PackManifest.empty("索引装配异常"))
        }
    }

    /** core 装配套件：包解析器 + 底层 core 解析器 + 清单目录 + 在场索引 + 卸载钩子；同源同日志。 */
    private val wired: PackWired by lazy {
        PackWiring.buildWired(
            store = store,
            manifest = manifest,
            builtinSource = builtin,
            log = DegradationLog(),
            disk = disk,
        )
    }

    /** 供需要「域 + 名」契约校验的调用方使用（清单里登记过的资产走这条能拿到契约与降级原因）。 */
    val resolver: PackAssetResolver get() = wired.resolver

    /**
     * 体检底层解析器：core [AssetResolver]，与 [resolver] 同一包优先源、同一清单目录、同一降级日志。
     *
     * 委托关系：[resolver] 为主解析器（包归属标注 + 包优先 / 内置回落），本件为被委托的底层件，
     * 只做清单对账四级分级（Healthy / Unlisted / Drifted / Missing）；降级 issue 只由底层件
     * 写进那一套共享日志，外层包装不重复记。体检层直接取本件做全域探测，不另起源、不另起日志。
     */
    val healthResolver: AssetResolver get() = wired.coreResolver

    /** 体检清单目录：`data_manifest.json` 载入结果；缺清单 / 畸形 JSON 回落空目录（available=false），查询落空不抛。 */
    val healthCatalog: ManifestCatalog get() = wired.catalog

    /**
     * 构造体检探针：解析接缝取 [healthResolver]，供数走既有 [source]（包优先、内置回落），
     * 不另起一套资产源。启动链异步把返回值交 `HealthBootstrap.boot(...)`；首轮体检不阻塞启动。
     */
    fun newHealthProbe(): DataHealthProbe = DataHealthProbe(healthResolver, source)

    /** 真正干活的源：包优先、内置回落。 */
    private val source: AssetSource by lazy {
        PackAssetSource(disk, wired.index, builtin)
    }

    /**
     * 打开资产；缺失返 null。
     *
     * 调用方约定：拿到 null 时**不许**当成空文件继续解析，要走「需要下载 / 用内置样本」分支；
     * 这样缺包表现为功能提示，而不是读到空串后解析出一堆空数据。
     */
    fun open(path: String): InputStream? {
        val stream = runCatching { source.open(path) }.getOrNull()
        if (stream == null) recordMiss(path)
        return stream
    }

    /** 资产是否可用（包内或内置）。 */
    fun exists(path: String): Boolean = runCatching { source.exists(path) }.getOrDefault(false)

    /** 资产字节数；取不到返 -1。 */
    fun bytes(path: String): Long = runCatching { source.bytes(path) }.getOrDefault(-1L)

    /**
     * 读整个资产为字节；缺失返 null。
     *
     * 为什么单独给：全仓大量调用是 `assets.open(p).readBytes()`，统一成一次调用能顺手把 miss 记全。
     */
    fun readBytes(path: String): ByteArray? = open(path)?.use { it.readBytes() }

    /** 读整段文本（UTF-8）；缺失返 null。 */
    fun readText(path: String): String? = readBytes(path)?.toString(Charsets.UTF_8)

    /**
     * 列出目录下条目：内置目录 + 已装包里登记在该前缀下的成员文件名，去重排序。
     *
     * 为什么要合并：`assets.list("books")` 决定首启导入哪些书；数据包安装后新书必须能被列出来，
     * 否则下载完成却看不见。
     */
    fun list(dir: String): Array<String> {
        val prefix = if (dir.endsWith("/")) dir else "$dir/"
        val names = LinkedHashSet<String>()
        runCatching { builtinList(dir) }.getOrNull()?.let { names.addAll(it) }
        runCatching {
            for (packId in store.installedIds()) {
                val entry = store.entryOf(packId) ?: continue
                for (member in entry.memberPaths) {
                    if (!member.startsWith(prefix)) continue
                    val rest = member.removePrefix(prefix)
                    val head = rest.substringBefore('/')
                    if (head.isNotEmpty()) names.add(head)
                }
            }
        }
        return names.sorted().toTypedArray()
    }

    /** 内置 assets 目录列举；缺件返空列表。 */
    private fun builtinList(dir: String): List<String> =
        runCatching { appCtx.assets.list(dir)?.toList() ?: emptyList() }.getOrDefault(emptyList())

    /** 最近一次进程内缺失过的资产路径快照（去重、保序、有上限）。 */
    fun missSnapshot(): List<String> = synchronized(missLock) { missed.toList() }

    /** 缺失是否发生过：供数据馆入口点亮红点，不必遍历全表。 */
    fun hasMiss(): Boolean = synchronized(missLock) { missed.isNotEmpty() }

    private fun recordMiss(path: String) {
        synchronized(missLock) {
            if (missed.size >= MAX_MISS) {
                // 超上限时丢最早一条，保留最近的缺失（最近的更能反映当前用户卡在哪）。
                val first = missed.firstOrNull() ?: return
                missed.remove(first)
            }
            missed.add(path)
        }
    }
}
