package io.legado.app.ui.config.readercore

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ReadProgressHost
import io.legado.app.core.host.readprogress.VolumePlan
import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.host.statreport.ReportMetric
import io.legado.app.core.host.statreport.Trend
import io.legado.app.core.port.ClockPort
import io.legado.app.help.SystemClockPort
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.config.settings.SettingPanelTopBar
import io.legado.app.ui.config.readercore.bridge.PageFooterBridge
import io.legado.app.ui.config.readercore.bridge.PageHeaderBridge
import io.legado.app.ui.config.readercore.bridge.ReadProgressBridge
import io.legado.app.ui.config.readercore.bridge.ReadingTimerBridge
import io.legado.app.ui.config.readercore.bridge.SelectionMenuBridge
import io.legado.app.ui.config.readercore.bridge.StatreportBridge
import io.legado.app.ui.config.readercore.bridge.TextTransformBridge
import io.legado.app.ui.config.readercore.bridge.TurnGuardBridge
import io.legado.app.ui.config.readercore.bridge.TypeLineBridge
import io.legado.app.ui.config.readercore.bridge.TypeScaleBridge

/**
 * 阅读核心面板宿主：把设置页注册行（[ReaderCorePanelRoute]）分发到对应 core Host 面板。
 *
 * 接线口径：
 *  - 注册点在 B3 设置页「阅读」分组（`b3ReaderCorePanelRows`）；点击经 `openPanel(route)`
 *    上交设置页宿主挂面板；本宿主不直接读偏好、不碰数据库。
 *  - 每个面板内部构造对应桥，桥把输入翻译成 core 事件；面板只回读 core 状态 / 统计做展示，
 *    不重复实现 core 判定规则。
 *  - 空态（core 尚未收到有效记录）落 [InkEmptyState] 兜底文案；失败态保留上次结果并显式提示，
 *    不留白页。
 */
@Composable
fun ReaderCorePanelHost(route: ReaderCorePanelRoute, onBack: () -> Unit) {
    // H-2：阅读核心对照面板展示合成 fixture（进度 / 计时 / 页眉页脚 / 翻页等），与本机真实运行态
    // 无关；正式包不外露，仅调试包内可达，Release 落点占位空态不留白页。
    if (!BuildConfig.DEBUG) {
        Column(Modifier.fillMaxSize().padding(ComponentTokens.spaceXl)) {
            SettingPanelTopBar(title = route.title, onBack = onBack, subtitle = route.summary)
            Spacer(Modifier.height(ComponentTokens.spaceLg))
            InkEmptyState(
                message = stringResource(R.string.debug_panel_only_debug),
                compact = true,
            )
        }
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(ComponentTokens.spaceXl)
            // H-4：面板内容包纵向滚动容器，周账 / 台账 / 环比清单逐条堆叠时短屏不被裁切。
            .verticalScroll(rememberScrollState()),
    ) {
        // H-1 / H-16：顶栏返回锚点 + 标题 / 副标题走组件 token 槽，不写裸字号。
        SettingPanelTopBar(title = route.title, onBack = onBack, subtitle = route.summary)
        Spacer(Modifier.height(ComponentTokens.spaceLg))
        when (route) {
            ReaderCorePanelRoute.PROGRESS_AND_TIMER -> ProgressTimerPanel()
            ReaderCorePanelRoute.TIMER_WEEK_LEDGER -> TimerWeekLedgerPanel()
            ReaderCorePanelRoute.PROGRESS_LEDGER -> ProgressLedgerPanel()
            ReaderCorePanelRoute.STAT_REPORT -> StatReportPanel()
            ReaderCorePanelRoute.TEMPLATE_HEADER_FOOTER -> TemplatePanel()
            ReaderCorePanelRoute.PAGE_TURN -> PageTurnPanel()
            ReaderCorePanelRoute.SELECTION_MENU -> SelectionPanel()
            ReaderCorePanelRoute.TEXT_TRANSFORM -> TransformPanel()
            ReaderCorePanelRoute.TYPOGRAPHY -> TypographyPanel()
        }
    }
}

