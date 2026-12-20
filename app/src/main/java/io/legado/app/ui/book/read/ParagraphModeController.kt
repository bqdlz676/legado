package io.legado.app.ui.book.read

import android.os.Bundle
import android.view.View
import androidx.lifecycle.Lifecycle
import io.legado.app.R
import io.legado.app.constant.Status
import io.legado.app.data.entities.Book
import io.legado.app.help.config.AppConfig
import io.legado.app.model.ParagraphTtsStart
import io.legado.app.model.ParagraphTtsStopped
import io.legado.app.model.ReadAloud
import io.legado.app.model.ReadBook
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.book.read.paragraph.ParagraphItem
import io.legado.app.ui.book.read.paragraph.ParagraphReadView

/**
 * 段落模式子系统控制器：段落视图装配 / 章节渲染 / 朗读高亮 / 段落朗读暂停续读 /
 * 会话与暂停态恢复收口在此。纯搬移自 [ReadBookActivity]，方法体与字段语义逐字保留；
 * 宿主视图、朗读浮条与排版引擎经 [ReadBookActivity] 既有内部访问器透传，不改变既有行为。
 */
internal class ParagraphModeController(private val activity: ReadBookActivity) {

    internal var paragraphModeActive = false
    private var pausedParagraphViewport: ParagraphReadView.Viewport? = null
    private data class SpokenLocation(val bookUrl: String, val chapterUrl: String, val itemId: String)
    private var pausedSpokenLocation: SpokenLocation? = null
    private var paragraphReaderSession = 0L
    private var paragraphAloudOnPause = false
    private var paragraphBookOnPause: String? = null
    private var paragraphRenderedPosition: Int? = null
    private var lastParagraphAloudState: Int? = null

    private fun currentSpokenLocation(): SpokenLocation? =
        BaseReadAloudService.currentParagraphProgress()?.let { progress ->
            SpokenLocation(progress.bookUrl, progress.anchor.chapterUrl, progress.anchor.itemId)
        }

    fun clearPausedParagraphViewport() {
        pausedParagraphViewport = null
        pausedSpokenLocation = null
    }

    /** 新意图进入时清掉段落模式暂停态（视口快照、暂停朗读标记、暂停所在书）。 */
    fun clearPauseState() {
        clearPausedParagraphViewport()
        paragraphAloudOnPause = false
        paragraphBookOnPause = null
    }

    fun updateParagraphMode() {
        val enabled = AppConfig.paragraphReadMode
        val changed = paragraphModeActive != enabled
        if (changed) {
            if (paragraphModeActive) activity.paragraphReadView.reportTopItem()
            else activity.readView.updateScrollReadPosition(preserveText = true)
            activity.readView.cancelTouchGestures()
            activity.readView.cancelSelect(true)
            activity.readView.markReadPositionChanged()
            clearPausedParagraphViewport()
        }
        paragraphModeActive = enabled
        activity.readView.visibility = if (enabled) View.INVISIBLE else View.VISIBLE
        activity.readView.importantForAccessibility = if (enabled) {
            View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        } else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        activity.paragraphReadView.visibility = if (enabled) View.VISIBLE else View.GONE
        activity.paragraphReadView.importantForAccessibility = if (enabled) {
            View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        } else View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (enabled) {
            if (changed) activity.autoPageStop()
            activity.paragraphReadView.upStyle()
            renderParagraphContent()
        } else if (changed) activity.readView.upContent(resetPageOffset = true)
        if (changed && BaseReadAloudService.isRun && ReadBook.curTextChapter?.isCompleted == true) {
            ReadAloud.restoreReadAloudFollow()
            ReadBook.readAloud(!BaseReadAloudService.pause)
        }
        if (enabled && activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            if (paragraphReaderSession == 0L) paragraphReaderSession = newParagraphReaderSession()
            ReadBook.paragraphReaderVisibleSession = paragraphReaderSession
        } else {
            ReadBook.paragraphReaderVisibleSession = 0L
            if (!enabled) paragraphReaderSession = 0L
        }
        updateParagraphReadAloudHighlight()
        activity.updateReadAloudFloatBar()
    }

    private fun newParagraphReaderSession() = System.nanoTime().takeIf { it != 0L } ?: 1L

