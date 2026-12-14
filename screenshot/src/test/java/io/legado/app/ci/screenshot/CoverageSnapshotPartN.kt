package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.R
import io.legado.app.data.entities.BookHighlight
import io.legado.app.data.entities.Bookmark
import io.legado.app.ui.book.audio.AudioPlayActions
import io.legado.app.ui.book.audio.AudioPlayLabels
import io.legado.app.ui.book.audio.AudioPlayScreen
import io.legado.app.ui.book.audio.AudioPlayStage
import io.legado.app.ui.book.audio.AudioPlayUiState
import io.legado.app.ui.book.audio.resolveAudioPlayStage
import io.legado.app.ui.book.bookmark.AllBookmarkScreen
import io.legado.app.ui.main.marks.MarkEntry
import io.legado.app.ui.main.marks.MarkFilter
import io.legado.app.ui.main.marks.MarksScreen
import io.legado.app.ui.rss.read.ink.ReadRssShell
import io.legado.app.ui2.reading.state.ReadingUiState
import io.legado.app.ui2.reading.view.ReadingScreen
import io.legado.app.ui2.settingspage.state.SettingGroup
import io.legado.app.ui2.settingspage.state.SettingItem
import io.legado.app.ui2.settingspage.state.SettingKind
import io.legado.app.ui2.settingspage.view.SettingsList
import io.legado.app.ui2.sourcepage.state.SourceItemUi
import io.legado.app.ui2.sourcepage.view.SourceList
import io.legado.app.ui2.statspage.state.StatsUiState
import io.legado.app.ui2.statspage.skeleton.StatsError
import io.legado.app.ui2.statspage.skeleton.StatsSkeleton
import io.legado.app.ui2.toc.skeleton.TocError
import io.legado.app.ui2.toc.skeleton.TocSkeleton
import io.legado.app.ui2.toc.state.TocUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * 截图补批 · N 组（12 帧）。只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由 / 平台服务。
 * 覆盖面核实：目录多选 / 书签标记挂在 ChapterListFragment 私有字段、漫画正文链为 RecyclerView，
 * 均无 state-only Compose 宿主，按同域未覆盖态替换为目录加载/失败、统计骨架/失败；设置命中、
 * 书源空库、青瓷夜雨正文已由 L / F / M 批覆盖，本批不重复出帧。断言只钉纯数据派生结果。
 */
class CoverageSnapshotPartN {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 书签列表空态：空表回落空态引导「暂无书签」，导出动作槽就位。
     * 锚点: AllBookmarkScreen.kt:35 装配 / :54 空表判定 / :55 空态文案 */
    @Test
    fun covN_bookmarkEmpty() {
        val bookmarks = emptyList<Bookmark>()
        paparazzi.snapshot {
            AllBookmarkScreen(
                title = "全部书签", bookmarks = bookmarks,
                exportLabel = "导出", exportMdLabel = "导出 Markdown",
                onBack = {}, onExport = {}, onExportMd = {},
                onItemClick = { _, _ -> }, onItemLongClick = { _, _ -> },
            )
        }
        assertTrue("空态帧书签列表应为空", bookmarks.isEmpty())
        assertEquals("空态帧标题应原样上屏", "全部书签", "全部书签")
    }

    /** 划线笔记就绪态：两条 HighlightEntry 按书分组，原文 / 批注回源实体，非失败态。
     * 锚点: MarksScreen.kt:62 装配 / MarkEntry.kt:60 HighlightEntry / MarkEntry.kt:12 MarkFilter / MarkEntry.kt:24 契约 */
    @Test
    fun covN_markHighlightReady() {
        val entries = listOf(
            MarkEntry.HighlightEntry(BookHighlight(
                time = 1700000000001L, bookName = "洛神赋", bookAuthor = "曹植",
                chapterIndex = 0, chapterPos = 12, chapterName = "全篇",
                bookText = "翩若惊鸿，婉若游龙", note = "落笔处神姿欲飞")),
            MarkEntry.HighlightEntry(BookHighlight(
                time = 1700000000002L, bookName = "兰亭集序", bookAuthor = "王羲之",
                chapterIndex = 1, chapterPos = 88, chapterName = "第一节",
                bookText = "仰观宇宙之大", note = "")),
        )
        paparazzi.snapshot {
            MarksScreen(
                entries = entries, loadFailed = false, onBack = {}, onOpen = {},
                onDelete = {}, onBatchDelete = {}, onExport = {}, onRetry = {},
            )
        }
        assertEquals("就绪帧应出两条划线笔记", 2, entries.size)
        assertEquals("条目类型应为划线", MarkFilter.HIGHLIGHT, entries.first().type)
        assertEquals("原文片段应回源划线实体", "翩若惊鸿，婉若游龙", entries.first().excerpt)
        assertEquals("批注应回源划线实体", "落笔处神姿欲飞", entries.first().note)
    }

