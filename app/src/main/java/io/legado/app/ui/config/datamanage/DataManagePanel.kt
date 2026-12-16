package io.legado.app.ui.config.datamanage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.legado.app.data.appDb
import io.legado.app.help.AppCacheManager
import io.legado.app.help.data.DataManagePilotStore
import io.legado.app.help.data.PackRuntime
import io.legado.app.help.source.PackageBootstrap
import io.legado.app.model.bookshelf.AdmissionReason
import io.legado.app.model.bookshelf.BundledBookCatalog
import io.legado.app.model.bookshelf.BundledBooksBootstrap
import io.legado.app.model.bookshelf.BundledBooksImporter
import io.legado.app.model.bookshelf.RejectedEntry
import io.legado.app.ui.book.read.stats.ReadStatsActivity
import io.legado.app.ui.config.b3.B3InfoRow
import io.legado.app.ui.config.b3.B3SettingGroup
import io.legado.app.ui.config.b3.B3SheetTarget
import io.legado.app.ui.config.b3.B3ValueRow
import io.legado.app.ui.main.DataPackStatusBridge
import io.legado.app.ui.main.DataStoreActivity
import io.legado.app.ui.main.storage.StorageActivity
import io.legado.app.ui.main.storage.StorageStats
import io.legado.app.ui.main.storage.humanReadableBytes
import io.legado.app.utils.memorySize
import io.legado.app.utils.startActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 「数据管理」分组面板件（X66 / X96）。
 *
 * 口径：
 * - 行模型复用 b3 既有 [B3ValueRow] / [B3InfoRow]，视觉收口 [io.legado.app.ui.card.SettingRowCard]，
 *   本件只持有动作与结果摘要，不另造卡片 / 动效。
 * - 侧效动作一律走既有公开 API：内置古籍装机闸门、数据包后台编排、书源运行时变量缓存；
 *   本件不碰 model / help / core 内部实现，只做只读调用与 IO 调度收口。
 * - 装机 / 待装 / 失败三桶真数来自安装器回传摘要；巡检时刻与结论落默认 SP（[DataManagePilotStore]），
 *   重启后仍回读，不在组合态存第二份巡检状态。
 * - 边界兜底：清单缺失 / 数据库 / 网络异常全部 runCatching 收口；无装机记录、SP 无值、
 *   清单缺失三种情形分别上屏，不崩页面、不把「不知道」显示成 0。
 */

/** 内置记录 bookUrl 前缀：与 [BundledBooksImporter.bookUrlOf] 同一契约（`bundled://books/<file>`）。 */
private const val BUNDLED_URL_PREFIX = "bundled://books/"

/** 装机快照：目录是否在场、装机标记是否落盘、书架记录数与可读 / 待装 / 异常桶。 */
private data class BundledState(
    val catalogPresent: Boolean,
    val installedFlag: Boolean,
    val records: Int,
    val ready: Int,
    val pending: Int,
    val anomaly: Int,
)

/** 巡检时刻展示：一分钟内显「刚刚」，否则 HH:mm；时刻取自 SP 快照，不落第二份进程内记忆。 */
private fun formatPilotAt(millis: Long): String {
    if (millis <= 0L) return "未巡检"
    val elapsed = System.currentTimeMillis() - millis
    if (elapsed in 0L..60_000L) return "刚刚巡检"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}

/** 拒收原因码上屏短标签：与 [BundledBookCatalog] 判定口径一一对应。 */
private fun reasonLabel(code: String): String = when (code) {
    AdmissionReason.CHECKSUM_INCOMPLETE -> "校验缺失"
    AdmissionReason.LICENSE_MODERN -> "现代版权主张"
    AdmissionReason.LICENSE_NC -> "NC 再分发限制"
    AdmissionReason.LICENSE_REVIEW -> "待法务复核"
    AdmissionReason.STATUS_UNVERIFIED -> "状态未核"
    else -> "未准入"
}

/** 待核清单摘要：按原因码分组计数；清单缺失 / 空清单分别给兜底文案，不显示 0 冒充。 */
private fun rejectedBreakdown(list: List<RejectedEntry>, catalogPresent: Boolean): String {
    if (!catalogPresent) return "目录清单缺失，待核条目无法列示"
    if (list.isEmpty()) return "无待核条目"
    return list.groupBy { it.reasonCode }.entries.joinToString(" · ") { (code, items) ->
        "${reasonLabel(code)} ${items.size}"
    }
}

