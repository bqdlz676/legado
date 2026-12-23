package io.legado.app.ui.map.globe.astro.data

import android.content.res.AssetManager
import io.legado.app.constant.AppLog
import io.legado.app.data.entities.ConstellationLineEntity
import io.legado.app.ui.map.globe.astro.layer.FieldEntry
import java.io.File

/**
 * 星表懒加载门面（接线层，§十二.5）：`assets/astro/stars.csv` → [StarCatalog.fromAssets]
 * → [StarStore]，进程内只解析一次；帧循环只读缓存引用，不在每帧重建目录数组。
 *
 * 〔解析线程口径〕首次 [get] 不在主线程同步解析 CSV（8900+ 行 ×4 表会卡首帧）；
 * 解析落到守护后台线程，未就绪期间 [get] 返回占位目录，宿主轮询再次取用回填真值。
 *
 * 〔失败口径（§七.6、§十三.1）〕assets 缺失 / 损坏 / 零行时，[StarCatalog.fromAssets]
 * 已收敛为 `isPlaceholder = true` 的空目录；本门面照样包成 [StarStore] 缓存住，渲染器
 * 见到占位标志回落种子 9173 程序化散点 + 示意横幅，绝不向上抛、绝不每帧重试重建。
 *
 * 〔不持有 Context〕只吃应用级 [AssetManager] 资源句柄，不存 Activity / Context 引用；
 * DAO 一律传空：关系路径（星官成员 / 分野反查）回落内置 CSV 解析表或空列表不崩，
 * Room 注入留 AppDatabase 接线单（见交接项），本单不新建全局可变单例持有 Activity。
 */
object StarStoreProvider {

    @Volatile
    private var cached: StarStore? = null

    /** 未就绪占位实例：进程内共享同一空 store，轮询不再每拍新建占位目录与关系表。 */
    @Volatile
    private var placeholder: StarStore? = null

    @Volatile
    private var attempted: Boolean = false

    /** 后台解析线程句柄；null = 未启动或已失效。AssetManager 句柄可跨线程只读。 */
    @Volatile
    private var parseThread: Thread? = null

    /**
     * 金字塔缓存根目录（B 件错误态可注入入口）。生产由宿主注入
     * `File(context.filesDir, "astro/pyramid")`；纯 JVM 单测可把临时坏片目录赋给本字段，
     * 触发链据此构造 Corrupt 片并出错误帧。null = 未注入，金字塔层回 Missing，不抛。
     */
    @Volatile
    var pyramidCacheDir: File? = null

    /**
     * 金字塔远程片源基址（宿主 / 配置层可覆盖；null = 纯本地缓存，缺片直接 Missing）。
     *
     * 默认指向仓库 raw 发布目录。基址属部署侧关切（回滚 / tag / 镜像源都要改它），故挂在
     * 本接线门面而不是数据层 [StarCatalog]：目录层不硬编码分支，避免旧包取到错片；换源 / 自测
     * 在首次 [get] 之前覆盖本字段即可，注入动作发生在宿主装配期。
     */
    @Volatile
    var pyramidRemoteBase: String? = DEFAULT_PYRAMID_REMOTE_BASE

    private val lock = Any()

    /**
     * 取星表；缓存就绪直接返回真值，未就绪先起后台解析并返回占位目录，宿主轮询回填。
     * @param assets Compose 侧 `LocalContext.current.assets`；null 时目录进占位态。
     */
    fun get(assets: AssetManager?): StarStore {
        cached?.let { return it }
        ensureParseStarted(assets)
        // 占位结果进程内复用：空目录 / 空关系表逐拍不变，重复构造只添分配不添信息。
        return placeholder ?: placeholderStore().also { placeholder = it }
    }

    /** 后台解析未启动则起守护线程；已在跑 / 已缓存则不重复起，避免重复读表建索引。 */
    private fun ensureParseStarted(assets: AssetManager?) {
        synchronized(lock) {
            cached?.let { return }
            parseThread?.let { if (it.isAlive) return }
            val handle = assets
            parseThread = Thread({
                val store = buildStore(handle)
                synchronized(lock) {
                    cached = store
                    attempted = true
                }
            }, "star-store-parse").apply { isDaemon = true; start() }
        }
    }

    /** 后台线程内装配目录：目录解析 + 分野 / 成员 / 连线三张内置表，全部在 IO 侧完成。 */
    private fun buildStore(assets: AssetManager?): StarStore {
        val catalog = StarCatalog.fromAssets(assets)
        // 接线期把当前远程基址带进目录层；目录层自身不持有默认分支地址。
        catalog.pyramidRemoteBase = pyramidRemoteBase
        val entries = loadFieldEntries(assets)
        val members = loadMemberMap(assets)
        val lines = loadConstellationLines(assets)
        return StarStore(catalog, null, null, null, entries, members, emptyList(), lines)
    }