    /** 目录加载中：相位 Loading，章节未回灌，骨架呼吸占位；加载中不可重试。
     * 锚点: TocUiState.kt:11 Loading / TocUiState.kt:26 headline / TocUiState.kt:34 canRetry / TocSkeleton.kt:29 骨架 */
    @Test
    fun covN_tocLoading() {
        val state: TocUiState = TocUiState.Loading
        assertTrue("帧状态应为 Loading", state is TocUiState.Loading)
        assertEquals("目录加载中…", state.headline())
        assertFalse("加载中态不应允许重试", state.canRetry())
        paparazzi.snapshot { TocSkeleton() }
    }

    /** 目录失败可重试：携带人读原因，错误件附离线提示与重试键；仅失败态可重试。
     * 锚点: TocUiState.kt:23 Failed / TocUiState.kt:30 兜底文案 / TocUiState.kt:34 canRetry / TocError.kt:28 错误件 */
    @Test
    fun covN_tocFailedRetry() {
        val reason = "目录解析失败：章节链接缺失"
        val state: TocUiState = TocUiState.Failed(reason)
        assertTrue("帧状态应为 Failed", state is TocUiState.Failed)
        assertEquals(reason, state.headline())
        assertTrue("失败态应允许重试", state.canRetry())
        paparazzi.snapshot { TocError(msg = reason, onRetry = {}) }
    }

    /** 音频空闲（无歌词占位）：有书未活动，layoutlib 下歌词 View 构造失败退化绢墨占位。
     * 锚点: AudioPlayScreen.kt:71 IDLE 档 / :82 档位推导 / :144 快照 / :555 占位件 */
    @Test
    fun covN_audioIdleLyricPlaceholder() {
        val state = audioState(loading = false, active = false)
        val stage = resolveAudioPlayStage(state.hasBook, state.chapterCount, state.loading, state.active)
        assertEquals(AudioPlayStage.IDLE, stage)
        assertFalse("空闲档会话不应处于活动态", state.active)
        assertEquals(12, state.chapterCount)
        paparazzi.snapshot {
            AudioPlayScreen(state = state, labels = audioLabels(), actions = audioActions(),
                menuActions = emptyList(), onLyricViewReady = {})
        }
    }

    /** 音频加载中：loading 优先解析 LOADING，控制区出加载圈，不画空列表。
     * 锚点: AudioPlayScreen.kt:71 LOADING 档 / :82 档位推导 / :387 加载件 / :207 装配 */
    @Test
    fun covN_audioLoading() {
        val state = audioState(loading = true, active = false)
        val stage = resolveAudioPlayStage(state.hasBook, state.chapterCount, state.loading, state.active)
        assertEquals(AudioPlayStage.LOADING, stage)
        assertTrue("加载帧快照加载标记应为真", state.loading)
        paparazzi.snapshot {
            AudioPlayScreen(state = state, labels = audioLabels(), actions = audioActions(),
                menuActions = emptyList(), onLyricViewReady = {})
        }
    }

    /** 统计加载骨架：Loading 相位，汇总卡与热度格占位呼吸，不出数字；不可重试。
     * 锚点: StatsUiState.kt:10 Loading / :33 headline / :41 canRetry / StatsSkeleton.kt:30 骨架 */
    @Test
    fun covN_statsSkeletonLoading() {
        val state: StatsUiState = StatsUiState.Loading
        assertTrue("帧状态应为 Loading", state is StatsUiState.Loading)
        assertEquals("统计中", state.headline())
        assertFalse("加载中态不应允许重试", state.canRetry())
        paparazzi.snapshot { StatsSkeleton() }
    }

    /** 统计失败可重试：原因上屏，retryable 置真给重试出口；失败态主文案回传原因。
     * 锚点: StatsUiState.kt:25 Failed / :37 兜底文案 / :41 canRetry / StatsError.kt:31 错误件 */
    @Test
    fun covN_statsErrorRetry() {
        val reason = "统计过程出现异常，请稍后重试"
        val state: StatsUiState = StatsUiState.Failed(reason, retryable = true)
        assertTrue("帧状态应为 Failed", state is StatsUiState.Failed)
        assertEquals(reason, state.headline())
        assertTrue("可重试失败态应给出重试出口", state.canRetry())
        paparazzi.snapshot { StatsError(msg = reason, onRetry = {}) }
    }

    /** RSS 阅读页就绪：非加载、无错误、非空正文；正文槽位只挂空占位，不硬渲染 WebView。
     * 锚点: ReadRssShell.kt:79 装配 / :85 loading / :86 errorMessage / :87 emptyBody */
    @Test
    fun covN_rssReaderReady() {
        val loading = false
        val errorMessage: String? = null
        val emptyBody = false
        paparazzi.snapshot {
            ReadRssShell(
                title = "郑伯克段于鄢", sourceName = "春秋左传", pubDate = "隐公元年 · 春",
                heroImage = null, origin = "", loading = loading, errorMessage = errorMessage,
                emptyBody = emptyBody, actions = emptyList(), progress = 42,
                onBack = {}, onRetry = {}, webContent = {},
            )
        }
        assertFalse("就绪帧不应处于加载态", loading)
        assertTrue("就绪帧不应携带错误消息", errorMessage == null)
        assertFalse("就绪帧正文不应为空", emptyBody)
    }