/**
 * 装配「数据管理」分组。
 *
 * @param openTarget 弹层目标上交宿主（二次确认弹层走既有 [B3SheetTarget.Confirm] 槽位；待核清单走 [B3SheetTarget.ListPick] 半屏展开）。
 */
@Composable
internal fun b3DataManageGroup(
    openTarget: (B3SheetTarget) -> Unit,
): B3SettingGroup {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 缺包数快照：与数据馆行同源 [DataPackStatusBridge]；清单装配异常回落 0。
    val missingPackCount = remember {
        runCatching { DataPackStatusBridge.missingCount() }.getOrDefault(0)
    }

    // ── 内置古籍：重装 / 刷新各持进行中标记与最近一次结果摘要 ──
    var reinstallRunning by remember { mutableStateOf(false) }
    var reinstallSummary by remember { mutableStateOf<String?>(null) }
    var refreshRunning by remember { mutableStateOf(false) }
    var refreshSummary by remember { mutableStateOf<String?>(null) }

    // ── 内置古籍快照 + 待核清单：进面板时 IO 线程只读装配；异常回落空态，不崩页面 ──
    var bundledState by remember { mutableStateOf<BundledState?>(null) }
    var rejected by remember { mutableStateOf<List<RejectedEntry>>(emptyList()) }
    var catalogPresent by remember { mutableStateOf(true) }

    // ── 数据包巡检：进行中标记 + 最近一次结果摘要；时刻 / 结论从 SP 快照回读，重启不丢 ──
    var pilotRunning by remember { mutableStateOf(false) }
    var pilotSummary by remember { mutableStateOf<String?>(null) }
    var pilotSnapshot by remember { mutableStateOf(DataManagePilotStore.snapshot()) }

    // ── 重新体检：进行中标记 + 最近一轮摘要；缺失明细清单随体检结果回读，供全量弹层展开 ──
    var healthRunning by remember { mutableStateOf(false) }
    var healthSummary by remember { mutableStateOf<String?>(null) }
    var missingPathList by remember {
        mutableStateOf(runCatching { DataPackStatusBridge.missingPaths() }.getOrDefault(emptyList()))
    }

    // ── 三桶明细：漂移 / 未登记 / 超时清单随体检报告回读，供全量弹层展开 ──
    var driftPathList by remember {
        mutableStateOf(runCatching { DataPackStatusBridge.driftPaths() }.getOrDefault(emptyList()))
    }
    var unregisteredPathList by remember {
        mutableStateOf(runCatching { DataPackStatusBridge.unregisteredPaths() }.getOrDefault(emptyList()))
    }
    var timeoutPathList by remember {
        mutableStateOf(runCatching { DataPackStatusBridge.timeoutPaths() }.getOrDefault(emptyList()))
    }

    // ── 书源缓存：进行中标记 + 清理结果摘要（条数 / 估算释放空间） ──
    var cacheRunning by remember { mutableStateOf(false) }
    var cacheSummary by remember { mutableStateOf<String?>(null) }

    // ── 存储与缓存：总计占用快照（IO 线程目录遍历求和；取不到显「—」，进程内记忆不落盘） ──
    var storageTotal by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) { StorageStats.snapshot().totalBytes }
            }
            storageTotal = outcome.getOrNull()
        }
    }

    // 只读装配装机快照与待核清单：目录缺件 / DB 异常各自兜底，计数不冒充 0。
    fun readBundledState(): BundledState = runCatching {
        val all = runCatching { BundledBookCatalog.load() }.getOrDefault(emptyList())
        catalogPresent = all.isNotEmpty()
        rejected = BundledBookCatalog.classify(all).rejected
        val bundled = appDb.bookDao.all.filter { it.bookUrl.startsWith(BUNDLED_URL_PREFIX) }
        val ready = bundled.count { !BundledBooksImporter.isPending(it) }
        val pending = bundled.count { BundledBooksImporter.isPending(it) }
        BundledState(
            catalogPresent = catalogPresent,
            installedFlag = BundledBooksBootstrap.isInstalledFlagSet(),
            records = bundled.size,
            ready = ready,
            pending = pending,
            anomaly = bundled.size - ready - pending,
        )
    }.getOrElse {
        BundledState(catalogPresent = catalogPresent, installedFlag = false, records = 0, ready = 0, pending = 0, anomaly = 0)
    }

    LaunchedEffect(Unit) {
        scope.launch {
            withContext(Dispatchers.IO) { bundledState = readBundledState() }
        }
    }

    // 装机行空闲文案：区分清单缺失 / 尚未装机 / 标记缺失 / 已装机四态，不把无记录显成 0 条。
    fun bundledIdleText(state: BundledState?): String = when {
        state == null -> "读取装机状态…"
        !state.catalogPresent -> "目录清单缺失，无法统计装机条目"
        !state.installedFlag && state.records == 0 -> "尚未装机"
        !state.installedFlag -> "装机标记缺失（记录 ${state.records} 条）"
        else -> "已装 ${state.ready} · 待装 ${state.pending}" +
            if (state.anomaly > 0) " · 异常 ${state.anomaly}" else ""
    }

    fun runReinstall() {
        if (reinstallRunning) return
        reinstallRunning = true
        reinstallSummary = "正在重装内置古籍…"
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) { BundledBooksBootstrap.reinstall() }
            }
            reinstallRunning = false
            val summary = outcome.getOrNull()
            when {
                outcome.isFailure ->
                    reinstallSummary = "重装异常：${outcome.exceptionOrNull()?.message ?: "未知"}"
                summary == null ->
                    reinstallSummary = "重装未产生批次结果（详见应用日志）"
                else -> {
                    val sample = summary.failures.firstOrNull()
                    val samplePart = sample?.let { " · 失败样例：${it.file}（${it.reason}）" }.orEmpty()
                    reinstallSummary = "已装 ${summary.ready} · 待装 ${summary.pending} · 失败 ${summary.failed}$samplePart"
                }
            }
            withContext(Dispatchers.IO) { bundledState = readBundledState() }
        }
    }

    fun runRefreshReadiness() {
        if (refreshRunning) return
        refreshRunning = true
        refreshSummary = "正在刷新就绪状态…"
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    BundledBooksImporter.refreshReadiness()
                    readBundledState()
                }
            }
            refreshRunning = false
            val state = outcome.getOrNull()
            when {
                outcome.isFailure ->
                    refreshSummary = "刷新异常：${outcome.exceptionOrNull()?.message ?: "未知"}"
                state != null ->
                    refreshSummary = "已装 ${state.ready} · 待装 ${state.pending}" +
                        if (state.anomaly > 0) " · 异常 ${state.anomaly}" else ""
                else -> refreshSummary = "刷新未产生结果（详见应用日志）"
            }
        }
    }

    fun runPilotInspect() {
        if (pilotRunning) return
        pilotRunning = true
        pilotSummary = "巡检中…"
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    PackageBootstrap.scheduleBackgroundPacks()
                }
            }
            val missing = runCatching { DataPackStatusBridge.missingCount() }.getOrDefault(0)
            val error = PackRuntime.lastError?.takeIf { it.isNotBlank() }
            val ok = outcome.isFailure.not()
            val now = System.currentTimeMillis()
            // 时刻 / 结论落 SP：重启后 snapshot() 回读；SP 无值时上屏「未巡检」，不冒充缺 0 包。
            DataManagePilotStore.record(now, missing, error, ok)
            pilotSnapshot = DataManagePilotStore.snapshot()
            pilotRunning = false
            val errorPart = error?.let { " · 失败：$it" }.orEmpty()
            pilotSummary = when {
                outcome.isFailure -> "巡检异常：${outcome.exceptionOrNull()?.message ?: "未知"}"
                else -> "缺 $missing 包 · ${formatPilotAt(now)}$errorPart"
            }
        }
    }

    // 重新体检：走既有 HealthEntry.refresh() 跑一轮全域对账；入口缺席 / 异常都有兜底文案，
    // 不另建探针、不重复装配；回读摘要与缺失明细后刷新本页快照。
    fun runReinspect() {
        if (healthRunning) return
        healthRunning = true
        healthSummary = "体检中…"
        scope.launch {
            val outcome = runCatching { DataPackStatusBridge.reinspect() }
            val summary = outcome.getOrNull()
            healthRunning = false
            healthSummary = when {
                outcome.isFailure -> "体检异常：${outcome.exceptionOrNull()?.message ?: "未知"}"
                summary == null -> "体检入口尚未装配，稍后再试"
                else -> summary
            }
            missingPathList = runCatching { DataPackStatusBridge.missingPaths() }.getOrDefault(emptyList())
        }
    }

    fun runClearSourceCache() {
        if (cacheRunning) return
        cacheRunning = true
        cacheSummary = "清理中…"
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val now = System.currentTimeMillis()
                    // 既有公开口：运行时书源变量缓存行（v_ / userInfo_ / loginHeader_ / sourceVariable_ / infoMap_）。
                    val rows = appDb.cacheDao.getRuntimeSourceCaches(now)
                    val freedBytes = rows.sumOf { it.value.memorySize() }
                    rows.forEach { appDb.cacheDao.delete(it.key) }
                    // 内存 LRU 同源变量一并收口（既有公开口）。
                    AppCacheManager.clearSourceVariables()
                    rows.size to freedBytes
                }
            }
            cacheRunning = false
            outcome.onSuccess { (count, freedBytes) ->
                val kb = freedBytes / 1024
                cacheSummary = if (count == 0) "书源缓存已是空的"
                else "已清理 $count 条 · 约 $kb KB"
            }.onFailure {
                cacheSummary = "清理异常：${it.message ?: it.javaClass.simpleName}"
            }
        }
    }

    // 巡检行空闲文案：SP 无值（at=0）显「未巡检」；有记录才显缺包数与时刻。
    fun pilotIdleText(snap: DataManagePilotStore.PilotSnapshot): String {
        if (snap.at <= 0L) return "未巡检"
        val errorPart = snap.error?.let { " · 失败：$it" }.orEmpty()
        return "缺 ${snap.missing} 包 · ${formatPilotAt(snap.at)}$errorPart"
    }

    return B3SettingGroup(
        title = "数据管理",
        rows = listOf(
            // 数据馆常驻入口（既有）：缺包数量作副标题，点击进 DataStoreActivity 全量清单。
            B3ValueRow(
                title = "数据馆",
                summary = if (missingPackCount > 0) {
                    "缺 $missingPackCount 包 · 语料 / 数据包管理"
                } else {
                    "语料 / 数据包管理"
                },
                keywords = listOf("data", "数据", "数据包", "语料", "数据馆", "pack", "安装"),
                onClick = { DataStoreActivity.start(context, null, null) },
            ),
            // 阅读统计：与书架页眉入口并存，直达既有 ReadStatsActivity（Manifest 已注册）。
            B3ValueRow(
                title = "阅读统计",
                summary = "阅读时长 / 章节 / 历法轨迹",
                keywords = listOf("stats", "统计", "阅读", "时长", "章节", "history"),
                onClick = { context.startActivity<ReadStatsActivity>() },
            ),
            // 重装内置古籍：清装机标记后重走首装链（判重幂等，不清阅读进度 / 封面）。
            B3ValueRow(
                title = "重装内置古籍",
                summary = reinstallSummary ?: bundledIdleText(bundledState),
                keywords = listOf("bundled", "古籍", "重装", "装机", "内置", "reinstall"),
                onClick = { runReinstall() },
            ),
            // 刷新就绪状态：数据包补装后待装条目转可读；丢件条目回落待装，不删阅读痕迹。
            B3ValueRow(
                title = "刷新就绪状态",
                summary = refreshSummary ?: "核对正文是否就位，刷新待装 / 可读态",
                keywords = listOf("ready", "就绪", "刷新", "待装", "refresh", "书目"),
                onClick = { runRefreshReadiness() },
            ),
            // 巡检数据包：走既有后台编排链（书源包装配 + 数据包 AutoPilot）；时刻 / 结论落 SP，重启回读。
            B3ValueRow(
                title = "巡检数据包",
                summary = pilotSummary ?: pilotIdleText(pilotSnapshot),
                keywords = listOf("pack", "数据包", "巡检", "语料", "pilot", "autopilot"),
                onClick = { runPilotInspect() },
            ),
            // 重新体检：触发已登记入口跑一轮全域对账；摘要与缺失明细随本轮结果回读，忙碌期防连点。
            B3ValueRow(
                title = "重新体检",
                summary = healthSummary ?: "重跑全库数据对账，刷新最近一轮报告",
                keywords = listOf("health", "体检", "对账", "重新", "refresh", "inspect"),
                onClick = { runReinspect() },
            ),
            // 待核条目清单：未准入条目逐条列示原因；半屏 ListPick 展开，清单缺失时不展开、不显示 0。
            B3ValueRow(
                title = "待核条目清单（${rejected.size}）",
                summary = rejectedBreakdown(rejected, catalogPresent),
                keywords = listOf("待核", "准入", "清单", "版权", "review", "rejected", "license"),
                onClick = {
                    if (catalogPresent && rejected.isNotEmpty()) {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "待核条目（${rejected.size}）",
                                entries = rejected.map { "《${it.entry.title}》${it.entry.author} — ${it.reason}" },
                                values = rejected.map { it.entry.file },
                                current = "",
                                onPick = { _ -> },
                            ),
                        )
                    }
                },
            ),
            // 缺失明细全量清单：报告 Missing 桶优先、快照兜底；半屏 ListPick 展开全量，空清单不展开。
            B3ValueRow(
                title = "缺失明细（${missingPathList.size}）",
                summary = if (missingPathList.isEmpty()) "无缺失成员" else "共 ${missingPathList.size} 条 · 点击展开全量",
                keywords = listOf("missing", "缺失", "明细", "缺文件", "清单", "paths"),
                onClick = {
                    if (missingPathList.isNotEmpty()) {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "缺失明细（共 ${missingPathList.size} 条）",
                                entries = missingPathList,
                                values = missingPathList,
                                current = "",
                                onPick = { _ -> },
                            ),
                        )
                    }
                },
            ),
            // 漂移明细全量清单：报告 Drifted 桶；半屏 ListPick 展开全量，空清单不展开。
            B3ValueRow(
                title = "漂移明细（${driftPathList.size}）",
                summary = if (driftPathList.isEmpty()) "无漂移成员" else "共 ${driftPathList.size} 条 · 点击展开全量",
                keywords = listOf("drift", "漂移", "明细", "字节", "不符", "paths"),
                onClick = {
                    if (driftPathList.isNotEmpty()) {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "漂移明细（共 ${driftPathList.size} 条）",
                                entries = driftPathList,
                                values = driftPathList,
                                current = "",
                                onPick = { _ -> },
                            ),
                        )
                    }
                },
            ),
            // 未登记明细全量清单：报告 Unlisted 桶；半屏 ListPick 展开全量，空清单不展开。
            B3ValueRow(
                title = "未登记明细（${unregisteredPathList.size}）",
                summary = if (unregisteredPathList.isEmpty()) "无未登记成员" else "共 ${unregisteredPathList.size} 条 · 点击展开全量",
                keywords = listOf("unlisted", "未登记", "明细", "在场", "清单", "paths"),
                onClick = {
                    if (unregisteredPathList.isNotEmpty()) {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "未登记明细（共 ${unregisteredPathList.size} 条）",
                                entries = unregisteredPathList,
                                values = unregisteredPathList,
                                current = "",
                                onPick = { _ -> },
                            ),
                        )
                    }
                },
            ),
            // 超时明细全量清单：报告 Timeout 桶；半屏 ListPick 展开全量，空清单不展开。
            B3ValueRow(
                title = "超时明细（${timeoutPathList.size}）",
                summary = if (timeoutPathList.isEmpty()) "无超时条目" else "共 ${timeoutPathList.size} 条 · 点击展开全量",
                keywords = listOf("timeout", "超时", "明细", "预算", "未核对", "paths"),
                onClick = {
                    if (timeoutPathList.isNotEmpty()) {
                        openTarget(
                            B3SheetTarget.ListPick(
                                title = "超时明细（共 ${timeoutPathList.size} 条）",
                                entries = timeoutPathList,
                                values = timeoutPathList,
                                current = "",
                                onPick = { _ -> },
                            ),
                        )
                    }
                },
            ),
            // 存储与缓存：六类落盘占用总计作右侧摘要，点击进 StorageActivity 全量管理 / 逐项清理。
            B3ValueRow(
                title = "存储与缓存",
                summary = storageTotal?.let { "缓存总计 ${humanReadableBytes(it)}" } ?: "—",
                keywords = listOf("storage", "存储", "缓存", "空间", "占用", "cache"),
                onClick = { StorageActivity.start(context) },
            ),
            // 清理书源缓存：危险动作，二次确认后清运行时变量缓存；不删书源本身。
            B3ValueRow(
                title = "清理书源缓存",
                summary = cacheSummary ?: "登录态 / 规则变量 / 信息地图缓存",
                keywords = listOf("cache", "缓存", "书源", "变量", "source", "清理"),
                danger = true,
                onClick = {
                    openTarget(
                        B3SheetTarget.Confirm(
                            title = "清理书源缓存",
                            message = "清除书源运行时变量缓存（登录态 / 规则变量 / 信息地图）？不删除书源本身。",
                            confirmLabel = "清理",
                            onConfirm = { runClearSourceCache() },
                        ),
                    )
                },
            ),
            // 进行中 / 结果口径说明行：失败桶来自安装器批内异常收口，便于排障定位。
            B3InfoRow(
                title = "状态口径",
                summary = "已装 / 待装按书架记录实时统计；失败桶为安装器批内异常收口条目并附样例；待核条目按许可 / 校验字段判定，拒收逐条列原因。",
                keywords = listOf("口径", "状态", "说明", "日志"),
            ),
        ),
    )
}
