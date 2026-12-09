package io.legado.app.help.data

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.pack.InstallOutcome
import io.legado.app.core.pack.NetworkState
import io.legado.app.core.pack.PackInstaller
import io.legado.app.core.pack.PackManifest
import io.legado.app.core.pack.PackPlanner
import io.legado.app.core.pack.PackProgress
import io.legado.app.core.pack.PackScheduler
import io.legado.app.core.pack.PackSelection
import io.legado.app.core.pack.PackSpec
import io.legado.app.core.pack.PackStore
import io.legado.app.core.pack.PackTier
import io.legado.app.core.pack.PackVerifier
import io.legado.app.core.pack.PowerState
import io.legado.app.core.pack.RangeDownloader
import io.legado.app.core.pack.StorageGuard
import io.legado.app.utils.getPrefStringSet
import io.legado.app.utils.putPrefStringSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.net.HttpURLConnection
import java.net.URL

/**
 * 数据包列表行：UI 订阅这一份不可变快照渲染，不反向持有下载器 / 安装器状态。
 *
 * @param missing [DataAssets.missSnapshot] 里是否有该片登记的成员路径在场缺失（用于「待补下」提示）。
 * @param title 中文可读名，按 packId 前缀 / 关键字映射；认不出时回落 packId 本身。
 */
data class PackRow(
    val packId: String,
    val tier: PackTier,
    val bytes: Long,
    val installed: Boolean,
    val chosen: Boolean,
    val missing: Boolean,
    val title: String,
)

/**
 * 数据包按需安装的 App 层运行时门面：把 core 的规划 / 下载 / 校验 / 安装 / 索引装配成一处，
 * 供「数据馆」页面直接订阅进度、勾选选择集、跑一批下载或导入本地 zip。
 *
 * 装配口径：
 * - 清单与已装索引复用 [DataAssets]（`DataAssets.manifest` / `DataAssets.store`），
 *   落盘口另建一个 [FilePackDisk]，根目录同为 `filesDir`，与索引落同一块物理分区；
 * - 网络栈用 [HttpTransport]；下载器按 core 构造次序先传 transport 再传 disk；
 * - 选择集持久化在默认 SharedPreferences，重启后 chosen 不丢；
 * - 进度经 [progress] 回填，状态由 core 的 `PackState`（Queued/Downloading/Verifying/Installing/
 *   Done/Failed/Cancelled）区分，本层不另造状态机。
 *
 * 失败口径：每个 public 方法都有显式返回值表达失败，不抛穿透、不把失败记成成功；
 * 最近一次失败原因留在 [lastError]，供 UI 提示。
 */
object PackRuntime {

    /**
     * 数据包下载根地址。
     *
     * 换分发地址只改这一处：文件名由调度侧按 `<packId>.zip` 拼在末尾，core 不拼域名。
     */
    private const val BASE_DOWNLOAD_URL: String =
        "https://github.com/bqdlz676/legado/releases/download/data-packs-v1/"

    /** 选择集持久化键位；与其它偏好分键，不共用。 */
    private const val PREF_CHOSEN: String = "pack_chosen_ids"

    /** 一批下载总预算 60 MiB：下载期 .part 与解包 staging 短暂共存，由 StorageGuard 再 ×2 预检。 */
    private const val BATCH_BUDGET_BYTES: Long = 60L * 1024L * 1024L

    /**
     * 下载临时件相对路径前缀，与 core `PackLayout.part(packId)` 同一口径。
     * 说明：core 的 `PackLayout` 是 `:core` 模块 internal，App 层不能直引符号，
     * 这里镜像其相对路径常量；core 一旦把布局常量公开，应改回直引以消除双份字符串。
     */
    private const val PART_ROOT: String = "pack"

    /** 落盘口：根目录 filesDir，与 [DataAssets] 的包目录同一物理分区。 */
    private val disk: FilePackDisk by lazy { FilePackDisk(appCtx.filesDir) }

    /** 清单：复用 [DataAssets] 的资产清单；缺件时它已回落空清单，本层不再兜底造一份。 */
    private val manifest: PackManifest get() = DataAssets.manifest

    /** 已装片索引：复用 [DataAssets.store]，卸载 / 登记都走同一索引。 */
    private val store: PackStore get() = DataAssets.store

    /** 网络传输缝实现；连接 / 读超时见 [HttpTransport]。 */
    private val transport: HttpTransport by lazy { HttpTransport() }

    /** 临时件 → 校验 → 原子落位安装器。 */
    private val installer: PackInstaller by lazy {
        PackInstaller(disk, PackVerifier(disk), store, DegradationLog())
    }