    /**
     * 装配段落视图：注册宿主尺寸监听（段落模式下只刷新段落背景，保留阅读位置与焦点），
     * 并接回菜单 / 图片 / 翻章 / 暂停续读 / 顶项落盘 / 用户滚动等既有回调。
     */
    fun attachParagraphReadView() {
        activity.readView.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            val width = right - left
            val height = bottom - top
            if (paragraphModeActive && width > 0 && height > 0 &&
                (width != oldRight - oldLeft || height != oldBottom - oldTop)
            ) {
                // ReadView.onSizeChanged has now replaced the provisional background.
                // Refresh only the background so reading position and focus are preserved.
                activity.paragraphReadView.upBackground()
            }
        }
        activity.paragraphReadView.apply {
            onMenu = { activity.showActionMenu() }
            onImage = { item ->
                item.imageSrc?.let { src ->
                    item.imageClick?.let { activity.clickImg(it, src) } ?: activity.oldClickImg(src)
                }
            }
            onPreviousChapter = {
                clearPausedParagraphViewport()
                ReadAloud.changeParagraphChapter(activity, false)
            }
            onNextChapter = {
                clearPausedParagraphViewport()
                ReadAloud.changeParagraphChapter(activity, true)
            }
            onPlayPause = { playParagraph() }
            onTopItemChanged = { saveParagraphTop(it) }
            onUserScroll = {
                activity.readView.markReadPositionChanged()
                if (BaseReadAloudService.isRun) clearPausedParagraphViewport()
                if (BaseReadAloudService.isRun && ReadAloud.followReadAloudPosition) {
                    ReadAloud.detachReadAloudFollow()
                    activity.updateReadAloudFloatBar()
                }
            }
        }
    }

    fun renderParagraphContent() {
        if (!paragraphModeActive) return
        val chapter = ReadBook.curTextChapter
        val view = activity.paragraphReadView
        if (ReadBook.msg != null || chapter == null || !chapter.isCompleted) {
            view.showMessage(ReadBook.msg ?: activity.getString(R.string.loading))
            return
        }
        val position = ReadBook.durChapterPos
        if (!view.isShowing(chapter)) {
            if (pausedParagraphViewport?.bookUrl != ReadBook.book?.bookUrl ||
                pausedParagraphViewport?.chapterUrl != chapter.chapter.url) clearPausedParagraphViewport()
            val anchor = ReadBook.book?.config?.paragraphAnchor?.takeIf {
                it.chapterUrl == chapter.chapter.url && it.chapterPosition == position
            }
            view.setChapter(chapter, anchor?.itemId, position)
        } else if ((!BaseReadAloudService.isRun || !ReadAloud.followReadAloudPosition) &&
            paragraphRenderedPosition != position) view.scrollToPosition(position)
        paragraphRenderedPosition = position
        view.updateControls()
        updateParagraphReadAloudHighlight()
    }

    fun updateParagraphReadAloudHighlight() {
        activity.paragraphReadView.updateReadAloudHighlight(
            if (paragraphModeActive) BaseReadAloudService.currentParagraphHighlight() else null
        )
    }

    fun saveParagraphTop(item: ParagraphItem) {
        if (!paragraphModeActive || paragraphReaderSession == 0L ||
            BaseReadAloudService.isRun && ReadAloud.followReadAloudPosition) return
        val chapter = ReadBook.curTextChapter ?: return
        if (!activity.paragraphReadView.isShowing(chapter)) return
        val book = ReadBook.book ?: return
        val anchor = Book.ParagraphAnchor(chapter.chapter.url, item.id, item.chapterPosition)
        val changed = ReadBook.durChapterPos != item.chapterPosition || book.config.paragraphAnchor != anchor
        ReadBook.durChapterPos = item.chapterPosition
        paragraphRenderedPosition = item.chapterPosition
        book.config.paragraphAnchor = anchor
        if (changed) {
            ReadBook.saveRead(true)
            activity.readAloudController.upSeekBarProgress()
        }
    }

    fun startParagraphFromTop() {
        val item = activity.paragraphReadView.topItem ?: return
        activity.autoPageStop()
        if (!BaseReadAloudService.isRun) ReadAloud.upReadAloudClass()
        clearPausedParagraphViewport()
        ReadAloud.playParagraph(activity, item.chapterPosition, item.id)
    }

    fun playParagraph() {
        when {
            BaseReadAloudService.isPlay() -> {
                pausedParagraphViewport = activity.paragraphReadView.captureViewport()
                pausedSpokenLocation = currentSpokenLocation()
                ReadAloud.pause(activity)
            }
            BaseReadAloudService.isRun -> {
                if (ReadAloud.followReadAloudPosition) {
                    pausedParagraphViewport?.let(activity.paragraphReadView::restoreViewport)
                }
                clearPausedParagraphViewport()
                ReadAloud.resume(activity)
            }
            else -> startParagraphFromTop()
        }
    }

    /** 回到朗读位置的段落分支：恢复跟随并定位到段落锚点；跨章先开章再定位。 */
    fun backToSpeakingPositionParagraph() {
        val progress = BaseReadAloudService.currentParagraphProgress() ?: return
        if (ReadBook.book?.bookUrl != progress.bookUrl) return
        val follow = {
            val current = BaseReadAloudService.currentParagraphProgress()
            if (current != null && current.bookUrl == progress.bookUrl &&
                current.chapterIndex == ReadBook.durChapterIndex) {
                ReadAloud.restoreReadAloudFollow()
                ReadBook.durChapterPos = current.chapterPosition
                ReadBook.book?.config?.paragraphAnchor = current.anchor
                clearPausedParagraphViewport()
                renderParagraphContent()
                activity.paragraphReadView.followSpeech(current.anchor.itemId)
            }
        }
        if (progress.chapterIndex != ReadBook.durChapterIndex) {
            ReadBook.openChapter(progress.chapterIndex, progress.chapterPosition, success = { follow() })
        } else follow()
    }

    /** 进程重建后段落暂停态落盘：视口 / 暂停时段 / 朗读位置锚点。 */
    fun saveState(outState: Bundle) {
        outState.putParcelable("pausedParagraphViewport", pausedParagraphViewport)
        outState.putBoolean("paragraphAloudOnPause", paragraphModeActive && BaseReadAloudService.isRun)
        outState.putString("paragraphBookOnPause", ReadBook.book?.bookUrl)
        pausedSpokenLocation?.let { location ->
            outState.putBundle("pausedParagraphSpeech", Bundle().apply {
                putString("book", location.bookUrl)
                putString("chapter", location.chapterUrl)
                putString("item", location.itemId)
            })
        }
    }

    /** 进程重建后恢复段落暂停态；无存档时字段保持默认。 */
    fun restoreState(savedInstanceState: Bundle?) {
        if (paragraphModeActive) {
            pausedParagraphViewport = savedInstanceState?.getParcelable("pausedParagraphViewport")
            paragraphAloudOnPause = savedInstanceState?.getBoolean("paragraphAloudOnPause") == true
            paragraphBookOnPause = savedInstanceState?.getString("paragraphBookOnPause")
            savedInstanceState?.getBundle("pausedParagraphSpeech")?.let { state ->
                val book = state.getString("book") ?: return@let
                val chapter = state.getString("chapter") ?: return@let
                val item = state.getString("item") ?: return@let
                pausedSpokenLocation = SpokenLocation(book, chapter, item)
            }
        }
    }

    /** 回到前台：续接暂停的段落朗读视口，未在朗读时回到存档章节位置。 */
    fun onResumeParagraph() {
        if (paragraphModeActive) {
            paragraphReaderSession = newParagraphReaderSession()
            ReadBook.paragraphReaderVisibleSession = paragraphReaderSession
            if (paragraphAloudOnPause && paragraphBookOnPause == ReadBook.book?.bookUrl &&
                ReadAloud.followReadAloudPosition) {
                val location = currentSpokenLocation()
                if (BaseReadAloudService.pause && location != null) {
                    val viewport = ParagraphReadView.Viewport(location.bookUrl, location.chapterUrl, location.itemId, 0)
                    if (pausedParagraphViewport == null || pausedSpokenLocation != location) {
                        pausedParagraphViewport = viewport
                        pausedSpokenLocation = location
                    }
                    pausedParagraphViewport?.let(activity.paragraphReadView::restoreViewport)
                } else if (BaseReadAloudService.isPlay()) activity.readAloudController.backToSpeakingPosition()
                else if (!BaseReadAloudService.isRun) {
                    clearPausedParagraphViewport()
                    ReadBook.book?.let { book ->
                        ReadBook.openChapter(book.durChapterIndex, book.durChapterPos, success = {
                            renderParagraphContent()
                            book.config.paragraphAnchor?.let { activity.paragraphReadView.followSpeech(it.itemId) }
                        })
                    }
                }
            }
        }
        paragraphAloudOnPause = false
    }

    /** 离开前台：记录段落顶项与暂停时段，释放可见会话。 */
    fun onPauseParagraph() {
        if (paragraphModeActive) activity.paragraphReadView.reportTopItem()
        paragraphAloudOnPause = paragraphModeActive && BaseReadAloudService.isRun
        paragraphBookOnPause = ReadBook.book?.bookUrl
        ReadBook.paragraphReaderVisibleSession = 0L
        paragraphReaderSession = 0L
    }

    /** 销毁时释放可见会话；仅当当前会话仍为本段读者时清零。 */
    fun onDestroySessionReset() {
        if (ReadBook.paragraphReaderVisibleSession == paragraphReaderSession) {
            ReadBook.paragraphReaderVisibleSession = 0L
        }
    }

    /** 朗读状态事件的段落分支：暂停 / 播放 / 停止时捕获或恢复视口，刷新高亮与浮条。 */
    fun onAloudState(it: Int) {
        activity.paragraphReadView.updateControls()
        when (it) {
            Status.PAUSE -> if (BaseReadAloudService.isRun &&
                pausedParagraphViewport == null && paragraphReaderSession != 0L) {
                pausedParagraphViewport = activity.paragraphReadView.captureViewport()
                pausedSpokenLocation = currentSpokenLocation()
            }
            Status.PLAY -> if (lastParagraphAloudState == Status.PAUSE) {
                if (ReadAloud.followReadAloudPosition) {
                    pausedParagraphViewport?.let(activity.paragraphReadView::restoreViewport)
                }
                clearPausedParagraphViewport()
            }
            Status.STOP -> clearPausedParagraphViewport()
        }
        lastParagraphAloudState = it
        updateParagraphReadAloudHighlight()
        activity.updateReadAloudFloatBar()
    }

    /** UP_CONFIG 事件重组前：段落模式下先记录顶项并保留当前阅读位置。 */
    fun onUpConfigBefore() {
        if (paragraphModeActive) {
            activity.paragraphReadView.reportTopItem()
            ReadBook.preserveCurrentPositionForRefresh()
        }
    }

    /** UP_CONFIG 事件重组后：段落模式下刷新样式并重渲染段落内容。 */
    fun onUpConfigAfter() {
        if (paragraphModeActive) {
            activity.paragraphReadView.upStyle()
            renderParagraphContent()
        }
    }

    /** 段落朗读开始：刷新高亮，跟随锚点段落定位。 */
    fun onParagraphTtsStart(event: ParagraphTtsStart) {
        if (paragraphModeActive) updateParagraphReadAloudHighlight()
        if (paragraphModeActive && BaseReadAloudService.isPlay() &&
            ReadAloud.followReadAloudPosition && ReadBook.book?.bookUrl == event.bookUrl &&
            ReadBook.durChapterIndex == event.chapterIndex &&
            BaseReadAloudService.currentParagraphProgress()?.anchor?.itemId == event.itemId) {
            renderParagraphContent()
            activity.paragraphReadView.followSpeech(event.itemId)
        }
    }

    /** 段落朗读停止：同会话落盘段落顶项位置。 */
    fun onParagraphTtsStop(event: ParagraphTtsStopped) {
        if (paragraphModeActive && !BaseReadAloudService.isRun &&
            event.readerSession != 0L && event.readerSession == paragraphReaderSession &&
            ReadBook.book?.bookUrl == event.bookUrl) {
            activity.paragraphReadView.reportTopItem()
            ReadBook.saveRead(true)
        }
    }
}