/** 进度 + 计时面板：读桥进度快照与计时累计 / 周入账。 */
@Composable
private fun ProgressTimerPanel() {
    val progress = remember {
        ReadProgressBridge().apply {
            setPlan(listOf(VolumePlan(2, 10)))
            update(0, 5)
        }
    }
    val timer = remember {
        ReadingTimerBridge(SystemClockPort).apply {
            enterForeground()
            leaveBackground()
        }
    }
    StatBlock(title = stringResource(R.string.core_stat_reading_progress), stage = progress.stage().name, stats = progress.stats().snapshot())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    StatBlock(title = stringResource(R.string.core_stat_reading_timer), stage = timer.stage().name, stats = timer.stats().snapshot())
}

/**
 * 周账视图：自然周切片时长 + <30s 丢弃 / 4h 封顶命中计数，并排 app 区间累加口径。
 *
 * 数据走 core [ReadingTimerBridge] → 展示；app 账（非负区间全量累加）与 core 账
 * （<30s 丢弃 / 4h 封顶 / 自然周切片）并排呈现，两套账互不覆盖。
 */
@Composable
private fun TimerWeekLedgerPanel() {
    val clock = remember { MutableClock(0L) }
    var bridge by remember { mutableStateOf(ReadingTimerBridge(clock)) }
    var seeded by remember { mutableStateOf(false) }

    val stage = bridge.stage()
    when {
        !seeded -> InkEmptyState(message = stringResource(R.string.core_empty_timer_readings), compact = true)
        stage == TimerStage.Failed -> InkEmptyState(
            message = stringResource(R.string.core_timer_unavailable),
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        else -> {
            val stats = bridge.stats().snapshot()
            bridge.weekly().toSortedMap().forEach { (key, ms) ->
                LedgerRow(key, formatLedgerMs(ms))
            }
            LedgerRow(stringResource(R.string.core_ledger_dropped_lt30s), (stats["droppedCount"] ?: 0).toString())
            LedgerRow(stringResource(R.string.core_ledger_capped_gt4h), (stats["cappedCount"] ?: 0).toString())
            LedgerRow(stringResource(R.string.core_ledger_accumulated_app), formatLedgerMs(bridge.accumulatedMs()))
            LedgerRow(stringResource(R.string.core_ledger_accumulated_core), formatLedgerMs(bridge.hostAccumulatedMs()))
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            BasicText(
                stringResource(R.string.core_ledger_basis_note),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = ComponentTokens.fontSize13),
            )
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.core_button_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadingTimerBridge(clock)
            // 20s 短段：core 丢弃，app 账全量入账。
            clock.now = 1_000_000L
            bridge.enterForeground()
            clock.now = 1_020_000L
            bridge.leaveBackground()
            // 5h 开口段：core 封顶 4h，app 账不封顶。
            clock.now = 0L
            bridge.enterForeground()
            clock.now = 18_000_000L
            bridge.leaveBackground()
            seeded = true
        }
        InkButton(stringResource(R.string.core_button_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadingTimerBridge(clock)
            seeded = false
        }
    }
}

/**
 * 阅读进度台账：core 0 基章页位置 ↔ app 1 基 / 末章 1f 换算对照，缺卷以 -1 占位。
 *
 * 数据走 core [ReadProgressBridge] → 展示；core 百分比 / 剩余页 / 缺卷占位直回 core 快照，
 * app 章进度由桥层既有公式收口，不就地复制第二套钳制。
 */
@Composable
private fun ProgressLedgerPanel() {
    var bridge by remember { mutableStateOf(ReadProgressBridge()) }
    var seeded by remember { mutableStateOf(false) }
    var chapter0 by remember { mutableStateOf(0) }
    var page0 by remember { mutableStateOf(0) }

    val stage = bridge.stage()
    when {
        !seeded -> InkEmptyState(message = stringResource(R.string.core_empty_progress_ledger), compact = true)
        stage == ProgressStage.Failed -> InkEmptyState(
            message = stringResource(R.string.core_progress_ledger_unavailable),
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        else -> {
            val snapshot = bridge.snapshot()
            LedgerRow(stringResource(R.string.core_ledger_core_chapter_index), chapter0.toString())
            LedgerRow(stringResource(R.string.core_ledger_core_page_index), page0.toString())
            LedgerRow(stringResource(R.string.core_ledger_app_chapter_order), (chapter0 + 1).toString())
            val appChapter = bridge.appChapterProgress(chapter0, 4, page0)
            LedgerRow(stringResource(R.string.core_ledger_app_chapter_progress), appChapter?.let { String.format("%.2f", it) + "f" } ?: "—")
            snapshot.perVolume.forEachIndexed { index, volume ->
                val value = if (volume == ReadProgressHost.MISSING_SLOT) {
                    stringResource(R.string.core_ledger_missing_volume)
                } else {
                    String.format("%.2f", volume) + "f"
                }
                LedgerRow(stringResource(R.string.core_ledger_volume_progress, index + 1), value)
            }
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            BasicText(
                stringResource(R.string.core_progress_basis_note),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = ComponentTokens.fontSize13),
            )
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.core_button_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadProgressBridge()
            // 卷二缺页数（pagesPerChapter=0）：进度以 -1f 占位，卷不丢。
            bridge.setPlan(listOf(VolumePlan(2, 10), VolumePlan(2, 0)))
            // 1 基第 2 章 → core 0 基下标 1，章内页 3。
            bridge.updateByChapterOrder(2, 3)
            chapter0 = 1
            page0 = 3
            seeded = true
        }
        InkButton(stringResource(R.string.core_button_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadProgressBridge()
            seeded = false
            chapter0 = 0
            page0 = 0
        }
    }
}

/**
 * 环比报表：上期 vs 本期 + Up / Down / Flat / None 趋势判定。
 *
 * 数据走 core [StatreportBridge] → 展示；趋势 / 整数百分比 / 非法指标剔除全部收口在 core，
 * 空态落「暂无指标」文案，全非法落失败原因文案。
 */
@Composable
private fun StatReportPanel() {
    var bridge by remember { mutableStateOf(StatreportBridge()) }
    var view by remember { mutableStateOf(bridge.snapshot()) }

    if (view.empty) {
        InkEmptyState(message = view.reason ?: stringResource(R.string.core_empty_metrics), compact = true)
    } else {
        view.deltas.forEach { delta ->
            LedgerRow(
                "${delta.metricId} · ${trendLabel(delta.trend)}",
                stringResource(R.string.core_delta_period, delta.previous, delta.current, delta.percent),
            )
        }
        view.reason?.let { LedgerRow(stringResource(R.string.core_label_note), it, accent = true) }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.core_button_load_metrics), modifier = Modifier.weight(1f)) {
            bridge = StatreportBridge()
            view = bridge.load(
                listOf(
                    ReportMetric("words", 100, 130),
                    ReportMetric("minutes", 80, 60),
                    ReportMetric("books", 5, 5),
                    ReportMetric("words", 0, 9),
                ),
            )
        }
        InkButton(stringResource(R.string.core_button_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = StatreportBridge()
            view = bridge.reset()
        }
    }
}

/** 页眉 / 页脚模板面板：两段装配取舍与截断位统计。 */
@Composable
private fun TemplatePanel() {
    val header = remember {
        PageHeaderBridge().apply {
            assemble(bookName = "录", chapterName = "卷一", chapterIndex0 = 0,
                screenWidthPx = 120, fontSizePx = 10)
        }
    }
    val footer = remember {
        PageFooterBridge().apply {
            assemble(currentPage = 2, totalPages = 5, chapterProgressFloat = 0.4f,
                remainMinutes = 6, screenWidthPx = 120, fontSizePx = 10)
        }
    }
    StatBlock(title = stringResource(R.string.header), stage = header.stage().name, stats = header.stats().snapshot())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    StatBlock(title = stringResource(R.string.footer), stage = footer.stage().name, stats = footer.stats().snapshot())
}

/** 翻页守卫面板：可行性拦截与进度换算。 */
@Composable
private fun PageTurnPanel() {
    val guard = remember {
        TurnGuardBridge().apply {
            progress(current = 3, total = 10, chapterOffset = 2, chapterTotal = 5)
        }
    }
    StatBlock(title = stringResource(R.string.core_stat_turn_progress), stage = guard.stage().name, stats = guard.stats().snapshot())
}

/** 选词菜单面板：选中文段与动作可用集。 */
@Composable
private fun SelectionPanel() {
    val menu = remember {
        SelectionMenuBridge().apply {
            select(text = "读书", start = 1, end = 5, rectBottomPx = 20)
        }
    }
    StatBlock(title = stringResource(R.string.core_stat_selection_menu), stage = menu.stage().name, stats = menu.stats().snapshot())
}

/** 文本变换面板：繁简变换与未命中保留。 */
@Composable
private fun TransformPanel() {
    val transform = remember {
        TextTransformBridge().apply {
            load("读书们")
            applyConverterType(2)
        }
    }
    StatBlock(title = stringResource(R.string.core_stat_text_transform), stage = transform.stage().name, stats = transform.stats().snapshot())
}

/** 字号分级 + 行距分行面板。 */
@Composable
private fun TypographyPanel() {
    val lineBridge = remember {
        TypeLineBridge().apply {
            evaluate(
                fontSp = 16f, lineHeightMultiplier = 1.5f, viewportHeightPx = 480, density = 1f,
            )
        }
    }
    val scaleBridge = remember {
        TypeScaleBridge().apply { evaluate(baseSp = 16f, scale = 1.0f, density = 1f) }
    }
    StatBlock(title = stringResource(R.string.core_stat_line_wrap), stage = lineBridge.hostState().name, stats = lineBridge.stats().snapshot())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    StatBlock(title = stringResource(R.string.core_stat_type_scale), stage = scaleBridge.hostState().name, stats = scaleBridge.stats().snapshot())
}

/** 单个统计块：状态枚举 + 累计计数键值表；空态 / 失败态落兜底文案。 */
@Composable
private fun StatBlock(title: String, stage: String, stats: Map<String, Int>) {
    Column(Modifier.fillMaxSize()) {
        BasicText(text = title, style = TextStyle(color = ComponentTokens.textPrimary, fontSize = ComponentTokens.fontSize15))
        Spacer(Modifier.height(ComponentTokens.space6))
        when (stage) {
            "Empty" -> InkEmptyState(message = stringResource(R.string.core_empty_records, title), compact = true)
            "Failed" -> InkEmptyState(
                message = stringResource(R.string.core_stat_unavailable, title),
                state = ComponentVisualState.OFFLINE,
                compact = true,
            )
            else -> stats.forEach { (key, value) ->
                Row {
                    BasicText(
                        text = key,
                        style = TextStyle(color = ComponentTokens.textSecondary, fontSize = ComponentTokens.fontSize13),
                    )
                    Spacer(Modifier.width(ComponentTokens.spaceLg))
                    BasicText(
                        text = value.toString(),
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = ComponentTokens.fontSize13),
                    )
                }
            }
        }
    }
}