    /** 断点续传下载器：构造次序为 transport 在前、disk 在后（core 口径）。 */
    private val downloader: RangeDownloader by lazy {
        RangeDownloader(transport, disk)
    }

    /** 规划器：空间预检走本层 disk，总预算按 [BATCH_BUDGET_BYTES] 封顶，单片预算用 core 默认 40 MiB。 */
    private val planner: PackPlanner by lazy {
        PackPlanner(StorageGuard(disk), BATCH_BUDGET_BYTES)
    }

    /** 用户显式选中的 packId 集合；初始化时从持久化偏好读回。 */
    private val chosen: MutableSet<String> = loadPersistedChosen()

    /** 当前选择快照；不可变，换人经 [PackScheduler.updateSelection] 注入。 */
    private var selection: PackSelection = PackSelection(chosen = chosen.toSet())

    private val _progress: MutableStateFlow<PackProgress?> = MutableStateFlow(null)

    /** 批次 / 单片进度快照流；core 每推进一步回填一份，UI 只订阅不改内部状态。 */
    val progress: StateFlow<PackProgress?> = _progress.asStateFlow()

    @Volatile
    private var lastErrorInternal: String? = null

    /** 探测结果缓存；null 表示本轮尚未探过。缓存口径见 [probeSource]。 */
    private var probeCache: PackSourceVerdict? = null

    /** 缓存写入时间戳（epoch 毫秒）；配合 TTL 判断是否复用旧判定。 */
    private var probeCacheAtMs: Long = 0L

    /** 最近一次失败原因；null 表示上一次操作未见失败。 */
    val lastError: String? get() = lastErrorInternal

    /** 批次编排器：惰性装配；url 由本层按 packId 解析，内核不拼分发域名。 */
    private val scheduler: PackScheduler by lazy {
        PackScheduler(
            manifest = manifest,
            planner = planner,
            downloader = downloader,
            installer = installer,
            store = store,
            urlOf = { spec -> packUrl(spec) },
            onProgress = { progress -> _progress.value = progress },
            degradationLog = DegradationLog(),
            selection = selection,
        )
    }

    /** 列表行快照：按清单原始次序；已装 / 选中 / 缺失都从现有索引与 miss 快照现算。 */
    fun rows(): List<PackRow> = manifest.specs.map { spec ->
        PackRow(
            packId = spec.packId,
            tier = spec.tier,
            bytes = spec.bytes,
            // P0 片（字符层 / 日历 / 星宿 / 专题）按数据包分层契约第 21 行是随 APK 内置的；
            // 若照索引判「未装」，用户会为同一批文件再下一次十几兆。故 P0 一律按可用口径呈现。
            installed = spec.tier == PackTier.P0 || store.isInstalled(spec.packId),
            chosen = selection.isChosen(spec.packId),
            missing = DataAssets.missSnapshot().any { it in spec.memberPaths },
            title = titleOf(spec.packId),
        )
    }

    /**
     * 勾选 / 撤选一片；立即落盘并把新选择注入编排器。
     * 正在批内被撤选的片由下载器取消探针在下一块边界停流，断点保留；新选中的片随下一批生效。
     */
    fun setChosen(packId: String, chosen: Boolean) {
        if (chosen) this.chosen.add(packId) else this.chosen.remove(packId)
        persistChosen()
        selection = selection.copy(chosen = this.chosen.toSet())
        scheduler.updateSelection(selection)
    }

    /**
     * 跑一批：规划 → 逐片下载安装；阻塞链路在 IO 调度器上执行。
     *
     * @return 人对人可读的一句话结论；失败片的原因汇总进 [lastError]，不把失败吞成成功。
     */
    suspend fun runOnce(): String = withContext(Dispatchers.IO) {
        lastErrorInternal = null
        val result = scheduler.runBatch(snapshotNetwork(), snapshotPower())

        if (result.failed.isNotEmpty()) {
            lastErrorInternal = result.failed.entries.joinToString("；") { "${it.key}: ${it.value}" }
            val done = result.completed.size
            val fail = result.failed.size
            return@withContext buildString {
                append("完成 $done 个，失败 $fail 个")
                if (result.cancelled.isNotEmpty()) append("，取消 ${result.cancelled.size} 个")
                append("：")
                append(result.failed.entries.joinToString("；") { "${it.key}（${it.value}）" })
            }
        }
        if (result.completed.isNotEmpty()) {
            return@withContext "已安装 ${result.completed.size} 个数据包：${result.completed.joinToString("、")}"
        }
        if (result.cancelled.isNotEmpty()) {
            return@withContext "已取消 ${result.cancelled.size} 个（断点保留，下次选中可续传）"
        }
        if (result.deferred.isNotEmpty()) {
            val firstReason = result.deferred.values.firstOrNull().orEmpty()
            return@withContext "本轮无可下载包：$firstReason"
        }
        "没有需要下载的数据包"
    }

