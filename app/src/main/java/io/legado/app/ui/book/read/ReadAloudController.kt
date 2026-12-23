package io.legado.app.ui.book.read

import android.os.Bundle
import android.widget.FrameLayout
import androidx.lifecycle.lifecycleScope
import io.legado.app.audio.TtsSegment
import io.legado.app.constant.Status
import io.legado.app.constant.PreferKey
import io.legado.app.help.TTS
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.config.ReadAloudDialog
import io.legado.app.ui.book.read.page.entities.TextChapter
import io.legado.app.ui.book.read.tts.TtsReaderHost
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.throttle
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Dispatchers.Main
import kotlinx.coroutines.launch

/**
 * 朗读 / TTS 子系统控制器：朗读浮条装配、引擎桥绑定、句段高亮、进度跟随、回到朗读位置、
 * 朗读菜单与暂停续读收口在此。纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；
 * 宿主视图、排版引擎与段落模式态经 [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class ReadAloudController(private val activity: ReadBookActivity) {

    private var tts: TTS? = null

    /** 朗读浮条父容器；浮条本体由 ReadAloudControls 内部承载，宿主只提供挂靠父级。 */
    internal val aloudFloatBarHost: FrameLayout by lazy { FrameLayout(activity) }

    private val aloudControls by lazy {
        ReadAloudControls(aloudFloatBarHost) { activity.updateReadAloudFloatBar() }
    }

    /**
     * X80 朗读宿主：装配 X74 引擎桥 + 进度控制器，承载朗读面板覆盖层。
     * 生命周期随本页 onDestroy 收口（控制器解绑 + 引擎 shutdown）。
     */
    private val ttsReaderHost by lazy { TtsReaderHost(activity) }

    internal val ttsReaderHostAccessor get() = ttsReaderHost

    /** 已绑定朗读正文的章节实例；同实例（翻页）不重灌，换章 / 重排后新实例才重绑。 */
    private var ttsBoundChapter: TextChapter? = null

    /** 当前朗读句段（含真实起止下标）；null 表示无句段，高亮面据此清空。 */
    private var ttsSpokenSegment: TtsSegment? = null

    private val restoreAloudFollowRunnable = Runnable { restoreAloudFollowOnVisiblePage() }

    /** 最近一次朗读进度的章内字符位置; 供"回到朗读位置"在同章内即时跳转 */
    private var lastReadAloudChapterStart = -1
    private var lastReadAloudChapterIndex = -1

    private val upSeekBarThrottle = throttle(200) {
        activity.runOnUiThread {
            upSeekBarProgress()
            activity.exposedReadMenu.upSeekBar()
        }
    }

    /** 测试接缝：朗读浮条当前只读快照（仅供 androidTest 状态 / 令牌断言，不改任何行为）。 */
    fun aloudBarUiState(): ReadAloudBarUiState = aloudControls.currentUiState()

    /** 朗读浮条「暂停 / 继续」动作出口（原 ivPauseAloud 点击接线，业务逻辑原样保留）。 */
    fun onAloudBarPauseToggle() {
        if (BaseReadAloudService.pause) ReadAloud.resume(activity) else ReadAloud.pause(activity)
    }

    /** 朗读浮条「回到朗读位置」动作出口（原 llBackToSpeech 点击接线）。 */
    fun onAloudBarBackToSpeech() = backToSpeakingPosition()

    /** 朗读浮条「从此处朗读」动作出口（原 llReadFromHere 点击接线）。 */
    fun onAloudBarReadFromHere() {
        if (activity.paragraphController.paragraphModeActive) activity.paragraphController.startParagraphFromTop()
        else ReadBook.readAloud()
    }

    private fun attachTtsReaderHost() {
        ttsReaderHost.onSegmentHighlight = { segment ->
            applyTtsAloudSpan(segment)
        }
        ttsReaderHost.attach()
        bindTtsReaderChapter()
    }

    /**
     * 把当前章真实正文灌给朗读宿主。同章节实例（章内翻页）不重灌，避免重置朗读游标；
     * 换章 / 章节重排后实例变更才重绑。重灌时控制器先停旧句，新章从首句待命，不自动续读。
     */
    internal fun bindTtsReaderChapter() {
        val chapter = ReadBook.curTextChapter ?: return
        if (chapter === ttsBoundChapter) return
        ttsBoundChapter = chapter
        val content = chapter.takeIf { it.isCompleted }?.getContent().orEmpty()
        ttsReaderHost.bindChapter(content)
    }

    /**
     * 朗读句段高亮：按 [TtsSegment] 真实 charStart 点亮当前页既有朗读高亮槽。
     * 旧槽口径为起点亮到段尾，charEnd 不落旧槽（起止下标由宿主 / 控制器原样持有）；
     * 无句段时清空全部页朗读标记。下标越界守卫兜底，不向阅读视图抛异常。
     */
    private fun applyTtsAloudSpan(segment: TtsSegment?) {
        val chapter = ReadBook.curTextChapter ?: return
        // 先清上一段所在页的旧高亮；旧段位置已不可解析时回落全清兜底，不留残留。
        val old = ttsSpokenSegment
        if (old != null) {
            val oldPageIndex = chapter.getPageIndexByCharIndex(old.charStart).takeIf { it >= 0 }
            if (oldPageIndex != null) {
                chapter.getPage(oldPageIndex)?.removePageAloudSpan()
            } else {
                chapter.pages.forEach { it.removePageAloudSpan() }
            }
        }
        ttsSpokenSegment = segment
        if (segment == null) return
        // 总长取末页位置口径，不再为取长度整章拼接字符串。
        if (segment.charStart < 0 || segment.charEnd > chapter.totalReadLength) return
        val pageIndex = chapter.getPageIndexByCharIndex(segment.charStart)
            .takeIf { it >= 0 } ?: return
        val page = chapter.getPage(pageIndex) ?: return
        val offset = segment.charStart - chapter.getReadLength(pageIndex)
        if (offset >= 0) page.upPageAloudSpan(offset)
    }

    internal fun speak(text: String) {
        if (tts == null) {
            tts = TTS()
        }
        tts?.speak(text)
    }

    fun showReadAloudControls(resetPosition: Boolean = false) {
        aloudControls.reveal(resetPosition)
        scheduleAloudFollowCheck()
    }

    internal fun scheduleAloudFollowCheck() {
        // Manual navigation emits detach before changing the displayed page.
        activity.handler.removeCallbacks(restoreAloudFollowRunnable)
        activity.handler.post(restoreAloudFollowRunnable)
    }

    fun restoreAloudFollowOnVisiblePage() {
        if (activity.paragraphController.paragraphModeActive) return
        if (!BaseReadAloudService.isRun || ReadAloud.followReadAloudPosition ||
            !activity.getPrefBoolean(PreferKey.readAloudControlsRealtime, true)
        ) return
        val chapterStart = ReadAloud.readAloudChapterStart
        val chapterIndex = ReadAloud.readAloudChapterIndex
        if (chapterStart < 0 || chapterIndex != ReadBook.durChapterIndex) return
        val chapter = ReadBook.curTextChapter ?: return
        if (activity.readView.curPage.textPage !== chapter.getPage(ReadBook.durPageIndex)) return
        val (visibleChapter, line) = activity.readView.getReadAloudPos() ?: return
        if (visibleChapter != chapterIndex) return
        val speakingPage = chapter.getPageByReadPos(chapterStart) ?: return
        if (chapter.getPageByReadPos(line.chapterPosition) !== speakingPage) return
        ReadAloud.restoreReadAloudFollow()
        speakingPage.upPageAloudSpan(chapterStart - chapter.getReadLength(speakingPage.index))
        activity.readView.upContent(resetPageOffset = false)
    }

    /**
     * 更新进度条位置
     */
    fun upSeekBarProgress() {
        val progress = when (AppConfig.progressBarBehavior) {
            "page" -> ReadBook.durPageIndex
            else /* chapter */ -> ReadBook.durChapterIndex
        }
        activity.exposedReadMenu.setSeekPage(progress)
        activity.chromeProgressFraction = chromeFraction()
        activity.highlightController.refreshAnnotationBar()
    }

    /** 进度 0..1 镜像：页口径按章页数，章口径按模拟章数；分母缺失回落 0，不除零。 */
    internal fun chromeFraction(): Float {
        return when (AppConfig.progressBarBehavior) {
            "page" -> {
                val max = (ReadBook.curTextChapter?.pageSize?.minus(1))?.coerceAtLeast(0) ?: 0
                if (max <= 0) 0f else ReadBook.durPageIndex.toFloat() / max
            }

            else -> {
                val max = (ReadBook.simulatedChapterSize - 1).coerceAtLeast(0)
                if (max <= 0) 0f else ReadBook.durChapterIndex.toFloat() / max
            }
        }
    }

    /**
     * 回到朗读位置：恢复页面跟随朗读，并精确跳到当前朗读位置。
     * 同章内直接定位到已记录的朗读字符位置；跨章时打开朗读所在章节并定位到该字符位置。
     * 全程不打断当前朗读。
     */
    fun backToSpeakingPosition() {
        if (!BaseReadAloudService.isRun) return
        if (activity.paragraphController.paragraphModeActive) {
            activity.paragraphController.backToSpeakingPositionParagraph()
            return
        }
        val speakingChapterIndex = ReadAloud.readAloudChapterIndex
        // 优先用观察到的进度; 回退到服务里存活的朗读位置(Activity 重建后进度事件可能尚未到达)
        val chapterStart = lastReadAloudChapterStart.takeIf {
            lastReadAloudChapterIndex == speakingChapterIndex && it >= 0
        }
            ?: ReadAloud.readAloudChapterStart
        when {
            speakingChapterIndex >= 0 && speakingChapterIndex != ReadBook.durChapterIndex -> {
                // 跨章：打开朗读所在章节并精确定位到朗读字符位置。
                // openChapter 会先脱离跟随, 故在加载完成回调里再恢复跟随。
                val durChapterPos = chapterStart.coerceAtLeast(0)
                val bookUrl = ReadBook.book?.bookUrl
                ReadBook.openChapter(speakingChapterIndex, durChapterPos) {
                    if (BaseReadAloudService.isRun && ReadBook.book?.bookUrl == bookUrl &&
                        ReadBook.durChapterIndex == speakingChapterIndex &&
                        ReadAloud.readAloudChapterIndex == speakingChapterIndex
                    ) {
                        ReadAloud.restoreReadAloudFollow()
                        upTextChapterAloudSpan(ReadAloud.readAloudChapterStart)
                    }
                }
            }

            else -> {
                ReadAloud.restoreReadAloudFollow()
                if (chapterStart >= 0) upTextChapterAloudSpan(chapterStart)
            }
        }
    }

    /**
     * 把显示页定位到章内字符位置并绘制朗读高亮。
     */
    private fun upTextChapterAloudSpan(chapterStart: Int) {
        if (chapterStart < 0) return
        val textChapter = ReadBook.curTextChapter ?: return
        activity.lifecycleScope.launch(IO) {
            ReadBook.durChapterPos = chapterStart
            val pageIndex = ReadBook.durPageIndex
            val aloudSpanStart = chapterStart - textChapter.getReadLength(pageIndex)
            textChapter.getPage(pageIndex)?.upPageAloudSpan(aloudSpanStart)
            activity.upContent()
        }
    }

    /**
     * 显示朗读菜单
     */
    fun showReadAloudDialog() {
        activity.showDialogFragment<ReadAloudDialog>()
    }

    fun onClickReadAloud() {
        if (activity.paragraphController.paragraphModeActive) {
            activity.paragraphController.playParagraph()
            return
        }
        activity.autoPageStop()
        when {
            !BaseReadAloudService.isRun -> {
                ReadAloud.upReadAloudClass()
                val scrollPageAnim = ReadBook.pageAnim() == 3
                if (scrollPageAnim) {
                    val pos = activity.readView.getReadAloudPos()
                    if (pos != null) {
                        val (index, line) = pos
                        if (ReadBook.durChapterIndex != index) {
                            ReadBook.openChapter(index, line.chapterPosition, false) {
                                ReadBook.readAloud(
                                    startPos = line.pagePosition,
                                    rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                                )
                            }
                        } else {
                            ReadBook.durChapterPos = line.chapterPosition
                            ReadBook.readAloud(
                                startPos = line.pagePosition,
                                rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                            )
                        }
                    } else {
                        ReadBook.readAloud(rewindToSentenceStart = AppConfig.readAloudStartAtSentence)
                    }
                } else {
                    ReadBook.readAloud(rewindToSentenceStart = AppConfig.readAloudStartAtSentence)
                }
            }

            BaseReadAloudService.pause -> {
                val scrollPageAnim = ReadBook.pageAnim() == 3
                if (scrollPageAnim && activity.pageChanged) {
                    activity.pageChanged = false
                    val pos = activity.readView.getReadAloudPos()
                    if (pos != null) {
                        val (index, line) = pos
                        if (ReadBook.durChapterIndex != index) {
                            ReadBook.openChapter(index, line.chapterPosition, false) {
                                ReadBook.readAloud(
                                    startPos = line.pagePosition,
                                    rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                                )
                            }
                        } else {
                            ReadBook.durChapterPos = line.chapterPosition
                            ReadBook.readAloud(
                                startPos = line.pagePosition,
                                rewindToSentenceStart = AppConfig.readAloudStartAtSentence
                            )
                        }
                    } else {
                        ReadBook.readAloud(rewindToSentenceStart = AppConfig.readAloudStartAtSentence)
                    }
                } else {
                    ReadAloud.resume(activity)
                }
            }

            else -> ReadAloud.pause(activity)
        }
    }

    /** 浮条随菜单开合 / 朗读状态刷新可见性；菜单可见性口径留在宿主 Activity。 */
    internal fun updateControls(menuVisible: Boolean) {
        aloudControls.update(menuVisible)
    }

    /** 浮条复位显现；resetPosition 为真时回到初始停靠位置。 */
    internal fun revealControls(resetPosition: Boolean = false) {
        aloudControls.reveal(resetPosition)
    }

    /** 浮条随翻页 / 滚动位移拖动；百分比口径与宿主原实现一致。 */
    internal fun onMovement(delta: Float) {
        aloudControls.onMovement(delta)
    }

    /** 朗读进度事件：记录观察进度，段落模式刷新高亮，非跟随态安排跟随检查，跟随态定位并绘制高亮。 */
    fun onTtsProgress(chapterStart: Int) {
        lastReadAloudChapterStart = chapterStart
        lastReadAloudChapterIndex = ReadAloud.readAloudChapterIndex
        if (activity.paragraphController.paragraphModeActive) {
            activity.paragraphController.updateParagraphReadAloudHighlight()
            return
        }
        if (!ReadAloud.followReadAloudPosition) {
            scheduleAloudFollowCheck()
            return
        }
        activity.lifecycleScope.launch(Main.immediate) {
            if (BaseReadAloudService.shouldApplySpeechProgressToVisibleReader(
                    isSpeechPlaying = BaseReadAloudService.isPlay()
                )
            ) {
                ReadBook.curTextChapter?.let { textChapter ->
                    ReadBook.durChapterPos = chapterStart
                    val pageIndex = ReadBook.durPageIndex
                    val aloudSpanStart = chapterStart - textChapter.getReadLength(pageIndex)
                    val page = textChapter.getPage(pageIndex)
                    page?.upPageAloudSpan(aloudSpanStart)
                    if (activity.readView.isTouching && activity.readView.curPage.textPage === page) {
                        // Same-page speech ranges must not cancel the user's pending swipe.
                        activity.readView.curPage.invalidateContentView()
                        activity.readView.submitRenderTask()
                    } else {
                        activity.upContent()
                    }
                }
            }
        }
    }

    /** 朗读状态事件的非段落分支：停止 / 暂停时清空当前页朗读高亮。 */
    fun onAloudState(it: Int) {
        if (it == Status.STOP || it == Status.PAUSE) {
            ReadBook.curTextChapter?.let { textChapter ->
                val page = textChapter.getPageByReadPos(ReadBook.durChapterPos)
                if (page != null) {
                    page.removePageAloudSpan()
                    activity.readView.upContent(resetPageOffset = false)
                }
            }
        }
    }

    /** 进程重建前持久化浮条悬浮态。 */
    fun saveState(outState: Bundle) {
        outState.putBundle("aloudControls", aloudControls.save())
    }

    /** 进程重建后恢复浮条悬浮态。 */
    fun restoreState(state: Bundle?) {
        aloudControls.restore(state)
    }

    /** 分页完成后节流刷新进度条与菜单朗读状态。 */
    internal fun onLayoutPageCompleted() = upSeekBarThrottle.invoke()

    /** 销毁收口：取消进度节流尾部回调，释放浮条视图、解绑引擎桥、清空句段绑定与本地 TTS 实例。 */
    fun dispose() {
        // 节流句柄挂在 Debounce 伴生共享主线程 Handler 上：先摘排队回调，避免销毁后残留回调
        // 经 runOnUiThread 触碰已销毁的菜单与阅读视图；cancel 幂等，重复调用不抛异常。
        upSeekBarThrottle.cancel()
        aloudControls.dispose()
        ttsReaderHost.release()
        ttsBoundChapter = null
        ttsSpokenSegment = null
        tts?.clearTts()
    }

    /** 由宿主在装配期调用：绑定句段高亮回调并灌入当前章正文。 */
    fun attachHost() {
        attachTtsReaderHost()
    }
}