    /** 未就绪占位目录：空目录 + 空关系表；渲染器见 isPlaceholder 回落种子散点，不崩。 */
    private fun placeholderStore(): StarStore {
        val catalog = StarCatalog.fromAssets(null)
        return StarStore(catalog, null, null, null, emptyList(), emptyMap(), emptyList(), emptyList())
    }

    /** 错误态重试：清掉缓存与已试标志，下次 [get] 重新解析内置表（§七.7 一次性提示可重试）。 */
    fun invalidate() {
        synchronized(lock) {
            cached = null
            attempted = false
            parseThread = null
            placeholder = null
        }
    }

    /** 是否已尝试过加载（占位态也算已尝试；状态面 / 自检报告用）。 */
    fun hasAttempted(): Boolean = attempted

    /** 解析分野表；读不出 / 缺列时回落空列表，不抛。 */
    private fun loadFieldEntries(assets: AssetManager?): List<FieldEntry> {
        if (assets == null) return emptyList()
        return try {
            assets.open("astro/field_allocations.csv").bufferedReader().useLines { lines ->
                val out = ArrayList<FieldEntry>()
                var header = true
                for (line in lines) {
                    if (header) { header = false; continue }
                    if (line.isBlank()) continue
                    val f = line.split(',')
                    if (f.size < 5) continue
                    out += FieldEntry(
                        asterismCode = f[0],
                        regionName = f[1],
                        stateName = f[2].ifBlank { null },
                        source = f[3].ifBlank { null },
                        isVariant = f[4].trim().equals("True", ignoreCase = true),
                    )
                }
                out
            }
        } catch (e: Exception) {
            runCatching { AppLog.put("分野表解析失败，回落空表", e) }
            emptyList()
        }
    }

    /**
     * 解析星官锚点成员表：星官内码 → 成员星主键列表；读不出回落空表。
     * 表头按契约列名定位（切片-26:230）：asterismId / memberIndex / starId /
     * linkToNext / source / confidence；种子期 asterismId 存星官内码。
     */
    private fun loadMemberMap(assets: AssetManager?): Map<String, List<Long>> {
        if (assets == null) return emptyMap()
        return try {
            val map = HashMap<String, MutableList<Long>>()
            assets.open("astro/asterism_members.csv").bufferedReader().useLines { lines ->
                var header: List<String>? = null
                var codeCol = 0
                var starCol = 1
                for (line in lines) {
                    if (line.isBlank()) continue
                    val f = line.split(',')
                    if (header == null) {
                        header = f
                        codeCol = f.indexOf("asterismId").let { if (it >= 0) it else 0 }
                        starCol = f.indexOf("starId").let { if (it >= 0) it else 1 }
                        continue
                    }
                    if (f.size <= maxOf(codeCol, starCol)) continue
                    val starId = f[starCol].toLongOrNull() ?: continue
                    map.getOrPut(f[codeCol]) { ArrayList() }.add(starId)
                }
            }
            map
        } catch (e: Exception) {
            runCatching { AppLog.put("星官成员表解析失败，回落空表", e) }
            emptyMap()
        }
    }

    /**
     * 解析西方 88 星座参考连线：`astro/constellation_lines.csv`（fromStarId / toStarId /
     * constellationId / style）。读不出 / 缺列回落空表，不抛；线端星主键查不到目录时由线框
     * 层 `findPos` 跳过，不在解析期丢弃。
     */
    private fun loadConstellationLines(assets: AssetManager?): List<ConstellationLineEntity> {
        if (assets == null) return emptyList()
        return try {
            assets.open("astro/constellation_lines.csv").bufferedReader().useLines { lines ->
                val out = ArrayList<ConstellationLineEntity>()
                var headerSkipped = false
                for (line in lines) {
                    if (!headerSkipped) { headerSkipped = true; continue }
                    if (line.isBlank()) continue
                    val f = line.split(',')
                    if (f.size < 3) continue
                    val from = f[0].toLongOrNull() ?: continue
                    val to = f[1].toLongOrNull() ?: continue
                    out += ConstellationLineEntity(
                        fromStarId = from,
                        toStarId = to,
                        constellationId = f[2],
                        style = f.getOrElse(3) { "constellation" },
                    )
                }
                out
            }
        } catch (e: Exception) {
            runCatching { AppLog.put("西方星座连线解析失败，回落空表", e) }
            emptyList()
        }
    }

    /**
     * 默认发布片基址：仓库 `data/pyramid/` 的只读公开 raw 端点，不带 token、不写仓库。
     * 回滚旧分支 / 走 tag / 换镜像源时必须覆盖 [pyramidRemoteBase]，故默认值只在本接线层
     * 出现，数据层 [StarCatalog] 不硬编码分支。
     */
    const val DEFAULT_PYRAMID_REMOTE_BASE: String =
        "https://raw.githubusercontent.com/bqdlz676/legado/main/data/pyramid"
}