/** 台账面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun LedgerRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = ComponentTokens.space6)) {
        BasicText(label, style = TextStyle(color = ComponentTokens.textTertiary, fontSize = ComponentTokens.fontSize13))
        BasicText(
            value,
            style = TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = ComponentTokens.fontSize15,
            ),
        )
    }
}

/** 趋势枚举人读标签；封闭四态全覆盖，未知名回落原文。 */
@Composable
private fun trendLabel(trend: Trend): String = when (trend) {
    Trend.Up -> stringResource(R.string.core_trend_up)
    Trend.Down -> stringResource(R.string.core_trend_down)
    Trend.Flat -> stringResource(R.string.core_trend_flat)
    Trend.None -> stringResource(R.string.core_trend_none)
}

/** 毫秒 → 人读时长（小时 / 分钟 / 秒）；0 落「0秒」。 */
@Composable
private fun formatLedgerMs(ms: Long): String {
    if (ms <= 0L) return stringResource(R.string.core_ms_zero)
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return buildString {
        if (hours > 0) append(stringResource(R.string.core_ms_hour, hours))
        if (minutes > 0) append(stringResource(R.string.core_ms_minute, minutes))
        if (seconds > 0 || isEmpty()) append(stringResource(R.string.core_ms_second, seconds))
    }
}

/** 测试 / 演示可进退时钟：时刻由外部改写，Host 自身不读系统时钟。 */
private class MutableClock(var now: Long) : ClockPort {
    override fun nowMillis(): Long = now
}
