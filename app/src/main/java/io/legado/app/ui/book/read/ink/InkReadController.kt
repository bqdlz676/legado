package io.legado.app.ui.book.read.ink

import android.content.Context
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Rect
import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.sfx.SfxPlaybackEntry
import io.legado.app.constant.PreferKey
import io.legado.app.data.entities.BookHighlight
import io.legado.app.ui.config.readercore.bridge.PageFooterBridge
import io.legado.app.ui.config.readercore.bridge.PageHeaderBridge
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.bubble.BubbleContent
import io.legado.app.help.bubble.BubbleKind
import io.legado.app.help.bubble.BubbleResolver
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.page.entities.TextPage
import io.legado.app.ui.book.read.vertical.VerticalLayoutEngine
import io.legado.app.ui.book.read.vertical.VerticalLayoutEngineFactory
import io.legado.app.ui.book.read.vertical.VerticalPage
import io.legado.app.ui.book.read.vertical.VerticalPxResolver
import io.legado.app.ui.book.read.vertical.verticalBodyText
import io.legado.app.ui.book.read.vertical.verticalTitle
import io.legado.app.ui.book.read.ink.scroll.ScrollModeSession
import io.legado.app.utils.dpToPx
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefString
import io.legado.app.utils.runCatchingCancellable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 阅读页三引擎接线宿主（U5-A ↔ V1 竖排 / C2 气泡 / C1 时空锚）。
 *
 * 状态源（R5，B4-06）：章 / 页 / 进度 / 样式真值唯一在 [ReadBook]——
 * 书 [ReadBook.book]、当前章 [ReadBook.curTextChapter]、章序号 [ReadBook.durChapterIndex]、
 * 章内位置 [ReadBook.durChapterPos]、页序号 [ReadBook.durPageIndex] 一律从 [ReadBook] 读；
 * 进章 / 翻页 / 进度跳转的变更一律写回 [ReadBook]（[openChapter] / moveToNextPage /
 * moveToPrevPage / moveToNextChapter / moveToPrevChapter / setPageIndex）。本类不自存第二份
 * 章文本 / 章标题 / 章标识 / 进度真值；两级缓存只作提速，渲染侧页序计数随引擎派生。
 *
 * 闭环链路：
 *  1. [syncChapterFromReadBook]：从 [ReadBook] 取当前书 / 章锚定时空总线，清气泡热缓存后重排。
 *  2. [probeChar]：支线开启时触摸点先走支线会话 [VerticalBranchSession.hitTest]，字命中优先于
 *     边缘翻页，气泡锚点矩形取支线页真实字位；支线关闭 / 掉线回退后才走 [VerticalLayoutEngine.hitTest]。
 *  3. [requestBubble]：把命中段的 (paragraphText, pos) 喂给 [BubbleResolver.resolve]，
 *     锚点传共享总线 [ContextAnchor]；Resolver 内部 Missing 兜底，壳侧不空气泡。
 *  4. [turnPage]：掀角动画期间屏蔽新翻页；支线章内翻页走支线自有页序列，支线首 / 末页边界续接
 *     [ReadBook.moveToNextChapter] / [ReadBook.moveToPrevChapter]；支线关闭时页内翻页走
 *     [ReadBook.moveToNextPage] / [ReadBook.moveToPrevPage]，章边界落空再续接翻章通道。
 *  5. [switchCandidate]：候选循环切换，按候选裸查询词走 [BubbleResolver.queryToken] 重解析回填。
 *
 * 不变式（归位口径，B4-05 / B4-06）：
 *  - 三引擎编排唯一收口在本类：分页引擎·竖排模式 / 气泡 Resolver / 时空锚的接线顺序与翻页闸串联
 *    只此一份，壳层与手势层不经第二控制器重复编排；
 *  - 缓存口径：[bubbleCache] 按「章 + 页 + 段 + 字位」缓存解析结果；章正文 / 进度 / 样式
 *    真值唯一在 [ReadBook]（R5），本类不自存章正文 / 标题 / 标识 / 进度镜像；前后相邻章预热
 *    由 [ReadBook] 内部邻章加载承担，控制器不另存正文副本；
 *  - Context 注入槽：构造期传入一次；偏好读取走 applicationContext，本类不把 Activity
 *    写进任何 object / companion / 全局总线；View 构造所需 themed Context 仅存活于本实例，
 *    随宿主销毁由 [release] 摘挂；
 *  - 重复 attach 幂等：View 监听只在 init 挂一次，[syncChapterFromReadBook] 重复调用只刷新章 /
 *    缓存 / 排版，不重复注册监听、不叠第二份回调。
 *
 * 性能（切片-08）：
 *  - 前后相邻章由 [ReadBook] 预载，翻章即取已就绪邻章，不等正文二次加载，章节切换 0 白屏；
 *  - 气泡解析结果按「章 + 页 + 段 + 字位」进 [bubbleCache]，同一页反复点同一字不重走解析链。
 *
 * 边界兜底：空正文 / 空尺寸 / 越界命中 / 字典缺失全部 runCatching 降级，不崩、不空白态。
 */