    /**
     * 前置探一次分发源基址可达性；结果按 TTL 缓存，页面驻留内连点不重复发 HEAD。
     *
     * 口径：只做轻量状态码判定，不开下载流、不改选择集；真正下载链仍由 [runOnce] 走既有 Range 续传。
     * 探测缝（HEAD 请求 / 时钟）交给 [PackSourceProbe] 注入，本方法只做生产装配与缓存收口。
     */
    suspend fun probeSource(): PackSourceVerdict = withContext(Dispatchers.IO) {
        probeCache?.takeIf { withinProbeCache(it, probeCacheAtMs) }?.let { return@withContext it }
        val probe = PackSourceProbe(
            fetchHead = { url -> headStatus(url) },
            clockMs = { System.currentTimeMillis() },
        )
        val verdict = probe.probe(BASE_DOWNLOAD_URL)
        probeCache = verdict
        probeCacheAtMs = System.currentTimeMillis()
        verdict
    }

    /**
     * 缓存是否仍在有效期：确定结论长缓存，瞬时结论短缓存。
     * 为什么分两档：未发布 / 下线 / 可达不会几秒内翻转，长缓存挡重复探测；超时 / 服务异常可能随网络恢复，
     * 短缓存既挡连点风暴，又不让用户卡在旧失败结论上。
     */
    private fun withinProbeCache(verdict: PackSourceVerdict, atMs: Long): Boolean {
        val ttl = when (verdict) {
            PackSourceVerdict.Timeout, PackSourceVerdict.NetworkError -> PROBE_CACHE_TRANSIENT_MS
            else -> PROBE_CACHE_DEFINITIVE_MS
        }
        return System.currentTimeMillis() - atMs < ttl
    }

    /**
     * HEAD 探一次地址并回状态码；任何异常向上抛，由 [PackSourceProbe] 收口为 NetworkError。
     *
     * 只取状态码不取响应体；finally 断连避免句柄泄漏。建连 / 读超时小于探测总预算，
     * 单轮不挂死槽位，超时归类交探测层判定。
     */
    private fun headStatus(url: String): Int {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = HEAD_PROBE_CONNECT_TIMEOUT_MS
            readTimeout = HEAD_PROBE_READ_TIMEOUT_MS
            instanceFollowRedirects = true
            requestMethod = "HEAD"
        }
        return try {
            conn.responseCode
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 本地 zip 导入：把所选文件拷成安装器读取的 `.part` 临时件，再交 [installer.install]。
     *
     * 成功口径：安装器校验 / 解包 / rename 全过后自行清掉 `.part`，索引登记。
     * 失败口径：清单未登记、文件读不出、写不进临时件或校验不通过都返回带原因的结论，
     * 原因留 [lastError]；失败临时件由安装器按口径清理，不静默吞掉。
     *
     * @return 人对人可读的导入结论；异常不抛穿透。
     */
    suspend fun importLocal(packId: String, uri: Uri): String = withContext(Dispatchers.IO) {
        lastErrorInternal = null
        val spec = manifest.specOf(packId)
            ?: return@withContext "导入失败：清单未登记 $packId，无法校验摘要与成员"

        val partPath = partPath(packId)
        // 清掉上一轮残留的半截 .part，避免把旧临时件当成本次源包解包。
        disk.delete(partPath)

        if (!copyUriToPart(uri, partPath)) {
            lastErrorInternal = "本地包拷贝失败：$packId 无法读取所选文件或写入临时件"
            return@withContext "导入失败：无法读取所选文件（$packId）"
        }

        when (val outcome = installer.install(spec)) {
            is InstallOutcome.Done -> "本地包已安装：$packId"
            is InstallOutcome.Failed -> {
                lastErrorInternal = outcome.reason
                "安装失败：$packId（${outcome.reason}）"
            }
            is InstallOutcome.Cancelled -> {
                lastErrorInternal = outcome.reason
                "导入已取消：$packId（${outcome.reason}）"
            }
        }
    }

    /**
     * 卸载一片：摘索引、删正式目录与残留临时件 / 暂存目录。
     *
     * @return true 表示索引里确有该片并已卸载；false 表示未登记，什么都没动。
     */
    fun uninstall(packId: String): Boolean = store.uninstall(packId)

    /** 片地址：根地址 + `<packId>.zip`；换分发地址只改 [BASE_DOWNLOAD_URL]。 */
    private fun packUrl(spec: PackSpec): String = "$BASE_DOWNLOAD_URL${spec.packId}.zip"

    /** `.part` 临时件相对路径；与 core `PackLayout.part(packId)` 同口径（见 [PART_ROOT] 注释）。 */
    private fun partPath(packId: String): String = "$PART_ROOT/$packId.part"

    /** 把 contentResolver 输入流分块拷进 `.part`；成功 true，读 / 写失败 false 并留原因。 */
    private fun copyUriToPart(uri: Uri, partPath: String): Boolean {
        val source = runCatching { appCtx.contentResolver.openInputStream(uri) }.getOrNull()
            ?: return false
        val sink = disk.openWrite(partPath)
        if (sink == null) {
            runCatching { source.close() }
            return false
        }
        return runCatching {
            source.use { input ->
                sink.use { out ->
                    val buf = ByteArray(COPY_BUFFER)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                }
            }
            true
        }.getOrElse { error ->
            lastErrorInternal = "本地包拷贝异常：${error.message ?: error.javaClass.simpleName}"
            false
        }
    }

    /** 读回持久化选择集；偏好缺失 / 损坏 / 类型不符回落空集（一片未选，不默认全量）。 */
    private fun loadPersistedChosen(): MutableSet<String> = runCatching {
        appCtx.getPrefStringSet(PREF_CHOSEN, null)?.toMutableSet()
    }.getOrNull() ?: mutableSetOf()

    /** 选择集落盘；写盘失败不回滚内存结论，下次启动以偏好为准重建。 */
    private fun persistChosen() {
        runCatching { appCtx.putPrefStringSet(PREF_CHOSEN, chosen.toMutableSet()) }
    }

    /** 网络时机快照：在线与否 + 是否 WiFi；读不到能力信息时按离线保守口径。 */
    private fun snapshotNetwork(): NetworkState {
        val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        var online = false
        var wifi = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val network = cm?.activeNetwork
            val caps = network?.let {
                runCatching { cm.getNetworkCapabilities(it) }.getOrNull()
            }
            online = caps != null && (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                )
            wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        } else {
            @Suppress("DEPRECATION")
            val info = cm?.activeNetworkInfo
            @Suppress("DEPRECATION")
            online = info?.isConnected == true
            @Suppress("DEPRECATION")
            wifi = info?.type == ConnectivityManager.TYPE_WIFI
        }
        return NetworkState(online = online, wifi = wifi)
    }

