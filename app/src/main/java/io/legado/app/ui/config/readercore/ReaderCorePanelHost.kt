package io.legado.app.ui.config.readercore

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.core.host.chapterrule.ChapterRuleStyle
import io.legado.app.core.host.chapterbadge.BadgeStateBadge
import io.legado.app.core.host.chapterpreview.PreviewEntry
import io.legado.app.core.host.fontlistpane.FontItem
import io.legado.app.core.host.inkread.InkPoint
import io.legado.app.core.host.inkread.InkStroke
import io.legado.app.core.host.linekern.KernGlyph
import io.legado.app.core.host.pageruler.RulerSpec
import io.legado.app.core.host.pageshow.ShowElement
import io.legado.app.core.host.pageshow.ShowMode
import io.legado.app.core.host.pagestack.StackPage
import io.legado.app.core.host.readingsprint.SprintGoal
import io.legado.app.core.host.readingtheme.ThemeKind
import io.legado.app.core.host.readingtheme.ThemePalette
import io.legado.app.core.host.pagethumb.ThumbMark
import io.legado.app.core.host.pageturneffect.TurnKind
import io.legado.app.core.host.readpos.PosStage
import io.legado.app.core.host.readprogress.ProgressStage
import io.legado.app.core.host.readprogress.ReadProgressHost
import io.legado.app.core.host.readprogress.VolumePlan
import io.legado.app.core.host.readingtimer.TimerStage
import io.legado.app.core.host.statreport.ReportMetric
import io.legado.app.core.host.statreport.Trend
import io.legado.app.core.port.ClockPort
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.contract.ComponentVisualState
import io.legado.app.ui.config.readercore.bridge.ChapterBadgeBridge
import io.legado.app.ui.config.readercore.bridge.ChapterPrefetchBridge
import io.legado.app.ui.config.readercore.bridge.ChapterPreviewBridge
import io.legado.app.ui.config.readercore.bridge.FontFallbackBridge
import io.legado.app.ui.config.readercore.bridge.FontListPaneBridge
import io.legado.app.ui.config.readercore.bridge.FontSizePlateBridge
import io.legado.app.ui.config.readercore.bridge.LineGridBridge
import io.legado.app.ui.config.readercore.bridge.LineKernBridge
import io.legado.app.ui.config.readercore.bridge.PageMiniBridge
import io.legado.app.ui.config.readercore.bridge.PageSliderBridge
import io.legado.app.ui.config.readercore.bridge.PageThemeBridge
import io.legado.app.ui.config.readercore.bridge.PageThumbBridge
import io.legado.app.ui.config.readercore.bridge.PageTurnEffectBridge
import io.legado.app.ui.config.readercore.bridge.ScrollBeatBridge
import io.legado.app.ui.config.readercore.bridge.PageFooterBridge
import io.legado.app.ui.config.readercore.bridge.PageHeaderBridge
import io.legado.app.ui.config.readercore.bridge.ReadPosBridge
import io.legado.app.ui.config.readercore.bridge.ReadProgressBridge
import io.legado.app.ui.config.readercore.bridge.ReadRestoreBridge
import io.legado.app.ui.config.readercore.bridge.ReadSealBridge
import io.legado.app.ui.config.readercore.bridge.ReaderChromeBridge
import io.legado.app.ui.config.readercore.bridge.ReaderScrollbarBridge
import io.legado.app.ui.config.readercore.bridge.ReadingGoalBridge
import io.legado.app.ui.config.readercore.bridge.ReadingSessionBridge
import io.legado.app.ui.config.readercore.bridge.ReadingSpeedBridge
import io.legado.app.ui.config.readercore.bridge.ReadingTimerBridge
import io.legado.app.ui.config.readercore.bridge.SelectionMenuBridge
import io.legado.app.ui.config.readercore.bridge.StatreportBridge
import io.legado.app.ui.config.readercore.bridge.TextTransformBridge
import io.legado.app.ui.config.readercore.bridge.TurnGuardBridge
import io.legado.app.ui.config.readercore.bridge.TypeLineBridge
import io.legado.app.ui.config.readercore.bridge.TypeScaleBridge
import io.legado.app.ui.config.readercore.bridge.ChapterRuleBridge
import io.legado.app.ui.config.readercore.bridge.FontPreviewBridge
import io.legado.app.ui.config.readercore.bridge.FontRuleBridge
import io.legado.app.ui.config.readercore.bridge.FrameLineBridge
import io.legado.app.ui.config.readercore.bridge.GiltLineBridge
import io.legado.app.ui.config.readercore.bridge.InkReadBridge
import io.legado.app.ui.config.readercore.bridge.LineHangingBridge
import io.legado.app.ui.config.readercore.bridge.LineMarkBridge
import io.legado.app.ui.config.readercore.bridge.PageRulerBridge
import io.legado.app.ui.config.readercore.bridge.PageShowBridge
import io.legado.app.ui.config.readercore.bridge.PageStackBridge
import io.legado.app.ui.config.readercore.bridge.ReadingSprintBridge
import io.legado.app.ui.config.readercore.bridge.ReadingThemeBridge
import io.legado.app.ui.config.readercore.bridge.RubyLineBridge
import io.legado.app.ui.config.readercore.bridge.ScrollRodBridge
import io.legado.app.ui.config.readercore.bridge.ScrollSwayBridge
import io.legado.app.ui.config.readercore.bridge.ScrollUnrollBridge
import io.legado.app.ui.config.readercore.bridge.FontBlankBridge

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
    // 系统返回键：先关面板槽位（onBack 由设置页宿主清槽位），回到分组列表；
    // 分组列表层再返回交主壳 BackHandler 收口，面板不直接退壳。
    BackHandler { onBack() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(ComponentTokens.spaceXl),
    ) {
        BasicText(
            text = route.title,
            style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 18.sp),
        )
        Spacer(Modifier.height(ComponentTokens.spaceSm))
        BasicText(
            text = route.summary,
            style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
        )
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
            ReaderCorePanelRoute.READ_POSITION -> ReadPositionPanel()
            ReaderCorePanelRoute.READ_RESTORE -> ReadRestorePanel()
            ReaderCorePanelRoute.READ_SEAL -> ReadSealPanel()
            ReaderCorePanelRoute.READING_GOAL -> ReadingGoalPanel()
            ReaderCorePanelRoute.READING_SPEED -> ReadingSpeedPanel()
            ReaderCorePanelRoute.READING_SESSION -> ReadingSessionPanel()
            ReaderCorePanelRoute.READER_SCROLLBAR -> ReaderScrollbarPanel()
            ReaderCorePanelRoute.READER_CHROME -> ReaderChromePanel()
            ReaderCorePanelRoute.FONT_FALLBACK -> FontFallbackPanel()
            ReaderCorePanelRoute.CHAPTER_BADGE -> ChapterBadgePanel()
            ReaderCorePanelRoute.CHAPTER_PREFETCH -> ChapterPrefetchPanel()
            ReaderCorePanelRoute.CHAPTER_PREVIEW -> ChapterPreviewPanel()
            ReaderCorePanelRoute.FONT_LIST_PANE -> FontListPanePanel()
            ReaderCorePanelRoute.FONT_SIZE_PLATE -> FontSizePlatePanel()
            ReaderCorePanelRoute.LINE_GRID -> LineGridPanel()
            ReaderCorePanelRoute.LINE_KERN -> LineKernPanel()
            ReaderCorePanelRoute.PAGE_MINI -> PageMiniPanel()
            ReaderCorePanelRoute.PAGE_SLIDER -> PageSliderPanel()
            ReaderCorePanelRoute.PAGE_THUMB -> PageThumbPanel()
            ReaderCorePanelRoute.PAGE_THEME -> PageThemePanel()
            ReaderCorePanelRoute.PAGE_TURN_EFFECT -> PageTurnEffectPanel()
            ReaderCorePanelRoute.SCROLL_BEAT -> ScrollBeatPanel()
            ReaderCorePanelRoute.CHAPTER_RULE -> ChapterRulePanel()
            ReaderCorePanelRoute.FONT_PREVIEW -> FontPreviewPanel()
            ReaderCorePanelRoute.FONT_RULE -> FontRulePanel()
            ReaderCorePanelRoute.LINE_HANGING -> LineHangingPanel()
            ReaderCorePanelRoute.LINE_MARK -> LineMarkPanel()
            ReaderCorePanelRoute.PAGE_RULER -> PageRulerPanel()
            ReaderCorePanelRoute.PAGE_STACK -> PageStackPanel()
            ReaderCorePanelRoute.PAGE_SHOW -> PageShowPanel()
            ReaderCorePanelRoute.SCROLL_ROD -> ScrollRodPanel()
            ReaderCorePanelRoute.SCROLL_SWAY -> ScrollSwayPanel()
            ReaderCorePanelRoute.SCROLL_UNROLL -> ScrollUnrollPanel()
            ReaderCorePanelRoute.READING_SPRINT -> ReadingSprintPanel()
            ReaderCorePanelRoute.READING_THEME -> ReadingThemePanel()
            ReaderCorePanelRoute.INK_READ -> InkReadPanel()
            ReaderCorePanelRoute.FONT_BLANK -> FontBlankPanel()
            ReaderCorePanelRoute.FRAME_LINE -> FrameLinePanel()
            ReaderCorePanelRoute.GILT_LINE -> GiltLinePanel()
            ReaderCorePanelRoute.RUBY_LINE -> RubyLinePanel()
        }
        Spacer(Modifier.height(ComponentTokens.spaceXl))
        InkButton(
            text = "返回",
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.GHOST,
        )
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
        ReadingTimerBridge(ClockPort { System.currentTimeMillis() }).apply {
            enterForeground()
            leaveBackground()
        }
    }
    StatBlock(title = "在读进度", stage = progress.stage().name, stats = progress.stats().snapshot())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    StatBlock(title = "阅读计时", stage = timer.stage().name, stats = timer.stats().snapshot())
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
        !seeded -> InkEmptyState(message = "暂无阅读计时读数，载入演示后查看周账", compact = true)
        stage == TimerStage.Failed -> InkEmptyState(
            message = "计时状态不可用，已保留上次结果",
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        else -> {
            val stats = bridge.stats().snapshot()
            bridge.weekly().toSortedMap().forEach { (key, ms) ->
                LedgerRow(key, formatLedgerMs(ms))
            }
            LedgerRow("丢弃命中（<30s）", (stats["droppedCount"] ?: 0).toString())
            LedgerRow("封顶命中（>4h）", (stats["cappedCount"] ?: 0).toString())
            LedgerRow("app 区间累加", formatLedgerMs(bridge.accumulatedMs()))
            LedgerRow("core 账本累计", formatLedgerMs(bridge.hostAccumulatedMs()))
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            BasicText(
                "口径对照：app 为非负区间全量累加，无 <30s 丢弃、无 4h 封顶；core 按自然周切片，" +
                    "<30s 片段丢弃、单段 4h 封顶。两套账互不覆盖。",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp),
            )
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("载入演示", modifier = Modifier.weight(1f)) {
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
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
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
        !seeded -> InkEmptyState(message = "暂无阅读进度台账，载入演示后查看换算对照", compact = true)
        stage == ProgressStage.Failed -> InkEmptyState(
            message = "进度台账不可用，已保留上次结果",
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        else -> {
            val snapshot = bridge.snapshot()
            LedgerRow("core 0 基章下标", chapter0.toString())
            LedgerRow("core 0 基页下标", page0.toString())
            LedgerRow("app 1 基章序", (chapter0 + 1).toString())
            val appChapter = bridge.appChapterProgress(chapter0, 4, page0)
            LedgerRow("app 章进度", appChapter?.let { String.format("%.2f", it) + "f" } ?: "—")
            snapshot.perVolume.forEachIndexed { index, volume ->
                val value = if (volume == ReadProgressHost.MISSING_SLOT) {
                    "-1（缺卷占位）"
                } else {
                    String.format("%.2f", volume) + "f"
                }
                LedgerRow("卷 ${index + 1} core 进度", value)
            }
            Spacer(Modifier.height(ComponentTokens.spaceMd))
            BasicText(
                "换算对照：core 章 / 页为 0 基；app 1 基章序（第 1 章 = 1）。core 末章末页进度为 " +
                    "(n-1)/n；app 展示口径末章读完记 1f。缺卷无页数以 -1 占位，卷不丢。",
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp),
            )
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("载入演示", modifier = Modifier.weight(1f)) {
            bridge = ReadProgressBridge()
            // 卷二缺页数（pagesPerChapter=0）：进度以 -1f 占位，卷不丢。
            bridge.setPlan(listOf(VolumePlan(2, 10), VolumePlan(2, 0)))
            // 1 基第 2 章 → core 0 基下标 1，章内页 3。
            bridge.updateByChapterOrder(2, 3)
            chapter0 = 1
            page0 = 3
            seeded = true
        }
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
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
        InkEmptyState(message = view.reason ?: "暂无环比指标", compact = true)
    } else {
        view.deltas.forEach { delta ->
            LedgerRow(
                "${delta.metricId} · ${trendLabel(delta.trend)}",
                "上期 ${delta.previous} / 本期 ${delta.current} / ${delta.percent}%",
            )
        }
        view.reason?.let { LedgerRow("说明", it, accent = true) }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("载入示例指标", modifier = Modifier.weight(1f)) {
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
        InkButton("复位", variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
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
    StatBlock(title = "页眉", stage = header.stage().name, stats = header.stats().snapshot())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    StatBlock(title = "页脚", stage = footer.stage().name, stats = footer.stats().snapshot())
}

/** 翻页守卫面板：可行性拦截与进度换算。 */
@Composable
private fun PageTurnPanel() {
    val guard = remember {
        TurnGuardBridge().apply {
            progress(current = 3, total = 10, chapterOffset = 2, chapterTotal = 5)
        }
    }
    StatBlock(title = "翻页进度", stage = guard.stage().name, stats = guard.stats().snapshot())
}

/** 选词菜单面板：选中文段与动作可用集。 */
@Composable
private fun SelectionPanel() {
    val menu = remember {
        SelectionMenuBridge().apply {
            select(text = "读书", start = 1, end = 5, rectBottomPx = 20)
        }
    }
    StatBlock(title = "选词菜单", stage = menu.stage().name, stats = menu.stats().snapshot())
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
    StatBlock(title = "文本变换", stage = transform.stage().name, stats = transform.stats().snapshot())
}

/** 字号分级 + 行距分行面板。 */
@Composable
private fun TypographyPanel() {
    val line = remember {
        TypeLineBridge().evaluate(
            fontSp = 16f, lineHeightMultiplier = 1.5f, viewportHeightPx = 480, density = 1f,
        )
    }
    val scale = remember {
        TypeScaleBridge().evaluate(baseSp = 16f, scale = 1.0f, density = 1f)
    }
    StatBlock(title = "行距分行", stage = line.hostState().name, stats = line.stats().snapshot())
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    StatBlock(title = "字号分级", stage = scale.hostState().name, stats = scale.stats().snapshot())
}

/** 阅读位置面板：章内页步进 / 跳页 / 边界挡回，动作经 [ReadPosBridge] 进 core Host。 */
@Composable
private fun ReadPositionPanel() {
    var bridge by remember { mutableStateOf(ReadPosBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未载入章节位置，载入演示后查看步进与挡回", compact = true)
        bridge.stage() == PosStage.Failed -> InkEmptyState(
            message = "阅读位置不可用，已保留上次结果",
            state = ComponentVisualState.OFFLINE,
            compact = true,
        )
        else -> {
            LedgerRow("章节下标", snapshot.chapterIndex.toString())
            LedgerRow("章内页", "${snapshot.pageInChapter} / ${(snapshot.pageCount - 1).coerceAtLeast(0)}")
            LedgerRow("处置标记", bridge.lastMark().name)
            LedgerRow("章末挡回", bridge.atChapterEnd().toString())
            LedgerRow("章首挡回", bridge.atChapterStart().toString())
            StatBlock(title = "位置统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadPosBridge()
            snapshot = bridge.setChapter(index = 0, pageCount = 10)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadPosBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("上一页", modifier = Modifier.weight(1f)) { snapshot = bridge.prevPage() }
        InkButton("下一页", modifier = Modifier.weight(1f)) { snapshot = bridge.nextPage() }
        InkButton("跳到第 3 页", modifier = Modifier.weight(1f)) { snapshot = bridge.jumpPage(3) }
    }
}

/** 位置恢复与撤销面板：保存 / 取回 / 撤销栈，动作经 [ReadRestoreBridge] 进 core Host。 */
@Composable
private fun ReadRestorePanel() {
    var bridge by remember { mutableStateOf(ReadRestoreBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "暂无位置保存记录，载入演示后查看恢复与撤销栈", compact = true)
        else -> {
            val current = snapshot.current
            LedgerRow("当前书号", current?.bookId ?: "—")
            LedgerRow("当前章页", current?.let { "${it.chapterIndex} · 第 ${it.pageInChapter} 页" } ?: "—")
            LedgerRow("撤销栈深度", snapshot.undoDepth.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "恢复统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadRestoreBridge()
            snapshot = bridge.save(bookId = "demo-book", chapterIndex = 2, pageInChapter = 4, atMs = 1_000L)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadRestoreBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("保存当前位置", modifier = Modifier.weight(1f)) {
            snapshot = bridge.save(bookId = "demo-book", chapterIndex = 3, pageInChapter = 1, atMs = 2_000L)
        }
        InkButton("撤销", modifier = Modifier.weight(1f)) { snapshot = bridge.undo() }
        InkButton("切书", modifier = Modifier.weight(1f)) { snapshot = bridge.switchBook("other-book") }
    }
}

/** 读印位面板：章数排印位与印距钳制，动作经 [ReadSealBridge] 进 core Host。 */
@Composable
private fun ReadSealPanel() {
    var bridge by remember { mutableStateOf(ReadSealBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无章节数据，载入演示后查看印位排布", compact = true)
        else -> {
            LedgerRow("印位枚数", snapshot.dots.size.toString())
            LedgerRow("印距 dp", String.format("%.1f", snapshot.sealGap))
            LedgerRow("批注印枚数", snapshot.dots.count { it.annotated }.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "读印统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadSealBridge()
            snapshot = bridge.dataReady(chapters = 12, annotatedCount = 3)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadSealBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("印距调小", modifier = Modifier.weight(1f)) { snapshot = bridge.setGap(4f) }
        InkButton("印距调大", modifier = Modifier.weight(1f)) { snapshot = bridge.setGap(24f) }
    }
}

/** 阅读目标面板：日 / 月目标、连续达标，动作经 [ReadingGoalBridge] 进 core Host。 */
@Composable
private fun ReadingGoalPanel() {
    var bridge by remember { mutableStateOf(ReadingGoalBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未设定阅读目标，载入演示后查看达成与连续天数", compact = true)
        else -> {
            LedgerRow("日目标分钟", snapshot.target?.minutesPerDay?.toString() ?: "—")
            LedgerRow("月目标本数", snapshot.target?.booksPerMonth?.toString() ?: "—")
            LedgerRow("今日已读分钟", snapshot.todayMinutes.toString())
            LedgerRow("本月读完", snapshot.monthFinished.toString())
            LedgerRow("连续达标天数", snapshot.streakDays.toString())
            LedgerRow("当日达成", snapshot.achieved.toString())
            StatBlock(title = "目标统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadingGoalBridge()
            bridge.setTarget(minutesPerDay = 30, booksPerMonth = 2)
            snapshot = bridge.state()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadingGoalBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("+10 分钟", modifier = Modifier.weight(1f)) { bridge.addMinutes(10); snapshot = bridge.state() }
        InkButton("读完一本", modifier = Modifier.weight(1f)) { bridge.bookFinished(); snapshot = bridge.state() }
        InkButton("跨日", modifier = Modifier.weight(1f)) { bridge.newDay(); snapshot = bridge.state() }
    }
}

/** 阅读速度面板：滑动窗口 CPM 与样本剔除，动作经 [ReadingSpeedBridge] 进 core Host。 */
@Composable
private fun ReadingSpeedPanel() {
    var bridge by remember { mutableStateOf(ReadingSpeedBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无阅读样本，载入演示后查看字数 / 分钟速率", compact = true)
        else -> {
            LedgerRow("速率（字 / 分钟）", snapshot.lastCpm.toString())
            LedgerRow("窗口内样本", snapshot.samples.size.toString())
            LedgerRow("窗口 ms", snapshot.windowMs.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "速度统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadingSpeedBridge()
            bridge.sample(atMs = 0L, chars = 100)
            bridge.sample(atMs = 10_000L, chars = 120)
            snapshot = bridge.sample(atMs = 20_000L, chars = 110)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadingSpeedBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("上报一条样本", modifier = Modifier.weight(1f)) { snapshot = bridge.sample(atMs = 30_000L, chars = 90) }
    }
}

/** 阅读会话面板：开口段时长与翻页记账，动作经 [ReadingSessionBridge] 进 core Host。 */
@Composable
private fun ReadingSessionPanel() {
    var bridge by remember { mutableStateOf(ReadingSessionBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无开口会话，载入演示后查看时长与翻页记账", compact = true)
        else -> {
            LedgerRow("当前书号", snapshot.bookId ?: "—")
            LedgerRow("累计时长 ms", snapshot.activeMs.toString())
            LedgerRow("翻页次数", snapshot.pagesTurned.toString())
            LedgerRow("暂停态", snapshot.paused.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "会话统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadingSessionBridge()
            bridge.begin(bookId = "demo-book", atMs = 0L)
            bridge.turnPage()
            snapshot = bridge.turnPage()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadingSessionBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("翻页", modifier = Modifier.weight(1f)) { snapshot = bridge.turnPage() }
        InkButton("暂停", modifier = Modifier.weight(1f)) { snapshot = bridge.pause(10_000L) }
        InkButton("恢复", modifier = Modifier.weight(1f)) { snapshot = bridge.resume(12_000L) }
    }
}

/** 阅读滚动条面板：测量 / 拖动 / 进度，动作经 [ReaderScrollbarBridge] 进 core Host。 */
@Composable
private fun ReaderScrollbarPanel() {
    var bridge by remember { mutableStateOf(ReaderScrollbarBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未测量内容，载入演示后查看滑块与滚动进度", compact = true)
        else -> {
            LedgerRow("内容 / 视口", "${snapshot.contentHeight} / ${snapshot.viewportHeight}")
            LedgerRow("偏移", snapshot.offset.toString())
            LedgerRow("滑块高度", bridge.thumbHeight().toString())
            LedgerRow("滚动进度", String.format("%.2f", bridge.progress()))
            LedgerRow("滑块可见", snapshot.thumbVisible.toString())
            StatBlock(title = "滚动条统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReaderScrollbarBridge()
            snapshot = bridge.measure(content = 1000, viewport = 400)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReaderScrollbarBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("滚动到 200", modifier = Modifier.weight(1f)) { snapshot = bridge.scroll(200) }
        InkButton("拖动到 200", modifier = Modifier.weight(1f)) {
            bridge.beginDrag()
            bridge.dragTo(200)
            snapshot = bridge.endDrag()
        }
    }
}

/** 顶底栏显隐面板：切换 / 定时隐藏 / 压制，动作经 [ReaderChromeBridge] 进 core Host。 */
@Composable
private fun ReaderChromePanel() {
    var bridge by remember { mutableStateOf(ReaderChromeBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未触发栏位动作，载入演示后查看显隐与压制状态", compact = true)
        else -> {
            LedgerRow("顶栏可见", snapshot.topVisible.toString())
            LedgerRow("底栏可见", snapshot.bottomVisible.toString())
            LedgerRow("压制态", snapshot.suppressed.toString())
            LedgerRow("到期时刻", snapshot.autoHideAtMs?.toString() ?: "—")
            LedgerRow("提示码", bridge.lastHint() ?: "—")
            StatBlock(title = "栏位统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReaderChromeBridge()
            snapshot = bridge.toggle()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReaderChromeBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("隐藏", modifier = Modifier.weight(1f)) { snapshot = bridge.hide() }
        InkButton("排期隐藏", modifier = Modifier.weight(1f)) { snapshot = bridge.scheduleHide(atMs = 0L, delayMs = 1_000L) }
        InkButton("心跳", modifier = Modifier.weight(1f)) { snapshot = bridge.tick(1_000L) }
        InkButton("压制", modifier = Modifier.weight(1f)) { snapshot = bridge.suppress(on = true) }
    }
}

/** 字体回退面板：回退链下探与缺字裁决，动作经 [FontFallbackBridge] 进 core Host。 */
@Composable
private fun FontFallbackPanel() {
    var bridge by remember { mutableStateOf(FontFallbackBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var result by remember { mutableStateOf(bridge.lastResult()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未注册字体链，载入演示后查看回退裁决", compact = true)
        else -> {
            LedgerRow("注册链数", snapshot.chains.size.toString())
            LedgerRow("裁决家族", result?.family ?: "—")
            LedgerRow("是否缺字", (result?.tofu ?: true).toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "回退统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = FontFallbackBridge()
            bridge.register(
                primary = "宋体",
                fallbacks = listOf("黑体"),
                ranges = listOf(IntRange(0x4E00, 0x4EFF)),
            )
            snapshot = bridge.state()
            result = bridge.resolve(family = "宋体", codePoint = 0x4E2D)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = FontFallbackBridge()
            snapshot = bridge.state()
            result = bridge.lastResult()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("裁决生僻字", modifier = Modifier.weight(1f)) { result = bridge.resolve(family = "宋体", codePoint = 0x9FFF) }
    }
}

/** 章节徽标面板：状态归一与汇总档位，动作经 [ChapterBadgeBridge] 进 core Host。 */
@Composable
private fun ChapterBadgePanel() {
    var bridge by remember { mutableStateOf(ChapterBadgeBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无章节徽记，载入演示后查看档位归一与汇总", compact = true)
        else -> {
            LedgerRow("徽记条数", snapshot.badges.size.toString())
            LedgerRow("汇总档位", snapshot.summary.ifBlank { "—" })
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "徽标统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ChapterBadgeBridge()
            snapshot = bridge.dataReady(
                listOf(
                    BadgeStateBadge(index = 0, status = "已读", annotated = false),
                    BadgeStateBadge(index = 1, status = "在读", annotated = true),
                    BadgeStateBadge(index = 2, status = "未读", annotated = false),
                    BadgeStateBadge(index = 3, status = "闲逛", annotated = false),
                ),
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ChapterBadgeBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 章节预取面板：窗口 / 在飞 / 失败跳过，动作经 [ChapterPrefetchBridge] 进 core Host。 */
@Composable
private fun ChapterPrefetchPanel() {
    var bridge by remember { mutableStateOf(ChapterPrefetchBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无章节预取记录，载入演示后查看窗口与在飞计数", compact = true)
        else -> {
            LedgerRow("当前章", snapshot.center.toString())
            LedgerRow("前 / 后窗口", "${snapshot.windowPrev} / ${snapshot.windowNext}")
            LedgerRow("在飞", snapshot.inflight.toString())
            LedgerRow("待预取", snapshot.queued.size.toString())
            LedgerRow("已加载", snapshot.loaded.size.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "预取统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实章节正文与预取回执尚未接入，队列 / 在飞 / 失败计数为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ChapterPrefetchBridge()
            bridge.setCenter(index = 3, chapterCount = 10)
            bridge.loaded(2)
            bridge.loaded(4)
            bridge.failed(1)
            snapshot = bridge.next()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ChapterPrefetchBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("前一章", modifier = Modifier.weight(1f)) { snapshot = bridge.prev() }
        InkButton("后一章", modifier = Modifier.weight(1f)) { snapshot = bridge.next() }
        InkButton("加载第 5 章", modifier = Modifier.weight(1f)) { snapshot = bridge.loaded(5) }
    }
}

/** 章节预览面板：条目选中 / 前后移 / 去重填充，动作经 [ChapterPreviewBridge] 进 core Host。 */
@Composable
private fun ChapterPreviewPanel() {
    var bridge by remember { mutableStateOf(ChapterPreviewBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无章节预览条目，载入演示后查看选中与前后移", compact = true)
        else -> {
            val entry = snapshot.entries.getOrNull(snapshot.currentIndex)
            LedgerRow("当前条目", "${snapshot.currentIndex + 1} / ${snapshot.entries.size}")
            LedgerRow("条目标题", entry?.title ?: "—")
            LedgerRow("条目摘要", entry?.snippet ?: "—")
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "预览统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实章节目录与摘要尚未接入，条目为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ChapterPreviewBridge()
            bridge.dataReady(
                listOf(
                    PreviewEntry(0, "卷一", "首章开篇"),
                    PreviewEntry(1, "卷二", "中段转折"),
                    PreviewEntry(2, "卷三", "末章收束"),
                ),
            )
            snapshot = bridge.select(1)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ChapterPreviewBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("上一条", modifier = Modifier.weight(1f)) { snapshot = bridge.prev() }
        InkButton("下一条", modifier = Modifier.weight(1f)) { snapshot = bridge.next() }
    }
}

/** 字体列表面板：筛选 / 单选 / 缺失标记，动作经 [FontListPaneBridge] 进 core Host。 */
@Composable
private fun FontListPanePanel() {
    var bridge by remember { mutableStateOf(FontListPaneBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无字体清单，载入演示后查看筛选与单选", compact = true)
        else -> {
            LedgerRow("筛选词", snapshot.filter.ifBlank { "—" })
            LedgerRow("字体数", snapshot.items.size.toString())
            LedgerRow("可见条目", bridge.visibleItems().size.toString())
            LedgerRow("缺失标记", snapshot.missing.size.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "字体统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实字体扫描结果尚未接入，字体清单为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = FontListPaneBridge()
            bridge.dataReady(
                listOf(
                    FontItem("宋体", "/system/fonts/Song.ttf", 120_000L, false),
                    FontItem("黑体", "/system/fonts/Hei.ttf", 98_000L, true),
                    FontItem("楷体", "/system/fonts/Kai.ttf", 110_000L, false),
                ),
            )
            bridge.setFilter("宋")
            snapshot = bridge.select("宋体")
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = FontListPaneBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("筛选“宋”", modifier = Modifier.weight(1f)) { snapshot = bridge.setFilter("宋") }
        InkButton("选黑体", modifier = Modifier.weight(1f)) { snapshot = bridge.select("黑体") }
        InkButton("标记缺失楷体", modifier = Modifier.weight(1f)) { snapshot = bridge.markMissing(listOf("楷体")) }
    }
}

/** 字号刻度板面板：预设 / 微调 / 行距 / 提交，动作经 [FontSizePlateBridge] 进 core Host。 */
@Composable
private fun FontSizePlatePanel() {
    var bridge by remember { mutableStateOf(FontSizePlateBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未选定字号档位，载入演示后查看微调与行距", compact = true)
        else -> {
            LedgerRow("字号 sp", String.format("%.1f", snapshot.plate.sizeSp))
            LedgerRow("行距", String.format("%.2f", snapshot.plate.lineSpacing))
            LedgerRow("预设档位", snapshot.presetIndex.toString())
            LedgerRow("未提交改动", snapshot.dirty.toString())
            LedgerRow("提示码", bridge.lastHint() ?: "—")
            StatBlock(title = "档位统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实阅读字号设置尚未接入，档位与字号为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = FontSizePlateBridge()
            bridge.setPreset(2)
            snapshot = bridge.nudge(1f)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = FontSizePlateBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("加大字号", modifier = Modifier.weight(1f)) { snapshot = bridge.nudge(1f) }
        InkButton("减小字号", modifier = Modifier.weight(1f)) { snapshot = bridge.nudge(-1f) }
        InkButton("提交", modifier = Modifier.weight(1f)) { snapshot = bridge.commit() }
    }
}

/** 行网格面板：基线行 / 内容高度，动作经 [LineGridBridge] 进 core Host。 */
@Composable
private fun LineGridPanel() {
    var bridge by remember { mutableStateOf(LineGridBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未排版测量，载入演示后查看基线行与内容高度", compact = true)
        else -> {
            LedgerRow("行数", snapshot.rows.size.toString())
            LedgerRow("内容高度", String.format("%.1f", snapshot.contentHeight))
            val firstBaseline = snapshot.rows.firstOrNull()?.let { String.format("%.1f", it.baseline) } ?: "—"
            LedgerRow("首行基线", firstBaseline)
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "网格统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实排版测量尚未接入，基线行与内容高度为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = LineGridBridge()
            snapshot = bridge.layout(
                lineCount = 8,
                lineHeight = 24f,
                baseline = 18f,
                firstDrop = 0f,
                tailSpace = 6f,
                nowMs = 1_000L,
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = LineGridBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("重排 10 行", modifier = Modifier.weight(1f)) {
            snapshot = bridge.layout(
                lineCount = 10,
                lineHeight = 24f,
                baseline = 18f,
                firstDrop = 0f,
                tailSpace = 6f,
                nowMs = 2_000L,
            )
        }
    }
}

/** 字距压缩面板：字形宽度 / 压缩条目 / 节省宽度，动作经 [LineKernBridge] 进 core Host。 */
@Composable
private fun LineKernPanel() {
    var bridge by remember { mutableStateOf(LineKernBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无字形宽度样本，载入演示后查看字距压缩", compact = true)
        else -> {
            LedgerRow("条目数", snapshot.entries.size.toString())
            LedgerRow("原始总宽", String.format("%.1f", snapshot.totalOriginal))
            LedgerRow("压缩总宽", String.format("%.1f", snapshot.totalCompressed))
            LedgerRow("节省宽度", String.format("%.1f", snapshot.savedWidth))
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "字距统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实字形宽度尚未接入，压缩条目为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = LineKernBridge()
            snapshot = bridge.kern(
                listOf(KernGlyph('读', 12f), KernGlyph('书', 12f), KernGlyph('人', 11f)),
                nowMs = 1_000L,
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = LineKernBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("重测同串", modifier = Modifier.weight(1f)) {
            snapshot = bridge.kern(
                listOf(KernGlyph('读', 12f), KernGlyph('书', 12f), KernGlyph('人', 11f)),
                nowMs = 2_000L,
            )
        }
    }
}

/** 迷你页导览面板：游标位置 / 章节刻度映射，动作经 [PageMiniBridge] 进 core Host。 */
@Composable
private fun PageMiniPanel() {
    var bridge by remember { mutableStateOf(PageMiniBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未映射页码，载入演示后查看游标与章节刻度", compact = true)
        else -> {
            LedgerRow("已配置", snapshot.configured.toString())
            LedgerRow("游标位置", snapshot.thumbPos.toString())
            LedgerRow("章节刻度", snapshot.chapterMarks.size.toString())
            LedgerRow("章节数", snapshot.chapterCount.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "导览统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实目录页码映射尚未接入，章节刻度为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageMiniBridge()
            snapshot = bridge.map(current = 5, total = 20, chapterPages = listOf(5, 10, 15), nowMs = 1_000L)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageMiniBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("翻到第 12 页", modifier = Modifier.weight(1f)) {
            snapshot = bridge.map(current = 12, total = 20, chapterPages = listOf(5, 10, 15), nowMs = 2_000L)
        }
    }
}

/** 页面滑杆面板：区间 / 步进对齐 / 拖拽态，动作经 [PageSliderBridge] 进 core Host。 */
@Composable
private fun PageSliderPanel() {
    var bridge by remember { mutableStateOf(PageSliderBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未设定滑杆区间，载入演示后查看步进与拖拽态", compact = true)
        else -> {
            LedgerRow("当前值", snapshot.value.toString())
            LedgerRow("区间", "${snapshot.min} – ${snapshot.max}")
            LedgerRow("步长", snapshot.step.toString())
            LedgerRow("拖拽态", snapshot.dragging.toString())
            LedgerRow("提示码", bridge.lastHint() ?: "—")
            StatBlock(title = "滑杆统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实页位置尚未接入，滑块区间与值为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageSliderBridge()
            bridge.setRange(min = 0, max = 20, step = 1)
            bridge.seek(5)
            snapshot = bridge.beginDrag()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageSliderBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("步进一格", modifier = Modifier.weight(1f)) { snapshot = bridge.nudge(1) }
        InkButton("结束拖拽", modifier = Modifier.weight(1f)) { snapshot = bridge.endDrag() }
    }
}

/** 页缩略图面板：总页 / 当前页 / 标记清单，动作经 [PageThumbBridge] 进 core Host。 */
@Composable
private fun PageThumbPanel() {
    var bridge by remember { mutableStateOf(PageThumbBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无缩略标记，载入演示后查看页码与标记清单", compact = true)
        else -> {
            LedgerRow("总页", snapshot.total.toString())
            LedgerRow("当前页", snapshot.current.toString())
            LedgerRow("标记数", snapshot.marks.size.toString())
            LedgerRow("处置角色", bridge.lastMark().name)
            StatBlock(title = "缩略统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实页缩略标记尚未接入，标记列表为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageThumbBridge()
            bridge.setTotal(20)
            bridge.dataReady(listOf(ThumbMark(3, "annot"), ThumbMark(8, "note")))
            snapshot = bridge.moveTo(5)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageThumbBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("翻到第 12 页", modifier = Modifier.weight(1f)) { snapshot = bridge.moveTo(12) }
    }
}

/** 页面主题面板：主题令牌 / 过渡时长 / 上一主题，动作经 [PageThemeBridge] 进 core Host。 */
@Composable
private fun PageThemePanel() {
    var bridge by remember { mutableStateOf(PageThemeBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未切换主题，载入演示后查看令牌与过渡时长", compact = true)
        else -> {
            LedgerRow("当前主题", snapshot.kind.ifBlank { "—" })
            LedgerRow("背景令牌", snapshot.backgroundToken.ifBlank { "—" })
            LedgerRow("正文令牌", snapshot.textToken.ifBlank { "—" })
            LedgerRow("强调令牌", snapshot.accentToken.ifBlank { "—" })
            LedgerRow("过渡时长 ms", snapshot.transitionMs.toString())
            LedgerRow("上一主题", snapshot.fromKind.ifBlank { "—" })
            StatBlock(title = "主题统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实阅读主题配置尚未接入，主题令牌为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageThemeBridge()
            bridge.switch(kind = "night", transitionMs = 300, nowMs = 1_000L)
            snapshot = bridge.switch(kind = "eyecare", transitionMs = 200, nowMs = 2_000L)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageThemeBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("切纸张", modifier = Modifier.weight(1f)) { snapshot = bridge.switch(kind = "paper", transitionMs = 320, nowMs = 3_000L) }
        InkButton("切夜间", modifier = Modifier.weight(1f)) { snapshot = bridge.switch(kind = "night", transitionMs = 360, nowMs = 4_000L) }
    }
}

/** 翻页动效面板：拖拽比例 / 动效类型 / 帧节拍，动作经 [PageTurnEffectBridge] 进 core Host。 */
@Composable
private fun PageTurnEffectPanel() {
    var bridge by remember { mutableStateOf(PageTurnEffectBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未触发翻页拖拽，载入演示后查看动效比例与节拍", compact = true)
        else -> {
            LedgerRow("动效类型", snapshot.kind.name)
            LedgerRow("拖拽态", snapshot.dragging.toString())
            LedgerRow("拖拽比例", String.format("%.2f", snapshot.dragRatio))
            LedgerRow("定格时长 ms", snapshot.settleMs.toString())
            LedgerRow("最近节拍", bridge.lastTickMs().toString())
            StatBlock(title = "动效统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实触摸拖拽尚未接入，动效比例为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageTurnEffectBridge()
            bridge.beginDrag(0f)
            bridge.drag(0.3f)
            snapshot = bridge.tick(1_000L)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageTurnEffectBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("拖动到 0.6", modifier = Modifier.weight(1f)) { snapshot = bridge.drag(0.6f) }
        InkButton("松手", modifier = Modifier.weight(1f)) { snapshot = bridge.endDrag(1.2f) }
        InkButton("切滑动", modifier = Modifier.weight(1f)) { snapshot = bridge.setKind(TurnKind.SLIDE) }
    }
}

/** 滚动惯性面板：偏移 / 速度 / 边界吸附，动作经 [ScrollBeatBridge] 进 core Host。 */
@Composable
private fun ScrollBeatPanel() {
    var bridge by remember { mutableStateOf(ScrollBeatBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无滚动手势，载入演示后查看偏移与速度", compact = true)
        else -> {
            LedgerRow("偏移 px", snapshot.offsetPx.toString())
            LedgerRow("速度", String.format("%.1f", snapshot.velocityPx))
            LedgerRow("到顶", snapshot.atTop.toString())
            LedgerRow("到底", snapshot.atBottom.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "惯性统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实滚动手势尚未接入，偏移与速度为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ScrollBeatBridge()
            bridge.drag(deltaPx = 40, dtMs = 16)
            snapshot = bridge.tick(nowMs = 1_000L, dtMs = 16)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ScrollBeatBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("甩动", modifier = Modifier.weight(1f)) { snapshot = bridge.fling(600f) }
        InkButton("松手", modifier = Modifier.weight(1f)) { snapshot = bridge.release() }
    }
}

/** 章节分隔线面板：样式层级与选中，动作经 [ChapterRuleBridge] 进 core Host。 */
@Composable
private fun ChapterRulePanel() {
    var bridge by remember { mutableStateOf(ChapterRuleBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无分隔线样式，载入演示后查看层级与选中", compact = true)
        else -> {
            val active = bridge.activeStyle()
            LedgerRow("样式条数", snapshot.styles.size.toString())
            LedgerRow("选中层级", snapshot.activeLevel.toString())
            LedgerRow(
                "命中样式",
                active?.let { "lv${it.level} · 权重 ${"%.1f".format(it.weight)} · 虚线 ${it.dashed}" } ?: "—",
            )
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "分隔线统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实章节分隔线样式配置尚未接入，样式序列为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ChapterRuleBridge()
            bridge.dataReady(
                listOf(ChapterRuleStyle(1, 1.0f, false), ChapterRuleStyle(2, 1.4f, true)),
            )
            snapshot = bridge.setLevel(2)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ChapterRuleBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 字号预览面板：字号行距装配与截断，动作经 [FontPreviewBridge] 进 core Host。 */
@Composable
private fun FontPreviewPanel() {
    var bridge by remember { mutableStateOf(FontPreviewBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未装配预览，载入演示后查看每行字数与截断", compact = true)
        else -> {
            LedgerRow("字号 /10", snapshot.sizeX10.toString())
            LedgerRow("行距倍数 /100", snapshot.ratioX100.toString())
            LedgerRow("每行字数", snapshot.charsPerLine.toString())
            LedgerRow("一屏行数", snapshot.linesPerPage.toString())
            LedgerRow("容量字数", snapshot.capacityChars.toString())
            LedgerRow("截断位", snapshot.cutIndex.toString())
            LedgerRow("提示码", bridge.lastHint() ?: "—")
            StatBlock(title = "预览统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实字号 / 版心尺寸尚未接入，每行字数与截断位为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = FontPreviewBridge()
            snapshot = bridge.assemble(
                sizeX10 = 160,
                ratioX100 = 150,
                pageWidthPx = 320,
                pageHeightPx = 480,
                text = "读书破万卷，下笔如有神。",
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = FontPreviewBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 字号行距规则面板：直设 / 推荐行距，动作经 [FontRuleBridge] 进 core Host。 */
@Composable
private fun FontRulePanel() {
    var bridge by remember { mutableStateOf(FontRuleBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未设定字号行距，载入演示后查看规则与推荐", compact = true)
        else -> {
            LedgerRow("字号 /10", snapshot.sizeX10.toString())
            LedgerRow("行距倍数 /100", snapshot.ratioX100.toString())
            LedgerRow("行高 px", snapshot.lineHeightPx.toString())
            LedgerRow("推荐倍数 /100", snapshot.recommendedRatioX100.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "规则统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实字号行距设置尚未接入，规则档位与推荐值为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = FontRuleBridge()
            bridge.setRule(sizeX10 = 160, ratioX100 = 150)
            snapshot = bridge.recommend(sizeX10 = 160)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = FontRuleBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 避头尾悬挂面板：悬挂 / 挤压判定，动作经 [LineHangingBridge] 进 core Host。 */
@Composable
private fun LineHangingPanel() {
    var bridge by remember { mutableStateOf(LineHangingBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未分析切点，载入演示后查看悬挂与挤压判定", compact = true)
        else -> {
            val last = snapshot.entries.lastOrNull()
            LedgerRow("判定条数", snapshot.entries.size.toString())
            LedgerRow("原始切点", last?.originalCut?.toString() ?: "—")
            LedgerRow("调整切点", last?.adjustedCut?.toString() ?: "—")
            LedgerRow(
                "首尾动作",
                last?.let { "${it.headChar}·${it.headAction} / ${it.tailChar}·${it.tailAction}" } ?: "—",
            )
            LedgerRow("首尾冲突", (last?.bothConflict ?: false).toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "悬挂统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实正文换行切点尚未接入，悬挂 / 挤压判定为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = LineHangingBridge()
            snapshot = bridge.analyze(text = "读书，破万卷。", cutIndex = 3, nowMs = 1_000L)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = LineHangingBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 批注线定位面板：纵向位置与避让，动作经 [LineMarkBridge] 进 core Host。 */
@Composable
private fun LineMarkPanel() {
    var bridge by remember { mutableStateOf(LineMarkBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未定位批注线，载入演示后查看位置与避让", compact = true)
        else -> {
            val first = snapshot.placements.firstOrNull()
            LedgerRow("批注线数", snapshot.placements.size.toString())
            LedgerRow("页高", snapshot.pageHeight.toString())
            LedgerRow("首线偏移", first?.offset?.toString() ?: "—")
            LedgerRow("首线 y", first?.y?.toString() ?: "—")
            LedgerRow("首线避让", (first?.needsAvoid ?: false).toString())
            LedgerRow("首线原因", first?.reason ?: "—")
            StatBlock(title = "定位统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实批注偏移与页边距尚未接入，定位结论为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = LineMarkBridge()
            snapshot = bridge.locate(
                offsets = listOf(0.2f, 0.5f),
                marginTop = 20f,
                marginBottom = 20f,
                lineHeight = 24f,
                pageHeight = 480f,
                nowMs = 1_000L,
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = LineMarkBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 行标尺面板：基线排布与每屏行数，动作经 [PageRulerBridge] 进 core Host。 */
@Composable
private fun PageRulerPanel() {
    var bridge by remember { mutableStateOf(PageRulerBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未测量行标尺，载入演示后查看基线与余量", compact = true)
        else -> {
            LedgerRow("已配置", snapshot.configured.toString())
            LedgerRow("基线条数", snapshot.baselines.size.toString())
            LedgerRow("每屏行数", snapshot.linesPerScreen.toString())
            LedgerRow("底部余量 px", snapshot.leftoverPx.toString())
            LedgerRow("行距步长 px", snapshot.stepPx.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "标尺统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实排版规格尚未接入，基线行与余量为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageRulerBridge()
            snapshot = bridge.measure(
                RulerSpec(
                    charHeight = 16,
                    lineGap = 8,
                    paraGap = 16,
                    topPadding = 20,
                    bottomPadding = 20,
                    viewportHeight = 480,
                ),
                nowMs = 1_000L,
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageRulerBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 页堆面板：栈内页与纵深，动作经 [PageStackBridge] 进 core Host。 */
@Composable
private fun PageStackPanel() {
    var bridge by remember { mutableStateOf(PageStackBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无页堆记录，载入演示后查看栈内页与纵深", compact = true)
        else -> {
            LedgerRow("栈内页数", snapshot.pages.size.toString())
            LedgerRow("纵深", snapshot.depth.toString())
            LedgerRow("栈内标题", snapshot.pages.joinToString(" · ") { it.title }.ifBlank { "—" })
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "页堆统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实页栈记录尚未接入，栈内页为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageStackBridge()
            bridge.dataReady(listOf(StackPage(0, "卷一"), StackPage(1, "卷二")))
            snapshot = bridge.push("卷三")
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageStackBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("弹出栈顶", modifier = Modifier.weight(1f)) { snapshot = bridge.pop() }
    }
}

/** 显示元素显隐面板：可见性矩阵，动作经 [PageShowBridge] 进 core Host。 */
@Composable
private fun PageShowPanel() {
    var bridge by remember { mutableStateOf(PageShowBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未解析可见性矩阵，载入演示后查看元素显隐", compact = true)
        else -> {
            LedgerRow("已解析", snapshot.resolved.toString())
            LedgerRow("当前模式", snapshot.mode)
            snapshot.entries.forEach { entry ->
                LedgerRow(
                    entry.element.name,
                    "可见 ${entry.visible} · 基线 ${entry.baseline} · 覆盖 ${entry.overridden}",
                )
            }
            StatBlock(title = "显隐统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实阅读界面元素显隐状态尚未接入，可见性矩阵为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = PageShowBridge()
            snapshot = bridge.resolve(ShowMode.NORMAL, nowMs = 1_000L)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = PageShowBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("隐藏顶栏", modifier = Modifier.weight(1f)) {
            snapshot = bridge.toggle(ShowElement.HEADER, visible = false, nowMs = 2_000L)
        }
    }
}

/** 卷轴余量面板：余量缺口与建议外露，动作经 [ScrollRodBridge] 进 core Host。 */
@Composable
private fun ScrollRodPanel() {
    var bridge by remember { mutableStateOf(ScrollRodBridge()) }
    var snapshot by remember { mutableStateOf(bridge.snapshot()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未评估滚轴余量，载入演示后查看余量与建议外露", compact = true)
        else -> {
            LedgerRow("余量档位", snapshot.kind.name)
            LedgerRow("滚轴宽 / 杆长", "${snapshot.width} / ${snapshot.rodLen}")
            LedgerRow("已露端", snapshot.exposedEnd.toString())
            LedgerRow("剩余余量", snapshot.remainder.toString())
            LedgerRow("需替换", snapshot.needReplace.toString())
            LedgerRow("建议外露", snapshot.suggestedExposed.toString())
            LedgerRow("原因码", snapshot.reason.ifBlank { "—" })
            StatBlock(title = "余量统计", stage = bridge.mark().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实滚轴测量尚未接入，余量与建议外露为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ScrollRodBridge()
            bridge.evaluate(width = 20, rodLen = 300, exposedEnd = 10, nowMs = 1_000L)
            snapshot = bridge.snapshot()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ScrollRodBridge()
            snapshot = bridge.snapshot()
            seeded = false
        }
    }
}

/** 摆动惯性面板：余速与回弹，动作经 [ScrollSwayBridge] 进 core Host。 */
@Composable
private fun ScrollSwayPanel() {
    var bridge by remember { mutableStateOf(ScrollSwayBridge()) }
    var snapshot by remember { mutableStateOf(bridge.snapshot()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未评估摆动惯性，载入演示后查看余速与回弹", compact = true)
        else -> {
            LedgerRow("惯性档位", snapshot.kind.name)
            LedgerRow("初速度 / 阻尼", "${snapshot.speed} / ${snapshot.damping}")
            LedgerRow("保留帧数", snapshot.retained.toString())
            LedgerRow("当前余速", snapshot.currentSpeed.toString())
            LedgerRow("过冲", snapshot.overshoot.toString())
            LedgerRow("回弹帧数", snapshot.reboundFrames.toString())
            LedgerRow("原因码", snapshot.reason.ifBlank { "—" })
            StatBlock(title = "惯性统计", stage = bridge.mark().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实触摸甩动尚未接入，余速与回弹帧数为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ScrollSwayBridge()
            bridge.evaluate(speed = 400, damping = 8, nowMs = 1_000L)
            snapshot = bridge.snapshot()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ScrollSwayBridge()
            snapshot = bridge.snapshot()
            seeded = false
        }
    }
}

/** 卷轴展开面板：剩余长度与圈数，动作经 [ScrollUnrollBridge] 进 core Host。 */
@Composable
private fun ScrollUnrollPanel() {
    var bridge by remember { mutableStateOf(ScrollUnrollBridge()) }
    var snapshot by remember { mutableStateOf(bridge.snapshot()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未评估卷轴展开，载入演示后查看剩余长度与圈数", compact = true)
        else -> {
            LedgerRow("展开档位", snapshot.kind.name)
            LedgerRow("总长 / 已展开", "${snapshot.totalLen} / ${snapshot.unrolledLen}")
            LedgerRow("剩余长度", snapshot.remainingLen.toString())
            LedgerRow("剩余圈数", snapshot.remainingTurns.toString())
            LedgerRow("展开千分比", snapshot.exposedPermille.toString())
            LedgerRow("完全展开", snapshot.fullyUnrolled.toString())
            StatBlock(title = "展开统计", stage = bridge.mark().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实卷轴展开进度尚未接入，剩余长度与圈数为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ScrollUnrollBridge()
            bridge.evaluate(totalLen = 10_000, unrolledLen = 3_000, axleDiameter = 40, nowMs = 1_000L)
            snapshot = bridge.snapshot()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ScrollUnrollBridge()
            snapshot = bridge.snapshot()
            seeded = false
        }
    }
}

/** 阅读冲刺计时面板：轮次 / 阶段 / 计时，动作经 [ReadingSprintBridge] 进 core Host。 */
@Composable
private fun ReadingSprintPanel() {
    var bridge by remember { mutableStateOf(ReadingSprintBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未开始冲刺，载入演示后查看轮次与计时", compact = true)
        else -> {
            LedgerRow("阶段", snapshot.phase)
            LedgerRow("轮次", snapshot.round.toString())
            LedgerRow("已计 ms", snapshot.elapsedMs.toString())
            LedgerRow("目标", snapshot.goal?.let { "${it.rounds} 轮 / 每轮 ${it.minutesPerRound} 分 / 休 ${it.breakMinutes} 分" } ?: "—")
            LedgerRow("回执标记", bridge.lastMark()?.name ?: "—")
            LedgerRow("回执原因", bridge.reason() ?: "—")
            StatBlock(title = "冲刺统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实阅读冲刺计时尚未接入，轮次 / 阶段 / 时长为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadingSprintBridge()
            bridge.start(SprintGoal(rounds = 3, minutesPerRound = 25, breakMinutes = 5))
            bridge.tick(60_000L)
            snapshot = bridge.state()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadingSprintBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("+1 分钟", modifier = Modifier.weight(1f)) { bridge.tick(60_000L); snapshot = bridge.state() }
        InkButton("跳过休息", modifier = Modifier.weight(1f)) { bridge.skipBreak(); snapshot = bridge.state() }
        InkButton("停止", modifier = Modifier.weight(1f)) { bridge.stop(); snapshot = bridge.state() }
    }
}

/** 阅读主题面板：主题种类与调色板，动作经 [ReadingThemeBridge] 进 core Host。 */
@Composable
private fun ReadingThemePanel() {
    var bridge by remember { mutableStateOf(ReadingThemeBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未切换主题，载入演示后查看种类与调色板", compact = true)
        else -> {
            LedgerRow("主题种类", snapshot.kind.name)
            LedgerRow("自动夜间", snapshot.autoNight.toString())
            LedgerRow(
                "调色板",
                "bg ${snapshot.palette.bg.toString(16)} · fg ${snapshot.palette.fg.toString(16)} · " +
                    "accent ${snapshot.palette.accent.toString(16)} · 对比度 ${"%.1f".format(snapshot.palette.contrast)}",
            )
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "主题统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实阅读主题配置尚未接入，种类与调色板为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = ReadingThemeBridge()
            bridge.setKind(ThemeKind.DAY)
            bridge.autoNight(on = true)
            bridge.lightLevel(lux = 300)
            snapshot = bridge.state()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = ReadingThemeBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton("覆盖调色板", modifier = Modifier.weight(1f)) {
            snapshot = bridge.override(
                ThemePalette(bg = 0xFFF7F1E3, fg = 0xFF2B2620, accent = 0xFFB87333, contrast = 12.5f),
            )
        }
    }
}

/** 手写墨迹读取面板：保留与重采样，动作经 [InkReadBridge] 进 core Host。 */
@Composable
private fun InkReadPanel() {
    var bridge by remember { mutableStateOf(InkReadBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚无笔画数据，载入演示后查看简化与重采样", compact = true)
        else -> {
            LedgerRow("笔画", snapshot.strokeId)
            LedgerRow("原始点数", snapshot.originalCount.toString())
            LedgerRow("保留下标", snapshot.retained.joinToString(",").ifBlank { "—" })
            LedgerRow("重采样下标", snapshot.resampled.joinToString(",").ifBlank { "—" })
            LedgerRow("平方阈值", snapshot.thresholdSq.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "墨迹统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实手写笔画尚未接入，保留 / 重采样下标为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = InkReadBridge()
            snapshot = bridge.dataReady(
                InkStroke("s1", listOf(InkPoint(0, 0), InkPoint(10, 10), InkPoint(20, 20))),
                thresholdSq = 100L,
                resampleCount = 5,
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = InkReadBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 字号空态面板：空态原因与回退档位，动作经 [FontBlankBridge] 进 core Host。 */
@Composable
private fun FontBlankPanel() {
    var bridge by remember { mutableStateOf(FontBlankBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未评估字号空态，载入演示后查看原因与回退档位", compact = true)
        else -> {
            LedgerRow("空态原因", snapshot.reason.name)
            LedgerRow("提示码", snapshot.copyKey.ifBlank { "—" })
            LedgerRow("回退字号 /10", snapshot.fallbackSizeX10.toString())
            LedgerRow("回退倍数 /100", snapshot.fallbackRatioX100.toString())
            StatBlock(title = "空态统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实字号设置与损坏标志尚未接入，空态原因与回退档位为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = FontBlankBridge()
            snapshot = bridge.evaluate(sizeX10 = 160, widthPx = 320, corruptFlag = 0)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = FontBlankBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 版心压线位面板：内框与边距，动作经 [FrameLineBridge] 进 core Host。 */
@Composable
private fun FrameLinePanel() {
    var bridge by remember { mutableStateOf(FrameLineBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未设定版心，载入演示后查看内框与边距", compact = true)
        else -> {
            LedgerRow("版心宽 / 高", "${snapshot.pageW} / ${snapshot.pageH}")
            LedgerRow("内距", snapshot.inset.toString())
            LedgerRow("内框宽 / 高", "${snapshot.innerW} / ${snapshot.innerH}")
            LedgerRow("左右边距", snapshot.marginSide.toString())
            LedgerRow("上下边距", snapshot.marginTop.toString())
            LedgerRow("缩版心", snapshot.shrink.toString())
            StatBlock(title = "压线统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实版心尺寸与内距尚未接入，内框与边距为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = FrameLineBridge()
            snapshot = bridge.setPage(pageW = 320, pageH = 480, inset = 16, nowMs = 1_000L)
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = FrameLineBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 书口描线面板：线数与余量，动作经 [GiltLineBridge] 进 core Host。 */
@Composable
private fun GiltLinePanel() {
    var bridge by remember { mutableStateOf(GiltLineBridge()) }
    var snapshot by remember { mutableStateOf(bridge.snapshot()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未诊断描线排布，载入演示后查看线数与余量", compact = true)
        else -> {
            val s = snapshot
            LedgerRow("线宽 / 间距", s?.let { "${it.width} / ${it.spacing}" } ?: "—")
            LedgerRow("可容纳线数", s?.lines.toString())
            LedgerRow("余量", s?.remainder.toString())
            LedgerRow("首尾余量", s?.let { "${it.headMargin} / ${it.tailMargin}" } ?: "—")
            LedgerRow("居中偏移", s?.centerOffset.toString())
            LedgerRow("需居中", s?.needCenter.toString())
            LedgerRow("原因码", bridge.reason() ?: "—")
            StatBlock(title = "描线统计", stage = "Result", stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实线宽 / 间距尚未接入，可容纳线数与余量为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = GiltLineBridge()
            bridge.diagnose(width = 320, spacing = 24, nowMs = 1_000L)
            snapshot = bridge.snapshot()
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = GiltLineBridge()
            snapshot = bridge.snapshot()
            seeded = false
        }
    }
}

/** 注音行排面板：分行容量与留白，动作经 [RubyLineBridge] 进 core Host。 */
@Composable
private fun RubyLinePanel() {
    var bridge by remember { mutableStateOf(RubyLineBridge()) }
    var snapshot by remember { mutableStateOf(bridge.state()) }
    var seeded by remember { mutableStateOf(false) }

    when {
        !seeded -> InkEmptyState(message = "尚未计算注音分行，载入演示后查看容量与留白", compact = true)
        else -> {
            LedgerRow("分行数", snapshot.lineCount.toString())
            LedgerRow("每行容量", snapshot.capacity.toString())
            LedgerRow("上下留白", "${snapshot.topPad} / ${snapshot.bottomPad}")
            LedgerRow("基线偏移", snapshot.baselineOffset.toString())
            LedgerRow("处置标记", bridge.lastMark().name)
            StatBlock(title = "注音统计", stage = bridge.stage().name, stats = bridge.stats().snapshot())
            DemoDataSourceNote("真实注音文本与行宽尚未接入，分行容量与留白为演示样例")
        }
    }
    Spacer(Modifier.height(ComponentTokens.spaceLg))
    Row(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(ComponentTokens.spaceLg)) {
        InkButton(stringResource(R.string.reader_core_panel_load_demo), modifier = Modifier.weight(1f)) {
            bridge = RubyLineBridge()
            snapshot = bridge.line(
                unitHeight = 10,
                lineHeight = 24,
                maxWidth = 300,
                unitWidth = 10,
                unitCount = 20,
                nowMs = 1_000L,
            )
            seeded = true
        }
        InkButton(stringResource(R.string.reader_core_panel_reset), variant = InkButtonVariant.SECONDARY, modifier = Modifier.weight(1f)) {
            bridge = RubyLineBridge()
            snapshot = bridge.state()
            seeded = false
        }
    }
}

/** 演示样例标注：显式声明本面板数值未接入真实数据源，避免把演示数值伪装成真实读数。 */
@Composable
private fun DemoDataSourceNote(reason: String) {
    Spacer(Modifier.height(ComponentTokens.spaceMd))
    BasicText(
        text = "演示样例：未接入真实数据源（$reason）。下列数值仅为状态机演示，不代表真实阅读读数。",
        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 12.sp),
    )
}

/** 单个统计块：状态枚举 + 累计计数键值表；空态 / 失败态落兜底文案。 */
@Composable
private fun StatBlock(title: String, stage: String, stats: Map<String, Int>) {
    Column(Modifier.fillMaxSize()) {
        BasicText(text = title, style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 15.sp))
        Spacer(Modifier.height(6.dp))
        when (stage) {
            "Empty" -> InkEmptyState(message = "暂无$title记录", compact = true)
            "Failed" -> InkEmptyState(
                message = "$title状态不可用，已保留上次结果",
                state = ComponentVisualState.OFFLINE,
                compact = true,
            )
            else -> stats.forEach { (key, value) ->
                Row {
                    BasicText(
                        text = key,
                        style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
                    )
                    Spacer(Modifier.width(ComponentTokens.spaceLg))
                    BasicText(
                        text = value.toString(),
                        style = TextStyle(color = ComponentTokens.textPrimary, fontSize = 13.sp),
                    )
                }
            }
        }
    }
}

/** 台账面板内一行「标签 + 值」；[accent] 用于空态 / 失败原因。 */
@Composable
private fun LedgerRow(label: String, value: String, accent: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        BasicText(label, TextStyle(color = ComponentTokens.textTertiary, fontSize = 13.sp))
        BasicText(
            value,
            TextStyle(
                color = if (accent) ComponentTokens.brandCopper else ComponentTokens.textPrimary,
                fontSize = 15.sp,
            ),
        )
    }
}

/** 趋势枚举人读标签；封闭四态全覆盖，未知名回落原文。 */
private fun trendLabel(trend: Trend): String = when (trend) {
    Trend.Up -> "上升"
    Trend.Down -> "下降"
    Trend.Flat -> "持平"
    Trend.None -> "不可比"
}

/** 毫秒 → 人读时长（小时 / 分钟 / 秒）；0 落「0秒」。 */
private fun formatLedgerMs(ms: Long): String {
    if (ms <= 0L) return "0秒"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return buildString {
        if (hours > 0) append("${hours}小时")
        if (minutes > 0) append("${minutes}分钟")
        if (seconds > 0 || isEmpty()) append("${seconds}秒")
    }
}

/** 测试 / 演示可进退时钟：时刻由外部改写，Host 自身不读系统时钟。 */
private class MutableClock(var now: Long) : ClockPort {
    override fun nowMillis(): Long = now
}
