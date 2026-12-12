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
import io.legado.app.help.data.PackRuntime
import io.legado.app.help.source.PackageBootstrap
import io.legado.app.model.bookshelf.BundledBooksBootstrap
import io.legado.app.model.bookshelf.BundledBooksImporter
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
 * 「数据管理」分组面板件（X66）。
 *
 * 口径：
 * - 行模型复用 b3 既有 [B3ValueRow] / [B3InfoRow]，视觉收口 [io.legado.app.ui.card.SettingRowCard]，
 *   本件只持有动作与结果摘要，不另造卡片 / 动效。
 * - 侧效动作一律走既有公开 API：内置古籍装机闸门、数据包后台编排、书源运行时变量缓存；
 *   本件不碰 model / help / core 内部实现，只做只读调用与 IO 调度收口。
 * - 进行中标记与最近结果摘要留在组合态（remember），不向偏好层 / model 层回写第二份状态。
 * - 边界兜底：清单 / 数据库 / 网络异常全部 runCatching 收口，结果文案落到摘要行，不留空白态、不崩页面。
 */

/** 内置记录 bookUrl 前缀：与 [BundledBooksImporter.bookUrlOf] 同一契约（`bundled://books/<file>`）。 */
private const val BUNDLED_URL_PREFIX = "bundled://books/"

/** 巡检时刻展示：一分钟内显「刚刚」，否则 HH:mm；进程内记忆，不落盘。 */
private fun formatPilotAt(millis: Long): String {
    if (millis <= 0L) return "未巡检"
    val elapsed = System.currentTimeMillis() - millis
    if (elapsed in 0L..60_000L) return "刚刚巡检"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}

/**
 * 装配「数据管理」分组。
 *
 * @param openTarget 弹层目标上交宿主（二次确认弹层走既有 [B3SheetTarget.Confirm] 槽位）。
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

    // ── 数据包巡检：进行中标记 + 最近一次结果摘要；巡检时刻进程内记忆，无持久化读取口 ──
    var pilotRunning by remember { mutableStateOf(false) }
    var pilotSummary by remember { mutableStateOf<String?>(null) }
    var lastPilotAt by remember { mutableStateOf(0L) }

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

    // 内置古籍快照：可读（已装）/ 待装（正文未就位）/ 既非可读也非待装（异常桶，恒 0）。
    // 判重键与就绪态口径归 [BundledBooksImporter]；本处只做只读计数，不回写记录。
    fun snapshotBundled(): Triple<Int, Int, Int> = runCatching {
        val bundled = appDb.bookDao.all.filter { it.bookUrl.startsWith(BUNDLED_URL_PREFIX) }
        val ready = bundled.count { !BundledBooksImporter.isPending(it) }
        val pending = bundled.count { BundledBooksImporter.isPending(it) }
        Triple(ready, pending, bundled.size - ready - pending)
    }.getOrDefault(Triple(0, 0, 0))

    fun runReinstall() {
        if (reinstallRunning) return
        reinstallRunning = true
        reinstallSummary = "正在重装内置古籍…"
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    BundledBooksBootstrap.reinstall()
                    snapshotBundled()
                }
            }
            reinstallRunning = false
            outcome.onSuccess { (ready, pending, failed) ->
                reinstallSummary = "已装 $ready · 待装 $pending · 失败 $failed"
            }.onFailure {
                reinstallSummary = "重装异常：${it.message ?: it.javaClass.simpleName}"
            }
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
                    snapshotBundled()
                }
            }
            refreshRunning = false
            outcome.onSuccess { (ready, pending, failed) ->
                refreshSummary = "已装 $ready · 待装 $pending · 失败 $failed"
            }.onFailure {
                refreshSummary = "刷新异常：${it.message ?: it.javaClass.simpleName}"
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
            pilotRunning = false
            val missing = runCatching { DataPackStatusBridge.missingCount() }.getOrDefault(0)
            val error = PackRuntime.lastError?.takeIf { it.isNotBlank() }
            lastPilotAt = System.currentTimeMillis()
            val errorPart = error?.let { " · 失败：$it" }.orEmpty()
            pilotSummary = when {
                outcome.isFailure -> "巡检异常：${outcome.exceptionOrNull()?.message ?: "未知"}"
                else -> "缺 $missing 包 · ${formatPilotAt(lastPilotAt)}$errorPart"
            }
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
                summary = reinstallSummary ?: "重新落库内置公版古籍条目",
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
            // 巡检数据包：走既有后台编排链（书源包装配 + 数据包 AutoPilot），摘要回显缺包数与最近结论。
            B3ValueRow(
                title = "巡检数据包",
                summary = pilotSummary ?: "缺 $missingPackCount 包 · ${formatPilotAt(lastPilotAt)}",
                keywords = listOf("pack", "数据包", "巡检", "语料", "pilot", "autopilot"),
                onClick = { runPilotInspect() },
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
            // 进行中 / 结果口径说明行：异常收口日志，便于排障定位。
            B3InfoRow(
                title = "状态口径",
                summary = "装机 / 待装条数按书架记录实时统计；批内异常落应用日志，失败桶为既非可读也非待装的记录。",
                keywords = listOf("口径", "状态", "说明", "日志"),
            ),
        ),
    )
}