    /** 电量时机快照：是否充电 + 电量百分比；读不到 sticky 广播时按 50% 未充电保守口径。 */
    private fun snapshotPower(): PowerState {
        val battery = runCatching {
            appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val percent = if (level < 0) {
            50
        } else {
            (level * 100 / scale.coerceAtLeast(1)).coerceIn(0, 100)
        }
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL || plugged != 0
        return PowerState(charging = charging, batteryPercent = percent)
    }

    /**
     * packId → 中文可读名；按关键字分段匹配，认不出回落原 packId。
     * 关键字顺序先细后粗：en-dict 归词典、map/geo 归地图、people/entity 归人物。
     */
    private fun titleOf(packId: String): String {
        val id = packId.lowercase()
        val label = when {
            id.contains("books") -> "古籍全库"
            id.contains("map") || id.contains("geo") -> "地图"
            id.contains("people") || id.contains("entity") -> "人物"
            id.contains("dict") || id.contains("lexicon") -> "词典"
            id.contains("poetry") -> "诗词"
            id.contains("reading") -> "阅读语料"
            id.contains("builtin") -> "内置基础"
            id.contains("core") -> "内核基础"
            else -> null
        }
        return label ?: packId
    }

    /** 本地导入拷贝块 8 KiB：与下载 / 解包块口径一致，内存占用封顶。 */
    private const val COPY_BUFFER: Int = 8 * 1024

    /** 确定结论（可达 / 未发布 / 永久下线）缓存时长：页面驻留内复用，不随每次点击重探。 */
    private const val PROBE_CACHE_DEFINITIVE_MS: Long = 30L * 1000L

    /** 瞬时结论（超时 / 服务异常）缓存时长：只挡连点风暴，网络恢复后下次点击即可重探。 */
    private const val PROBE_CACHE_TRANSIENT_MS: Long = 5L * 1000L

    /** HEAD 探测建连超时：小于探测总预算 2500ms，避免单轮挂死下载槽位。 */
    private const val HEAD_PROBE_CONNECT_TIMEOUT_MS: Int = 1_500

    /** HEAD 探测读超时：只取状态码不读响应体，阈值与建连超时对齐。 */
    private const val HEAD_PROBE_READ_TIMEOUT_MS: Int = 1_500
}