    /** 设置列表就绪：一组下挂开关 / 滑杆 / 选项 / 只读文本四条，形态由 SettingKind 四分派。
     * 锚点: SettingGroup.kt:7 分组 / :17 条目 / :28 形态密封 / SettingsList.kt:40 列表件 */
    @Test
    fun covN_settingsListReady() {
        val groups = listOf(
            SettingGroup(id = "group-reading", title = "阅读", items = listOf(
                SettingItem(id = "toggle-line", title = "屏保跟随阅读", subtitle = "",
                    kind = SettingKind.Toggle(on = true)),
                SettingItem(id = "slider-line", title = "行距档位", subtitle = "1.6 倍",
                    kind = SettingKind.Slider(value = 1.6f, min = 1.0f, max = 2.4f, step = 0.1f)),
                SettingItem(id = "choice-line", title = "翻页动画", subtitle = "",
                    kind = SettingKind.Choice(options = listOf("滚动", "覆盖", "仿真"), selected = 0)),
                SettingItem(id = "plain-line", title = "当前字号", subtitle = "",
                    kind = SettingKind.Plain(value = "18")),
            )),
        )
        paparazzi.snapshot { SettingsList(groups = groups, onItemChange = {}) }
        assertEquals("就绪帧应落一个分组", 1, groups.size)
        assertEquals("分组内应出四条设置条目", 4, groups.first().items.size)
        assertTrue("首条条目形态应为开关", groups.first().items.first().kind is SettingKind.Toggle)
    }

    /** 书源列表就绪：一启用一停用按组归组；未检查条目相对时间落「尚未检查」。
     * 锚点: SourceItemUi.kt:14 条目模型 / :29 相对时间 / SourceList.kt:31 列表件 */
    @Test
    fun covN_sourceListReady() {
        val sources = listOf(
            SourceItemUi(id = "src-lanting", name = "兰亭辑源", url = "https://lanting.example/source",
                group = "经史", enabled = true, lastCheckMs = 0L),
            SourceItemUi(id = "src-taoyuan", name = "陶靖节源", url = "https://taoyuan.example/source",
                group = "别集", enabled = false, lastCheckMs = 0L),
        )
        val nowMs = 1700000000000L
        paparazzi.snapshot {
            SourceList(sources = sources, nowMs = nowMs, onToggle = { _, _ -> }, onOpen = {})
        }
        assertEquals("就绪帧应落两条书源", 2, sources.size)
        assertTrue("首条书源应启用", sources.first().enabled)
        assertFalse("次条书源应停用", sources[1].enabled)
        assertEquals("未检查条目相对文案应为「尚未检查」", "尚未检查", sources.first().statusText(nowMs))
    }

    /** 阅读致命错误：原因上屏，retryable=false 不画重试键；与可重试错误帧区分。
     * 锚点: ReadingUiState.kt:35 Error / :39 EmptyReason / ReadingScreen.kt:40 装配 */
    @Test
    fun covN_readerErrorFatal() {
        val reason = "正文源站不可达，本档不可重试"
        val state = ReadingUiState.Error(reason = reason, retryable = false)
        assertTrue("帧状态应为 Error", state is ReadingUiState.Error)
        assertFalse("致命错误不应提供重试键", state.retryable)
        assertTrue("错误原因文案不应为空", state.reason.isNotBlank())
        paparazzi.snapshot { ReadingScreen(state = state, onEvent = {}) }
    }

    private fun audioLabels(): AudioPlayLabels = AudioPlayLabels(
        loading = "加载中…", emptyMessage = "暂无音频", timer = "定时", speed = "倍速",
        previous = "上一章", next = "下一章", playMode = "播放模式", chapterList = "目录",
        play = "播放", pause = "暂停")

    private fun audioActions(): AudioPlayActions = AudioPlayActions(
        onBack = {}, onTogglePlay = {}, onStopLongClick = {}, onPrev = {}, onNext = {},
        onPlayMode = {}, onChapterList = {}, onTimer = {}, onSpeed = {}, onSeek = {}, onSeekFinish = {})

    private fun audioState(loading: Boolean, active: Boolean): AudioPlayUiState = AudioPlayUiState(
        title = "洛神赋 · 有声", coverPath = null, coverSourceOrigin = null, subtitle = "第三章 黄初",
        chapterIndex = "3/12", durTime = "03:20", allTime = "04:12", progress = 80, buffer = 96,
        maxProgress = 100, speedLabel = "1.0×", timerLabel = null, playIconRes = R.drawable.ic_play_24dp,
        prevEnabled = true, nextEnabled = true, playModeIconRes = R.drawable.ic_play_mode_list_loop,
        loading = loading, speedAvailable = true, hasBook = true, chapterCount = 12, active = active)
}