class InkReadController(
    private val context: Context,
) : ReaderShellHost {

    /**
     * 偏好读取专用上下文：取 applicationContext，避免偏好链路持有 Activity；
     * 应用上下文缺失的极端封装下回退构造入参，偏好读取仍有兜底。
     */
    private val prefsContext: Context = context.applicationContext ?: context

    /** 竖排正文自绘 View，作为壳底层引擎 View 传入 [InkReaderShell]。 */
    val pageView: VerticalPageView = VerticalPageView(context)

    private var engine: VerticalLayoutEngine? = null

    /**
     * 竖排支线会话（X16）：持有支线自有页序列、当前页序号与命中索引；支线关闭 / 掉线回退时为 null。
     * 章内 prev/next 与逐字命中优先走本会话，不再借旧引擎分页与字位表。
     */
    private var branchSession: VerticalBranchSession? = null

    /** 当前引擎构造时所用样式配置的指纹；与 [currentStyleKey] 不一致即废弃旧引擎重建。 */
    private var engineStyleKey: Long? = null

    /**
     * 引擎页序回选页存档（X43 接线一）：进章 / 恢复阅读位置时从 [EnginePageIndexStore] 读入；
     * 页表就绪后按引擎页序号 + 行序号区间落点，读不到 / 章号不符 / 页序落不回时回落字符偏移。
     * 同一章只消费一次：消费后置空并记章号，避免重复回源把用户已翻的页拉回存档页。
     */
    private var engineResumeMark: EnginePageIndexStore.EnginePageMark? = null
    private var engineResumeConsumedChapter = -1

    /**
     * 被动出场扫描协程作用域（Q-783）：人名匹配是 CPU 密集活，挂 Default 调度离开主线程；
     * 独立于生命周期 scope，release 时整体 cancel，避免控制器闭包持有已销毁宿主。
     */
    private val scanScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * 气泡交互协程作用域：点按 / 候选切换的重计算在 [withContext(Dispatchers.Default)] 里离主线程，
     * 协程默认挂主线程调度，算完回填 [bubbleContent] 仍回主线程写状态；release 时整体 cancel。
     * 为什么独立于 [scanScope]：被动扫描是章级长任务，气泡是点级短任务，生命周期互不拖累。
     */
    private val bubbleScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** 当前章被动扫描任务引用：切章 / 摘挂前 cancel，旧章匹配结果不得写入新章记录。 */
    private var appearanceScanJob: Job? = null

    /** 气泡解析在途任务引用：新点按 / 候选切换先取消旧任务，旧结果不得回填新选中。 */
    private var bubbleJob: Job? = null

    /**
     * 气泡请求代际计数：每次点按 / 切换 +1；回填前比对代际，
     * 防止并发乱序下先发起的慢任务后完成，把旧气泡盖到用户最新选中上。
     */
    private var bubbleSeq: Long = 0L

    /** 已扫描完成（或已启动扫描）的章 id：同一章重复回源不重复扫；写层另有同书同章去重兜底。 */
    private var lastScannedChapterId: String? = null

    /** 气泡解析结果按页缓存：同一页反复点同一字直接回填，不重走 Provider 链。 */
    private val bubbleCache = object : LinkedHashMap<String, BubbleContent>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BubbleContent>?): Boolean =
            size > BUBBLE_CACHE_MAX
    }

    // ---------- 暴露给 Compose 壳的视图状态（派生自 ReadBook，非第二份真值） ----------

    /** 当前气泡内容；null = 无气泡（Resolver 未收录时也由其产出 Missing 兜底）。 */
    var bubbleContent by mutableStateOf<BubbleContent?>(null)
        private set

    /** 阅读进度 0f..1f；由 ReadBook 当前章 / 页派生，不在壳内另存进度真值。 */
    var progress by mutableStateOf(0f)
        private set

    /** 翻页计数：变化即关气泡。 */
    var pageTick by mutableStateOf(0)
        private set

    /** 滚动计数：变化即关气泡（竖排翻页通道暂并入 pageTick，预留滚动扩展位）。 */
    var scrollTick by mutableStateOf(0)
        private set

    // ── patch210 本批：页眉页脚 / 全书搜索 / 高亮笔记 / 词典 / 脚注壳层状态 ──

    /** 页眉页脚四段快照；由 [publishChrome] 从 ReadBook 派生，不自存章 / 页真值。 */
    var chromeSegments by mutableStateOf(InkChromeSegments())
        private set

    /** 全书搜索命中状态；检索本体在外部 SearchContentActivity，回传清单由本态承接。 */
    var bookSearchState by mutableStateOf(BookSearchState())
        private set

    /** 高亮 / 笔记列表与编辑位；真值在 ReadBook.highlights，本态只持壳层快照。 */
    val highlightNoteState = InkHighlightNoteState()

    /** 脚注登记表与面板状态。 */
    val footnoteState = InkFootnoteState()

    /** 待查词典词条；非空表示选词通道已交词典入口，Activity 据此弹外部 DictDialog。 */
    var pendingDictWord by mutableStateOf<String?>(null)
        private set

    /** 待发起的全书搜索词；非空表示面板请求外部检索，Activity 据此拉起 SearchContentActivity。 */
    var pendingBookSearchQuery by mutableStateOf<String?>(null)
        private set

    // ── D20 阅读设置簇：模式 / 主题 / 目录 / 高亮档 / 书摘 / 计时壳层状态 ──

    /** 古今排版模式状态；偏好缺省 / 缺失回落古籍竖排。 */
    val modeState: D20ReaderModeState = D20ReaderModeState(
        initialEnabled = prefsContext.getPrefBoolean(D20PrefKeys.MODERN_HORIZONTAL_ENABLED, false),
        onPersistEnabled = { enabled ->
            prefsContext.putPrefBoolean(D20PrefKeys.MODERN_HORIZONTAL_ENABLED, enabled)
        },
    )

    /**
     * 卷轴模式会话（§3.4，可选支线）：默认关闭回落竖排；进入 / 退出事件交 core 卷轴匣状态机，
     * 持久化布尔走偏好端口。列数在翻转时按当前章字数估算上报，挤压判定由内核收口。
     */
    val scrollSession: ScrollModeSession = ScrollModeSession(
        initialEnabled = prefsContext.getPrefBoolean(D20PrefKeys.SCROLL_MODE_ENABLED, false),
        onPersist = { enabled ->
            prefsContext.putPrefBoolean(D20PrefKeys.SCROLL_MODE_ENABLED, enabled)
        },
    )

    /** 当前是否卷轴模式；壳层按此分支正文面。 */
    val isScrollMode: Boolean get() = scrollSession.isEnabled

    /**
     * 支线开关当前值（阅读设置面板装配读取；真值归 [ReadBookConfig.verticalEnabled]，默认 false）。
     */
    val verticalEnabled: Boolean get() = ReadBookConfig.verticalEnabled

    /**
     * X6 竖排支线回退提示：非空表示竖排支线本次未能出竖排、已回退既有渲染路径；
     * 文案由旁路件 [VerticalRenderBranch] 给出，供阅读设置面展示。null = 未发生回退。
     */
    var verticalFallbackHint by mutableStateOf<String?>(null)
        private set

    /** 阅读主题档位；非法档位名由 [ReaderTheme.byLabel] 回落纸白。 */
    val themeState: D20ThemeState = D20ThemeState(
        initial = ReaderTheme.byLabel(prefsContext.getPrefString(D20PrefKeys.MODERN_HORIZONTAL_THEME).orEmpty()),
        onPersist = { theme ->
            prefsContext.putPrefString(D20PrefKeys.MODERN_HORIZONTAL_THEME, theme.label)
        },
    )

    /** 目录形态状态：方向与阅读预设同源；切换保留选中项与滚动锚定。 */
    val tocState: D20TocState = D20TocState(
        initial = emptyList(),
        orientation = if (modeState.isHorizontal) ReaderScript.ModernHorizontal else ReaderScript.ClassicalVertical,
    )

    /** 书摘分享入口状态：只持有选中段，截图 / 导出走既有卡片链路。 */
    val shareEntry: D20ShareEntryState = D20ShareEntryState()

    /**
     * 分享卡预览状态机：承接 [shareEntry] 装配的卡面入参快照，驱动预览开合 / 导出请求 /
     * 结果回执状态迁移。本件不持 Bitmap / Context / Uri 句柄；位图截图与落盘走既有卡片
     * 导出函数（GraphicsLayer 截图通道待接，见阻塞清单2），本控制器只转发状态迁移。
     */
    val sharePreview: D20SharePreviewState = D20SharePreviewState()

    /** 高亮类型菜单状态：选档映射既有 HighlightStyle 族。 */
    val highlightMenu: D20HighlightMenuState = D20HighlightMenuState()

    /** 阅读计时器：快照与目标经偏好端口持久化；生命周期由 Activity onStart / onStop 挂接。 */
    val timer: D20ReadingTimer = D20ReadingTimer(D20PrefsStore(prefsContext))

    /** 页眉桥：窄槽取舍 / 截断位收口在 core pageheader，本桥只做口径换算。 */
    private val headerBridge = PageHeaderBridge()

    /** 页脚桥：页码 / 进度 / 剩余分钟取舍收口在 core pagefooter。 */
    private val footerBridge = PageFooterBridge()

    /** 朗读切换回调：由宿主 Activity 灌入（起 / 停朗读服务），控制器不直接碰 Service 生命周期。 */
    var onReadAloudToggle: (() -> Unit)? = null

    /**
     * 壳内选区宿主（N05 最后一跳）：由 [InkReaderShell] 组合后回写；Activity 侧的选区 /
     * 高亮回调经此触达选区入口。null = 壳尚未挂载，回调侧做空操作，不持有第二份选区真值。
     */
    var selectionHost: InkSelectionHost? = null

    init {
        pageView.onSizeChanged = { w, h -> layoutIfNeeded(w, h) }
        // 掀角动画结束后由 View 复位动画中屏蔽位；此处预留对外回调扩展位。
        pageView.onTurnAnimEnd = { /* 状态已在 View 内部复位，壳侧无需额外动作 */ }
        // 宋体注入点：ensureSerifLoaded 已在宿主 onCreate 完成；View 与引擎测量共用同一字体，
        // 未注入内置子集时 InkFonts 回退系统 serif。
        pageView.typeface = InkFonts.viewTypeface
    }

    // ---------- 三路状态源接线（R5：读写均收敛到 ReadBook） ----------

    /**
     * 进章通道：委托 [ReadBook.openChapter] 打开指定章 / 位置；正文就绪由 [ReadBook] 回调
     * （`CallBack.upContent` / `pageChanged` / `contentLoadFinish`）回灌，宿主再调
     * [syncChapterFromReadBook] 同步壳视图。本方法不在壳内另存章标识 / 标题 / 正文镜像。
     *
     * @param index 章序号；@param durChapterPos 章内位置；@param success 加载完成回调。
     */
    fun openChapter(index: Int, durChapterPos: Int = 0, success: (() -> Unit)? = null) {
        ReadBook.openChapter(
            index = index,
            durChapterPos = durChapterPos,
            success = success,
        )
    }

    /**
     * 出页通道：取 [ReadBook] 当前页 [TextPage]，交 B4-07 文字面 `ContentTextView.setContent`
     * 上屏；章未加载 / 页序号越界时返回 null，壳侧空页兜底，不出空白态。本方法只做回源读取，
     * 不在控制器内另存第二份页文本。
     */
    override fun currentTextPage(): TextPage? =
        ReadBook.curTextChapter?.getPage(ReadBook.durPageIndex)

    /**
     * 文字面状态归类（B4-07）：书 / 章 / 页就绪度全部从 [ReadBook] 现取，交
     * [InkTextPageResolver] 归类为就绪态或四类空态之一；不存第二份页文本 / 进度镜像。
     * 页对象仍走 [currentTextPage] 出页缝，本方法只供 Compose 文字面判定空态文案。
     */
    override fun textPageState(): InkTextPageState {
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter
        val page = currentTextPage()
        return InkTextPageResolver.resolve(
            bookPresent = book != null,
            chapterPresent = chapter != null,
            pageCount = chapter?.pageSize ?: 0,
            currentIndex = ReadBook.durPageIndex,
            pageText = page?.text,
            layoutOk = chapter != null && chapter.hasBodyContent,
        )
    }

    /**
     * 状态回源：从 [ReadBook] 取当前书 / 章，锚定时空总线、清气泡热缓存后重排分页引擎·竖排模式。
     * 章标识 / 标题 / 正文 / 进度全部现取现用，不落本类字段；重复调用幂等。
     */
    fun syncChapterFromReadBook() {
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter

        // 引擎页序回选页：同章已消费过存档则不再回读；章号不符 / 坏串由 Store 回落 null。
        engineResumeMark = if (ReadBook.durChapterIndex == engineResumeConsumedChapter) {
            null
        } else {
            runCatching {
                EnginePageIndexStore.load(book?.bookUrl.orEmpty(), ReadBook.durChapterIndex)
            }.getOrNull()
        }

        runCatching {
            ContextAnchor.setChapter(book?.bookUrl, chapter?.verticalTitle())
            ContextAnchor.chapterId = chapter?.chapter?.url.orEmpty()
            // 已有强锚定（用户点年号确认）不覆盖；无锚点时按本章线索猜候选年代区间。
            if (!ContextAnchor.hasAnchor()) {
                val clue = buildString {
                    append(chapter?.verticalTitle().orEmpty())
                    if (isNotEmpty()) append('\n')
                    append(chapter?.verticalBodyText().orEmpty().take(CHAPTER_CLUE_CHARS))
                }
                ContextAnchor.guessFromText(clue)
            }
        }

        runCatching { BubbleResolver.clearCache() }
        bubbleCache.clear()
        bubbleContent = null
        engine?.invalidateCache()
        layoutIfNeeded(pageView.width, pageView.height)
        // 页表可能尚未流式就绪：先试一次，落空留待 refreshProgress 逐页完成回调再落。
        resolveEngineResumeMark()
        // 本批：回灌高亮笔记快照并重算页眉页脚四段。
        reloadHighlightNotes()
        publishChrome()
        // 章节内容就绪后触发一次被动出场扫描（Q-783）；正文尚未就绪时方法内部静默返回，等下次回源再触发。
        schedulePassiveAppearanceScan()
    }

    /**
     * 按引擎页序回选页（X43 接线一；X53 竖排同口径收口）：
     * - 竖排支线就绪：会话按存档页序号 / 字位区间直落支线页，命中后 [ReadBook.setPageIndex] 落章内位；
     * - 横排既有路径：优先匹配存档页序号，次选行序号区间重叠页；
     * 落空（无匹配页 / 页表未就绪）回落存档字符偏移 [EnginePageIndexStore.EnginePageMark.chapterPos]，不造假页序。
     */
    private fun resolveEngineResumeMark() {
        val mark = engineResumeMark ?: return

        // 竖排支线：存档页序 / 字位区间定位支线页；读不到回落字符偏移，与横排口径一致。
        branchSession?.let { session ->
            engineResumeMark = null
            engineResumeConsumedChapter = ReadBook.durChapterIndex
            val target = session.resumePageIndex(mark)
            if (target != null) {
                session.goTo(target)
                ReadBook.setPageIndex(target)
            } else {
                val chapterLength = (ReadBook.curTextChapter?.lastReadLength ?: 0).coerceAtLeast(0)
                ReadBook.durChapterPos = mark.chapterPos.coerceIn(0, chapterLength)
            }
            return
        }

        // 横排既有路径：章节页表匹配（页序 → 行区间重叠），口径不变。
        val chapter = ReadBook.curTextChapter ?: return
        val pages = chapter.pages
        if (pages.isEmpty()) return
        engineResumeMark = null
        engineResumeConsumedChapter = ReadBook.durChapterIndex
        val target = pages.firstOrNull { mark.enginePageIndex >= 0 && it.enginePageIndex == mark.enginePageIndex }
            ?: pages.firstOrNull { page ->
                page.engineFirstSlot >= 0 && mark.firstSlot >= 0 &&
                    page.engineFirstSlot <= mark.lastSlot && mark.firstSlot <= page.engineLastSlot
            }
        if (target != null) {
            val pageIndex = pages.indexOf(target)
            ReadBook.setPageIndex(pageIndex)
        } else {
            val chapterLength = chapter.lastReadLength.coerceAtLeast(0)
            ReadBook.durChapterPos = mark.chapterPos.coerceIn(0, chapterLength)
        }
    }

    /** 版面尺寸确定 / 变化后重排；空尺寸兜底直接返回，不崩。正文从 [ReadBook] 当前章现取。 */
    internal fun layoutIfNeeded(widthPx: Int, heightPx: Int) {
        if (widthPx <= 0 || heightPx <= 0) return
        val styleKey = currentStyleKey()
        if (engine != null && styleKey != engineStyleKey) {
            // 行距 / 标题间距 / 序号间距 / 拆题任一变化：旧引擎的度量与字位快照整体废弃，
            // 不能在旧引擎上直接重排——否则会沿用旧 pitch 的缓存，出现“拖滑杆正文不动”。
            engine?.invalidateCache()
            engine = null
        }
        val e = engine ?: VerticalLayoutEngineFactory
            .create(
                viewWidthPx = widthPx,
                viewHeightPx = heightPx,
                typeface = InkFonts.viewTypeface,
                bodyLineMul = VerticalPxResolver.bodyLineMul(ReadBookConfig.lineSpacingExtra),
                titleLineMul = VerticalPxResolver.titleLineMul(ReadBookConfig.titleLineSpacingExtra),
                titleNumberGapPx = ReadBookConfig.titleNumberSpacing.toFloat().dpToPx(),
                splitTitle = ReadBookConfig.splitChapterTitle,
            )
            .also {
                engine = it
                engineStyleKey = styleKey
            }
        val chapter = ReadBook.curTextChapter
        val body = chapter?.verticalBodyText().orEmpty()
        val title = chapter?.verticalTitle()
        // §3.2 章节氛围主题随章节标题解析；无主题数据时氛围层静默空转。
        pageView.bindChapter(title)
        val page = renderBranchPage(e, body, title, widthPx, heightPx)
        publishPage(page)
    }

    /**
     * 竖排支线分派（X6 接线；X16 补全多页序列 / 字位命中 / 字号回注）。
     *
     * - 开关关闭：走既有渲染路径，行为与接线前 0 变化；清旧回退提示与支线会话。
     * - 开关打开：交旁路件 [VerticalRenderBranch] 走 core 引擎竖排取向分支；版面计划全部页
     *   适配成支线页序列进 [VerticalBranchSession] 上屏；掉线 / 校验不过 / 适配异常则回退
     *   既有路径并把可读提示写进 [verticalFallbackHint]（文案沿用既有回退文案）。
     * 本方法不抛异常：任一路径异常都由 runCatching 兜住，空页交既有空态兜底。
     */
    private fun renderBranchPage(
        engine: VerticalLayoutEngine,
        body: String,
        title: String?,
        widthPx: Int,
        heightPx: Int,
    ): VerticalPage? {
        if (!ReadBookConfig.verticalEnabled) {
            branchSession = null
            verticalFallbackHint = null
            return runCatching { engine.layout(body, widthPx, heightPx, title) }.getOrNull()
        }

        val bodySizePx = resolveBodySizePx()
        return when (
            val outcome = VerticalRenderBranch.composeVertical(
                body = body,
                widthPx = widthPx,
                heightPx = heightPx,
                fontSizePx = bodySizePx,
                chapterIndex = ReadBook.durChapterIndex,
            )
        ) {
            is VerticalRenderBranch.Outcome.Ready -> {
                val session = runCatching {
                    VerticalBranchSession.create(
                        plan = outcome.plan,
                        body = body,
                        fontSizePx = bodySizePx,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        title = title,
                        previous = branchSession,
                    )
                }.getOrNull()
                if (session == null) {
                    // 适配层异常 / 空页序列：回退既有引擎路径，提示沿用既有回退文案。
                    branchSession = null
                    verticalFallbackHint = VerticalRenderBranch.HINT_FALLBACK
                    runCatching { engine.layout(body, widthPx, heightPx, title) }.getOrNull()
                } else {
                    branchSession = session
                    verticalFallbackHint = null
                    session.current
                }
            }

            is VerticalRenderBranch.Outcome.Unavailable -> {
                branchSession = null
                verticalFallbackHint = outcome.hint
                runCatching { engine.layout(body, widthPx, heightPx, title) }.getOrNull()
            }
        }
    }

    /**
     * 正文竖排字号 px（X16 回注）：取阅读配置自定义字号 [ReadBookConfig.textSize]（sp），
     * 换算口径与既有工厂 [VerticalLayoutEngineFactory] 一致（sp × 字号缩放）；配置 ≤ 0 兜底 1sp。
     */
    private fun resolveBodySizePx(): Float {
        val metrics = Resources.getSystem().displayMetrics
        val bodySp = ReadBookConfig.textSize.coerceAtLeast(1).toFloat()
        return VerticalPxResolver.resolve(
            bodySp = bodySp,
            density = metrics.density,
            fontScale = metrics.scaledDensity,
        ).bodySizePx
    }

    /**
     * 样式配置指纹：参与竖排度量的四项配置 + chrome 快照全部影响画面布局的字段，任一变化
     * 即视为不同样式，旧引擎度量与字位快照整体废弃重建。
     *
     * 纳入的 chrome 快照字段（[ChromeConfigSnapshot]，与 H12 快照逐字段同口径）：六槽类型
     * 编号 / 六槽自定义模板 / 槽位字号 / 文字色 / 分隔线色 / 页眉页脚模式 / 条带八边距 /
     * 正文四边距 / 上下联动开关 / 两条分隔线开关 / 状态栏可见性。任一面板控件回写配置后，
     * 指纹与旧 `engineStyleKey` 不一致即走引擎重建路径，不再出现「面板能点但画面不重排」。
     * 字号 / 字体仍走既有字号路径与引擎重建口径，不收编进本指纹。
     */
    private fun currentStyleKey(): Long {
        val chrome = ChromeConfigSnapshot.read()
        return listOf(
            ReadBookConfig.lineSpacingExtra,
            ReadBookConfig.titleLineSpacingExtra,
            ReadBookConfig.titleNumberSpacing,
            ReadBookConfig.splitChapterTitle,
            chrome.headerLeftType,
            chrome.headerMiddleType,
            chrome.headerRightType,
            chrome.footerLeftType,
            chrome.footerMiddleType,
            chrome.footerRightType,
            chrome.headerLeftTemplate,
            chrome.headerMiddleTemplate,
            chrome.headerRightTemplate,
            chrome.footerLeftTemplate,
            chrome.footerMiddleTemplate,
            chrome.footerRightTemplate,
            chrome.textSize,
            chrome.textColor,
            chrome.dividerColor,
            chrome.headerMode,
            chrome.footerMode,
            chrome.headerPaddingLeft,
            chrome.headerPaddingTop,
            chrome.headerPaddingRight,
            chrome.headerPaddingBottom,
            chrome.footerPaddingLeft,
            chrome.footerPaddingTop,
            chrome.footerPaddingRight,
            chrome.footerPaddingBottom,
            chrome.bodyPaddingTop,
            chrome.bodyPaddingBottom,
            chrome.bodyPaddingLeft,
            chrome.bodyPaddingRight,
            chrome.topBottomLinked,
            chrome.showHeaderLine,
            chrome.showFooterLine,
            chrome.statusBarVisible,
        ).hashCode().toLong()
    }

    private fun publishPage(page: VerticalPage?) {
        pageView.render(page)
        progress = page?.progress ?: readBookProgress()
    }

    /** 进度由 ReadBook 当前章 / 页派生：无章归零，单页归一，多页按页序号夹取 0f..1f。 */
    private fun readBookProgress(): Float {
        val chapter = ReadBook.curTextChapter ?: return 0f
        val size = chapter.pageSize
        if (size <= 1) return if (chapter.pages.isEmpty()) 0f else 1f
        return (ReadBook.durPageIndex.toFloat() / (size - 1)).coerceIn(0f, 1f)
    }

    /**
     * 单页排版完成后的轻量回源：只重算派生进度，不重排引擎、不清气泡缓存。
     * 对照旧壳 `ReadView.onLayoutPageCompleted` 的 `upProgressThrottle`——排版逐页回调
     * 频率高，走全量 [syncChapterFromReadBook] 会把竖排引擎按页重排一遍，属二阶性能回退。
     */
    fun refreshProgress() {
        // 逐页排版完成回调：首回源时页表可能未齐，这里补一次引擎页序回选页。
        resolveEngineResumeMark()
        progress = readBookProgress()
        publishChrome()
    }

    // ── 页眉页脚 / 页码进度（H01 / H02 / H03 / H05） ──────────────────────

    /** 页眉标签字号 px 基线（与 overlay 12.sp 对位；sp↔px 密度换算留壳层后续批次）。 */
    private val chromeFontSizePx: Int get() = 12

    /**
     * 从 ReadBook 回源派生页眉页脚四段快照；同步喂 header / footer 桥，窄槽取舍与截断位
     * 交 core Host。章 / 页未就绪时四段落空态（空串），不出占位符。
     */
    fun publishChrome() {
        val book = ReadBook.book
        val chapter = ReadBook.curTextChapter
        val totalPages = chapter?.pageSize ?: 0
        val current0 = ReadBook.durPageIndex
        val page1 = InkPageProgressCore.pageNumber1(current0, totalPages)
        val percent = InkPageProgressCore.percent(current0, totalPages)
        val charSizes = chapter?.pages?.map { it.charSize }.orEmpty()
        val remainChars = InkPageProgressCore.remainingChars(charSizes, current0)
        val remainMin = InkPageProgressCore.remainMinutes(remainChars)

        chromeSegments = InkChromeCore.assemble(
            bookName = book?.name,
            chapterName = chapter?.title,
            currentPage1 = page1,
            totalPages = totalPages,
            percent = percent,
            remainMinutes = remainMin,
        )

        headerBridge.assemble(
            bookName = chromeSegments.bookName,
            chapterName = chromeSegments.chapterName,
            chapterIndex0 = ReadBook.durChapterIndex,
            screenWidthPx = pageView.width.coerceAtLeast(1),
            fontSizePx = chromeFontSizePx,
        )
        footerBridge.assemble(
            currentPage = page1,
            totalPages = totalPages,
            chapterProgressFloat = percent / 100f,
            remainMinutes = remainMin,
            screenWidthPx = pageView.width.coerceAtLeast(1),
            fontSizePx = chromeFontSizePx,
        )
    }

    // ── 全书搜索（S02） ────────────────────────────────────────────────────

    /** 面板请求发起全书检索；空白查询不落待发词，避免拉空检索页。 */
    fun requestBookSearch(query: String) {
        pendingBookSearchQuery = query.trim().ifEmpty { null }
    }

    /** 检索页关闭 / 回传后清待发词。 */
    fun clearPendingBookSearchQuery() {
        pendingBookSearchQuery = null
    }

    /** 外部检索 Activity 回传命中清单；空清单回落空态，查询词保留回填输入框。 */
    fun applyBookSearchResults(query: String, hits: List<BookSearchHit>) {
        bookSearchState = InkBookSearchCore.applyHits(query, hits)
    }

    /**
     * 命中条目跳转：先回源 ReadBook 打开对应章；章内页 / 字位定位依赖外部结果带回的
     * `ContentSearchAnchor`（见阻塞清单2 S02 残余缺口），本批只闭环到章级跳转。
     */
    fun jumpToHit(hit: BookSearchHit) {
        openChapter(hit.chapterIndex)
    }

    // ── 高亮 / 笔记（N01 / N03 / N04） ─────────────────────────────────────

    /** 从 ReadBook.highlights 回灌壳层列表快照；实体 → 快照映射在本件收口。 */
    fun reloadHighlightNotes() {
        val rows = ReadBook.highlights.map { it.toNoteEntry() }
        highlightNoteState.replace(rows)
    }

    /** 批注回写：按时间戳找回实体，写 note 后交 ReadBook.updateHighlight 落库。 */
    fun saveHighlightNote(time: Long, note: String) {
        val target = ReadBook.highlights.firstOrNull { it.time == time } ?: return
        target.note = InkHighlightNoteCore.normalizeNote(note)
        ReadBook.updateHighlight(target)
        highlightNoteState.applyNote(time, target.note)
    }

    /** 删除高亮：交 ReadBook.removeHighlight 落库，壳层列表同步剔除。 */
    fun deleteHighlightNote(entry: HighlightNoteEntry) {
        val target = ReadBook.highlights.firstOrNull { it.time == entry.time } ?: return
        ReadBook.removeHighlight(target)
        highlightNoteState.delete(entry.time)
    }

    /**
     * 新建高亮草稿入口：选区通道（N05）未上线前，以当前页快照 provisional 装填；
     * 区间 / 摘录合法性裁决在 [InkHighlightNoteCore]，落库交 [commitHighlightDraft]。
     */
    fun createHighlightDraftFromPage(note: String): HighlightDraft? {
        val book = ReadBook.book ?: return null
        val chapter = ReadBook.curTextChapter ?: return null
        val page = chapter.getPage(ReadBook.durPageIndex) ?: return null
        val draft = HighlightDraft(
            chapterIndex = ReadBook.durChapterIndex,
            chapterPos = page.chapterPosition,
            chapterPosEnd = page.chapterPosition + page.charSize,
            chapterName = chapter.title.orEmpty(),
            bookText = InkHighlightNoteCore.excerpt(page.text),
            note = InkHighlightNoteCore.normalizeNote(note),
        )
        if (!InkHighlightNoteCore.canSave(draft)) return null
        return draft
    }

    /** 草稿落库：装配既有 [BookHighlight] 实体交 ReadBook.addHighlight；不新建表。 */
    fun commitHighlightDraft(draft: HighlightDraft) {
        val book = ReadBook.book ?: return
        val chapter = ReadBook.curTextChapter ?: return
        val highlight = BookHighlight(
            bookUrl = book.bookUrl,
            chapterUrl = chapter.chapter.url,
            bookName = book.name,
            bookAuthor = book.author,
            chapterIndex = draft.chapterIndex,
            chapterPos = draft.chapterPos,
            chapterPosEnd = draft.chapterPosEnd,
            chapterName = draft.chapterName,
            bookText = draft.bookText,
            note = draft.note,
        )
        // 高亮档位由面板 [highlightMenu] 选定；样式 JSON 经实体 applyStyle 归一落库，不新建表。
        highlight.applyStyle(highlightMenu.style)
        ReadBook.addHighlight(highlight)
        reloadHighlightNotes()
    }

    // ── 选词词典（D02） ────────────────────────────────────────────────────

    /**
     * 取词入词典入口：归一化裁决通过后挂到 [pendingDictWord]，Activity 据此弹外部
     * `DictDialog`；落选（空白 / 纯标点）清空待查词，不弹空词典。
     */
    fun requestDictLookup(raw: String?) {
        pendingDictWord = InkDictLookupCore.normalize(raw)
    }

    /** Activity 弹完词典后清待查词。 */
    fun clearPendingDictWord() {
        pendingDictWord = null
    }

    // ── D20 阅读设置簇入口 ──────────────────────────────────────────────────

    /**
     * 翻转古今排版模式：交 [modeState] 落偏好，目录形态随预设方向同步；返回翻转后预设。
     * 横排分页委托 / 引擎切换由宿主引擎通道承接（委托可用性闸见阻塞清单），本方法不换引擎。
     */
    fun toggleMode(): ReaderPreset {
        val preset = modeState.toggle()
        tocState.syncOrientation(
            if (preset.isHorizontal) ReaderScript.ModernHorizontal else ReaderScript.ClassicalVertical,
        )
        return preset
    }

    /**
     * 翻转竖排支线开关（X6 接线）：真值回写阅读配置 [ReadBookConfig.verticalEnabled]，
     * 清旧回退提示后按新闸口重排当前页。目录 / 分享卡方向仍归既有 [modeState] 通道，本方法不动。
     */
    fun toggleVertical() {
        ReadBookConfig.verticalEnabled = !ReadBookConfig.verticalEnabled
        verticalFallbackHint = null
        layoutIfNeeded(pageView.width, pageView.height)
    }

    /**
     * 翻转卷轴模式（§3.4，可选支线）：进卷轴按当前章字数估算列数上报内核匣位；退出复位回落
     * 既有竖排。返回翻转后是否卷轴。
     */
    fun toggleScrollMode(): Boolean {
        val chapter = ReadBook.curTextChapter
        val chars = (chapter?.verticalBodyText().orEmpty().length +
            (chapter?.verticalTitle()?.length ?: 0)).coerceAtLeast(1)
        return scrollSession.toggle(chars)
    }

    // ── 卷轴模式出缝（ReaderShellHost 实现侧）：文本 / 字号均回源 ReadBook，不另存镜像 ──

    override fun chapterBodyText(): String =
        ReadBook.curTextChapter?.verticalBodyText().orEmpty()

    override fun chapterTitle(): String? = ReadBook.curTextChapter?.verticalTitle()

    override fun currentBodySizePx(): Float = resolveBodySizePx()

    /** 目录章节行回灌：宿主从 BookChapterDao 读取后折成原始行灌入，状态层映射目录条目。 */
    fun setTocChapters(rows: List<D20TocPanelModel.RawChapter>) {
        tocState.replaceChapters(D20TocPanelModel.build(rows))
    }

    /** 选中段喂入书摘入口；选区通道（N05）接通后由宿主回灌选中文段与章节标题。 */
    fun applySelection(text: String, chapterTitle: String) {
        shareEntry.select(text, chapterTitle)
    }

    /** 分享入参快照喂入预览状态机；无选中段（null）时状态机保持关闭，不产空卡。 */
    fun openSharePreview(params: ShareCardParams?) {
        sharePreview.open(params)
    }

    /** 关闭分享预览：清入参快照与导出回执，回到关闭态。 */
    fun dismissSharePreview() {
        sharePreview.dismiss()
    }

    /**
     * 卡片导出回执回灌：既有导出函数返回可访问 Uri 串时调本方法；空白 / null 按失败落
     * FAILED。位图截图通道接通后由宿主回调，本方法只转发状态迁移，不持句柄。
     */
    fun notifyShareExportResult(uri: String?) {
        sharePreview.onExportResult(uri)
    }

    /** 计时前台恢复；Activity onStart 挂接。 */
    fun readerResume() = timer.start()

    /** 计时暂停入账；Activity onStop 挂接。 */
    fun readerPause() = timer.pause()

    // ── 脚注 / 正文链接（D03b） ────────────────────────────────────────────

    /** 回灌章节脚注登记表；锚点抽取依赖引擎排版层，当前入口由宿主快照装填。 */
    fun registerFootnotes(entries: List<FootnoteEntry>) {
        footnoteState.replace(entries)
    }

    /** 打开脚注面板；id 不存在回落隐藏。 */
    fun openFootnote(id: String) {
        footnoteState.open(id)
    }

    /** 关闭脚注面板。 */
    fun closeFootnote() {
        footnoteState.close()
    }

    // ---------- ReaderShellHost ----------

    override fun probeChar(x: Float, y: Float): CharHit? {
        // 支线开启：命中与气泡锚点矩形全部来自支线页真实列几何，不查旧引擎字位表。
        branchSession?.let { session ->
            val hit = runCatching { session.hitTest(x, y) }.getOrNull() ?: return null
            return CharHit(anchor = hit.anchor, engineHit = hit.hit)
        }
        val e = engine ?: return null
        val hit = runCatching { e.hitTest(x, y) }.getOrNull() ?: return null
        // 引擎命中只给流内偏移；气泡锚点矩形从当前页字位表按偏移找回。
        val cell = e.currentPage?.columns
            ?.flatMap { it.cells }
            ?.firstOrNull { it.offset == hit.offset }
            ?: return null
        val rect = Rect(
            left = cell.x,
            top = cell.y,
            right = cell.x + cell.width,
            bottom = cell.y + cell.height,
        )
        return CharHit(anchor = rect, engineHit = hit)
    }

    override fun turnPage(direction: EdgeDirection) {
        val e = engine ?: return
        if (pageView.isTurnAnimating()) return
        // 掀角动画自右下掀起；动画期间由 isPageAnimating 屏蔽新的翻页与气泡。
        pageView.startPageTurn(direction)

        // 支线页序：章内翻页先走支线自有序列（不借 ReadBook 旧分页）；到支线首 / 末页边界再续接翻章通道。
        branchSession?.let { session ->
            val advanced = runCatching { session.advance(direction) }.getOrNull()
            if (advanced != null) {
                publishPage(advanced)
                SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_PAGE_TURN)
                bubbleContent = null
                pageTick++
                return
            }
            // 已到支线边界：按方向续接既有翻章通道（支线覆盖全章，边界即章边界）。
            when (direction) {
                EdgeDirection.Next -> ReadBook.moveToNextChapter(upContent = true)
                EdgeDirection.Prev -> ReadBook.moveToPrevChapter(upContent = true, toLast = false)
            }
            SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_PAGE_TURN)
            bubbleContent = null
            pageTick++
            syncChapterFromReadBook()
            return
        }

        // 既有通道：支线关闭 / 掉线回退后的横排路径，口径与接线前一致。
        // 页内翻页先走 ReadBook 页通道；章边界页通道落空后续接翻章通道。翻页状态真值在 ReadBook。
        when (direction) {
            EdgeDirection.Next -> {
                ReadBook.moveToNextPage() || ReadBook.moveToNextChapter(upContent = true)
            }
            EdgeDirection.Prev -> {
                ReadBook.moveToPrevPage() || ReadBook.moveToPrevChapter(upContent = true, toLast = false)
            }
        }
        SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_PAGE_TURN)
        bubbleContent = null
        pageTick++
        // ReadBook 回调已回灌状态；本地再按 ReadBook 现状幂等同步一次 interim 视图。
        syncChapterFromReadBook()
    }

    override fun onCenterTap(x: Float, y: Float, hit: CharHit?) {
        // 中间区单击：点中字出气泡，点空白关气泡。
        if (hit != null) requestBubble(hit) else dismissBubble()
    }

    override fun onCenterLongPress(x: Float, y: Float, hit: CharHit?) {
        // 契约：短按出气泡、长按不出；文字选择通道后续接入，此处不抢手势、不出气泡。
    }

    override fun requestBubble(hit: CharHit) {
        // 点字墨爆与音效属即时 UI 反馈，留在主线程立即触发，不等后台解析，避免点按手感滞后。
        val anchor = hit.anchor
        pageView.burstAt((anchor.left + anchor.right) / 2f, (anchor.top + anchor.bottom) / 2f)
        SfxPlaybackEntry.trigger(SfxAssetKeys.SFX_BUBBLE_INK)

        val chapterUrl = ReadBook.curTextChapter?.chapter?.url.orEmpty()
        val branchPageIndex = branchSession?.current?.pageIndex ?: engine?.currentPage?.pageIndex ?: 0
        val cacheKey = "$chapterUrl:$branchPageIndex:${hit.paragraphText}:${hit.pos}"
        val cached = bubbleCache[cacheKey]
        if (cached != null) {
            // 热缓存命中：与旧口径一致，主线程同步回填，不进后台协程。
            bubbleContent = cached
            registerAppearance(cached, hit)
            return
        }

        // 冷路径：解析链多槽遍历 + 索引查表是 CPU 密集活，挪到 Default 调度；
        // 先取消在途旧任务并递增代际号，旧协程回填前校验代际，防止并发乱序把旧气泡盖到新选中。
        bubbleJob?.cancel()
        val seq = ++bubbleSeq
        bubbleJob = bubbleScope.launch {
            val content = withContext(Dispatchers.Default) {
                // 解析链内部已按槽位兜底；此处只兜调度层异常，取消异常不吞（随协程取消上抛）。
                runCatchingCancellable {
                    BubbleResolver.resolve(hit.paragraphText, hit.pos, ContextAnchor)
                }.getOrNull()
            }
            // 回到主线程回填：代际不符说明已有更新的点按 / 切换，本结果作废，不回填、不登记出场。
            if (seq != bubbleSeq) return@launch
            if (content != null) bubbleCache[cacheKey] = content
            bubbleContent = content
            content?.let { registerAppearance(it, hit) }
        }
    }

    /**
     * 人物气泡命中 → 登记一条整本出场记录（Q-763）。
     * 书 / 章上下文取自状态源 [ReadBook]；personId 以冻结动作 [Action.OpenPerson] 携带的主键为准，
     * 为空说明档案未命中，按兜底边界跳过，不凭姓名猜身份造主键。
     */
    private fun registerAppearance(content: BubbleContent, hit: CharHit) {
        if (content.kind != BubbleKind.PERSON) return
        val openPerson = content.actions.firstOrNull { it is Action.OpenPerson } as? Action.OpenPerson
            ?: return
        val personId = openPerson.personId?.takeIf { it.isNotBlank() } ?: return
        val book = ReadBook.book ?: return
        val chapter = ReadBook.curTextChapter
        val line = hit.paragraphText
            .replace(Regex("\\s+"), " ")
            .trim()
            .let {
                if (it.length > APPEARANCE_LINE_MAX) it.take(APPEARANCE_LINE_MAX - 1) + "…" else it
            }
        AppearanceStore.record(
            personId = personId,
            bookId = book.bookUrl,
            chapterId = chapter?.chapter?.url.orEmpty(),
            order = ReadBook.durChapterIndex,
            chapterTitle = chapter?.title.orEmpty(),
            line = line,
        )
    }

    /**
     * 被动出场扫描触发（Q-783）：章节正文就绪后，后台协程遍历档案已知人名 / 别名做字面量命中登记。
     *
     * 口径与点字路径一致：bookId 取 [ReadBook.book].bookUrl，chapterId 取当前章 url，
     * order 取 [ReadBook.durChapterIndex]，标题取当前章 title；写入入口同为 [AppearanceStore.record]。
     * 同一章重复回源（翻页 / 进度刷新回调）由 [lastScannedChapterId] 拦重扫；切章先 cancel 旧任务再启新任务。
     */
    private fun schedulePassiveAppearanceScan() {
        val book = ReadBook.book ?: return
        val chapter = ReadBook.curTextChapter ?: return
        val chapterId = chapter.chapter?.url.orEmpty()
        // 章标识为空 / 本章已扫过：静默返回，不重复登记；写层同书同章覆盖另有兜底。
        if (chapterId.isEmpty() || chapterId == lastScannedChapterId) return
        val body = chapter.verticalBodyText()
        // 正文尚未就绪（空串）不记扫描标记：等 contentLoadFinish 再次回源时重新触发，避免空章被永久跳过。
        if (body.isBlank()) return

        appearanceScanJob?.cancel()
        lastScannedChapterId = chapterId
        val bookId = book.bookUrl
        val order = ReadBook.durChapterIndex
        val chapterTitle = chapter.title.orEmpty()
        // 按段落分块传入扫描器；块间取消检查在扫描器内完成，单章扫描不阻塞翻页主线程。
        val paragraphs = body.split('\n')
        appearanceScanJob = scanScope.launch(Dispatchers.Default) {
            runCatching {
                PassiveAppearanceScanner.scan(
                    bookId = bookId,
                    chapterId = chapterId,
                    order = order,
                    chapterTitle = chapterTitle,
                    paragraphs = paragraphs,
                )
            }
        }
    }

    override fun dismissBubble() {
        bubbleContent = null
    }

    override fun isTextSelected(): Boolean = false

    override fun isPageAnimating(): Boolean = pageView.isTurnAnimating()

    // ---------- 返回统一出口（硬件键 / 手势返回 / Activity 分发器共用，禁止另写一套） ----------

    /**
     * 返回裁决单一事实源（见 [ReaderShellHost.handleBack] 与 [InkBackResult] 层级说明）。
     *
     * 边界兜底：引擎未排版 / 章节加载中 / 书未打开时 [bubbleContent] 必为 null，
     * 本方法不触碰引擎与正文，直接落到朗读 / 偏好 / 退出分支，不出空白态、不崩。
     */
    override fun handleBack(): InkBackResult {
        // 一级：bubbleContent 非空（气泡在场）→ dismissBubble() 关气泡，页内消化。
        // 对照旧壳 ReadBookActivity.kt:670-674 「弹层可见先关弹层」层级；点字详情半屏 /
        // 内容编辑面板两处 Dialog 覆盖层由各自 Compose BackHandler 在组合层先行拦截，
        // 运行时到不了本分支；Dialog 关闭后气泡仍在时，再按本层关气泡。
        if (bubbleContent != null) {
            dismissBubble()
            return InkBackResult.BubbleDismissed
        }
        // 二级：BaseReadAloudService.isPlay() 为真（朗读播放中）→ onReadAloudToggle 暂停朗读。
        // 对照旧壳 ReadBookActivity.kt:680-684 朗读暂停分支；暂停后的提示 toast 由宿主 Activity 收口。
        if (BaseReadAloudService.isPlay()) {
            onReadAloudToggle?.invoke()
            return InkBackResult.ReadAloudPaused
        }
        // 三级：disableReturnKey 偏好为真 → 消费返回、不退出。
        // 对照旧壳 ReadBookActivity.kt:689-691 禁用返回键分支；旧分支附带的
        // 「!menuLayoutIsVisible（菜单不可见）」条件在新壳无动作菜单对应物，不移植。
        if (prefsContext.getPrefBoolean(PREF_DISABLE_RETURN_KEY)) {
            return InkBackResult.ReturnKeyLocked
        }
        // 四级：无可消化覆盖层 → 交 Activity finish() 回书架。对照旧壳 ReadBookActivity.kt:692 兜底 finish()。
        return InkBackResult.ExitToShelf
    }

    // ---------- 候选切换 / 进度跳转 ----------

    /**
     * 候选循环切换：按候选裸查询词走整词解析链重查，回填新气泡内容；
     * 查不到时保留当前气泡，不掉成空气泡。
     *
     * 候选带 [BubbleCandidate.personId] 时，重查后把 [Action.OpenPerson] 动作锚定到所选
     * 档案主键，避免同名回查落到默认项；主键为空仍退回按名检索口径，不补身份、不编主键。
     */
    fun switchCandidate(candidate: BubbleCandidate) {
        val token = candidate.query.trim()
        if (token.isEmpty()) return
        // 候选切换同样走后台解析；旧在途任务取消，代际号防乱序回填覆盖当前气泡。
        bubbleJob?.cancel()
        val seq = ++bubbleSeq
        bubbleJob = bubbleScope.launch {
            val content = withContext(Dispatchers.Default) {
                runCatchingCancellable {
                    BubbleResolver.queryToken(token, ContextAnchor)
                }.getOrNull()
            } ?: return@launch
            // 代际不符：已有更新的点按 / 切换，保留当前气泡，不被旧候选结果覆盖。
            if (seq != bubbleSeq) return@launch
            val anchored = candidate.personId?.takeIf { it.isNotBlank() }?.let { pid ->
                content.copy(
                    actions = content.actions.map { action ->
                        if (action is Action.OpenPerson) action.copy(personId = pid) else action
                    },
                )
            } ?: content
            bubbleContent = anchored
        }
    }

    /**
     * 底栏进度跳转：按 0f..1f 比例收敛到当前章最近一页。支线开启时落点支线自有页序列，
     * 不写 ReadBook 旧页序号；支线关闭时页码经 [ReadBook.setPageIndex] 写回状态源，
     * 越界由 ReadBook / 章节夹取兜底。章边界之外的整章跳转归目录 / 翻章通道。
     */
    fun seekTo(fraction: Float) {
        // 支线开启：进度按支线自有页序列落点，不写 ReadBook 旧页序号。
        branchSession?.let { session ->
            val count = session.pageCount.coerceAtLeast(1)
            val pageIndex = (fraction.coerceIn(0f, 1f) * (count - 1))
                .roundToInt()
                .coerceIn(0, count - 1)
            session.goTo(pageIndex)?.let { publishPage(it) }
            bubbleContent = null
            pageTick++
            return
        }
        val chapter = ReadBook.curTextChapter ?: return
        val count = chapter.pageSize.coerceAtLeast(1)
        val pageIndex = (fraction.coerceIn(0f, 1f) * (count - 1))
            .roundToInt()
            .coerceIn(0, count - 1)
        ReadBook.setPageIndex(pageIndex)
        bubbleContent = null
        pageTick++
        syncChapterFromReadBook()
    }

    // ---------- 外部翻页通道：硬件键 / 媒体键（交接清单 #11 遗留） ----------

    /** 是否可上翻：支线会话首页为 false；否则归既有引擎裁决。引擎未排版时不可翻，交空页兜底。 */
    fun canPrev(): Boolean = branchSession?.canPrev ?: (engine?.canPrev == true)

    /** 是否可下翻：支线会话末页为 false；否则归既有引擎裁决。引擎未排版时不可翻，交空页兜底。 */
    fun canNext(): Boolean = branchSession?.canNext ?: (engine?.canNext == true)

    /**
     * 硬件键翻页通道（宿主 Activity.onKeyDown 接入）。
     *
     * 键码 → 命令的解析规则在纯 JVM [InkPageKeys]；门禁裁决在 [PageTurnGate]，
     * 与边缘点按翻页共用同一 [turnPage] 通道，动画屏蔽 / 边界夹取口径一致。
     *
     * @return true = 按键已被阅读页消费；false = 交系统默认处理。
     */
    fun handleHardwareKey(keyCode: Int, repeatCount: Int): Boolean {
        val command = InkPageKeys.resolveHardwareKey(keyCode, repeatCount, pageKeyConfig())
            ?: return false
        return dispatchCommand(command)
    }

    /**
     * 媒体键翻页通道（宿主 Activity 内 MEDIA_BUTTON 广播接收器接入）。
     * @return true = 媒体键已被阅读页消费。
     */
    fun handleMediaKey(keyCode: Int): Boolean {
        val command = InkPageKeys.resolveMediaKey(keyCode) ?: return false
        return dispatchCommand(command)
    }

    /** 命令分发：翻页先过门禁，朗读切换交宿主回调；命令已识别即视为消费。 */
    private fun dispatchCommand(command: PageCommand): Boolean = when (command) {
        is PageCommand.Turn -> {
            val gate = PageTurnGate(
                animating = pageView.isTurnAnimating(),
                canPrev = canPrev(),
                canNext = canNext(),
            )
            if (gate.evaluate(command.direction).allowed) {
                turnPage(command.direction)
            }
            true
        }

        PageCommand.ToggleReadAloud -> {
            onReadAloudToggle?.invoke()
            true
        }
    }

    /** 从 AppConfig / 朗读服务状态拼装按键解析配置；自定义键码从偏好读取，非法值忽略。 */
    private fun pageKeyConfig(): PageKeyConfig = PageKeyConfig(
        volumeKeyEnabled = AppConfig.volumeKeyPage,
        volumeKeyPageOnPlay = AppConfig.volumeKeyPageOnPlay,
        readAloudPlaying = BaseReadAloudService.isPlay(),
        keyPageOnLongPress = AppConfig.keyPageOnLongPress,
        prevCustomKeys = customKeyCodes(PreferKey.prevKeys),
        nextCustomKeys = customKeyCodes(PreferKey.nextKeys),
    )

    private fun customKeyCodes(prefKey: String): Set<Int> =
        prefsContext.getPrefString(prefKey)
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.toSet()
            .orEmpty()

    /**
     * 宿主销毁 / 摘挂接缝：清两级缓存与引擎排版缓存、复位气泡态，断开 View 监听闭包，
     * 避免控制器闭包持有已销毁宿主。重复 attach 前由宿主调用；未调用时实例随宿主回收，
     * 本类不进任何全局单例。release 后若再 [syncChapterFromReadBook]，引擎与缓存按新会话重建。
     * ReadBook 全局单例的注册 / 反注册由宿主 Activity 生命周期管理，不在本摘挂范围内。
     */
    fun release() {
        // 摘挂被动扫描：先 cancel 在跑任务，再整体关扫描作用域，避免后台协程持有已销毁宿主继续写表。
        appearanceScanJob?.cancel()
        scanScope.cancel()
        // 摘挂气泡交互：在途解析任务取消并关闭气泡作用域，旧结果不回填已销毁页面。
        bubbleJob?.cancel()
        bubbleScope.cancel()
        bubbleCache.clear()
        bubbleContent = null
        onReadAloudToggle = null
        engine?.invalidateCache()
        engine = null
        engineStyleKey = null
        branchSession = null
        pageView.onSizeChanged = null
        pageView.onTurnAnimEnd = null
    }

    /** 实体 → 壳层快照映射；摘录截断口径在 [InkHighlightNoteCore]。 */
    private fun BookHighlight.toNoteEntry(): HighlightNoteEntry = HighlightNoteEntry(
        time = time,
        chapterIndex = chapterIndex,
        chapterName = chapterName,
        bookText = InkHighlightNoteCore.excerpt(bookText),
        note = note,
    )

    private companion object {
        /** 章切换时取正文前段多少字参与年代线索猜测。 */
        const val CHAPTER_CLUE_CHARS = 500

        /** 气泡解析结果缓存条数（够一章反复点按）。 */
        const val BUBBLE_CACHE_MAX = 32

        /** 出场记录段落摘要上限（对齐 PersonDirectory.trimLine 的 46 字口径）。 */
        const val APPEARANCE_LINE_MAX = 46

        /**
         * 「禁用返回键」偏好原始键名，与旧壳 pref_config_read.xml 及 ReadBookActivity:631
         * 保持同一键，不另造 AppConfig 字段（新壳设置页未接，键位口径先对齐旧壳）。
         */
        const val PREF_DISABLE_RETURN_KEY = "disableReturnKey"
    }
}

/** 宿主 Composable 侧取控制器：随 Composition 记住单例。 */
@Composable
fun rememberInkReadController(context: Context = LocalContext.current): InkReadController =
    remember { InkReadController(context) }
