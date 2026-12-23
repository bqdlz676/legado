package io.legado.app.core.host.readerscrollbar

import io.legado.app.core.host.readerscrollbar.ScrollbarEvent
import io.legado.app.core.host.readerscrollbar.ScrollbarMark
import io.legado.app.core.host.readerscrollbar.ScrollbarStage
import io.legado.app.core.host.readerscrollbar.ScrollbarState
import io.legado.app.core.host.readerscrollbar.ReaderScrollbarStats

/**
 * 阅读器滚动条状态机迁移器（纯 JVM，可单测）。
 *
 * 职责：接收 [ScrollbarEvent]，依据本包冻结的迁移规则产出下一个 [ScrollbarState] 与显式
 * [ScrollbarStage]。视觉侧不得就地改状态，只能发事件；本包不读系统时钟，不持有平台类型。
 *
 * 迁移要点（对应派单判据）：
 * - 判据 ①：内容不高于视口时滑块不可见，offset 恒 0，计 hidden；
 * - 判据 ②：offset 钳到 [0, content - viewport]，越界计 clamped；
 * - 判据 ③：thumbHeight = viewport² / content（至少 [MIN_THUMB] px），内容为 0 按 1 防除零计 guard；
 * - 判据 ④：拖动中 [ScrollbarEvent.Scroll] 被忽略，计 rejected；
 * - 判据 ⑤：progress = offset / (content - viewport)，分母为 0 取 0.0；
 * - 判据 ⑥：Ready / Degraded(有 clamped/guard) / Empty(未测量) / Failed 保留位。
 */
class ReaderScrollbarHost {

    /** 当前位置快照（不可变，外部只读）。 */
    var state: ScrollbarState = ScrollbarState(0, 0, 0, thumbVisible = false, dragging = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ScrollbarStage = ScrollbarStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ScrollbarMark = ScrollbarMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReaderScrollbarStats = ReaderScrollbarStats.Empty
        private set

    /** 是否已收到过有效测量。 */
    private var measured: Boolean = false

    /** 是否曾出现越界钳制；一旦出现持续保持 Degraded。 */
    private var hasClamped: Boolean = false

    /** 是否曾触发除零防护；一旦出现持续保持 Degraded。 */
    private var hasGuard: Boolean = false

    /** 可滚范围上限；未测量为 0。 */
    private val upperBound: Int
        get() = maxOf(0, state.contentHeight - state.viewportHeight)

    /** 滑块高度（像素）：判据 ③，下限 [MIN_THUMB]。 */
    val thumbHeight: Int
        get() {
            val effectiveContent = if (state.contentHeight <= 0) 1 else state.contentHeight
            val raw = state.viewportHeight.toLong() * state.viewportHeight.toLong() / effectiveContent.toLong()
            return raw.toInt().coerceAtLeast(MIN_THUMB)
        }

    /** 滚动进度：判据 ⑤，分母为 0 取 0.0。 */
    val progress: Double
        get() {
            val span = state.contentHeight - state.viewportHeight
            if (span <= 0) return 0.0
            return state.offset.toDouble() / span.toDouble()
        }

    /** 事件入口。 */
    fun dispatch(event: ScrollbarEvent): ScrollbarState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ScrollbarEvent.Measure -> onMeasure(event.content, event.viewport)
            is ScrollbarEvent.Scroll -> onScroll(event.offset)
            ScrollbarEvent.BeginDrag -> onBeginDrag()
            is ScrollbarEvent.DragTo -> onDragTo(event.offset)
            ScrollbarEvent.EndDrag -> onEndDrag()
            ScrollbarEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(content: Int, viewport: Int): ScrollbarState {
        measured = true
        var guard = false
        if (content <= 0) {
            // 判据 ③：内容为 0 按 1 防除零，计 guard。
            guard = true
            hasGuard = true
            stats = stats.copy(guardCount = stats.guardCount + 1)
        }
        val contentHeight = if (content <= 0) 0 else content
        if (contentHeight <= viewport) {
            // 判据 ①：内容不高于视口，滑块隐藏，offset 恒 0。
            state = ScrollbarState(contentHeight, viewport, offset = 0, thumbVisible = false, dragging = false)
            lastMark = if (guard) ScrollbarMark.GUARD else ScrollbarMark.HIDDEN
            stats = stats.copy(hiddenCount = stats.hiddenCount + 1)
        } else {
            val upper = contentHeight - viewport
            val clamped = state.offset < 0 || state.offset > upper
            val nextOffset = state.offset.coerceIn(0, upper)
            state = ScrollbarState(contentHeight, viewport, nextOffset, thumbVisible = true, dragging = false)
            if (clamped) {
                hasClamped = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ScrollbarMark.CLAMPED
            } else {
                lastMark = if (guard) ScrollbarMark.GUARD else ScrollbarMark.PLAIN
            }
        }
        recomputeStage()
        return state
    }

    private fun onScroll(offset: Int): ScrollbarState {
        // 判据 ④：拖动中 Scroll 被忽略。
        if (state.dragging) {
            recordRejected()
            return state
        }
        if (!measured) {
            recordRejected()
            return state
        }
        applyOffset(offset)
        return state
    }

    private fun onBeginDrag(): ScrollbarState {
        if (!measured || state.contentHeight <= state.viewportHeight) {
            recordRejected()
            return state
        }
        state = state.copy(dragging = true)
        lastMark = ScrollbarMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onDragTo(offset: Int): ScrollbarState {
        if (!state.dragging) {
            recordRejected()
            return state
        }
        applyOffset(offset)
        return state
    }

    private fun onEndDrag(): ScrollbarState {
        state = state.copy(dragging = false)
        lastMark = ScrollbarMark.PLAIN
        recomputeStage()
        return state
    }

    private fun onReset(): ScrollbarState {
        state = ScrollbarState(0, 0, 0, thumbVisible = false, dragging = false)
        measured = false
        lastMark = ScrollbarMark.PLAIN
        recomputeStage()
        return state
    }

    /** 判据 ②：偏移双向钳制，越界计 clamped。 */
    private fun applyOffset(raw: Int) {
        val upper = upperBound
        val out = raw < 0 || raw > upper
        val next = raw.coerceIn(0, upper)
        state = state.copy(offset = next)
        if (out) {
            hasClamped = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ScrollbarMark.CLAMPED
        } else {
            lastMark = ScrollbarMark.PLAIN
        }
        recomputeStage()
    }

    private fun recordRejected() {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = ScrollbarMark.REJECTED
        recomputeStage()
    }

    /** 判据 ⑥：按测量与越界标记落四态；统计累计值不在复位时清零。 */
    private fun recomputeStage() {
        stage = when {
            !measured -> ScrollbarStage.Empty
            hasClamped || hasGuard -> ScrollbarStage.Degraded
            else -> ScrollbarStage.Ready
        }
    }

    companion object {
        /** 判据 ③：滑块高度像素下限。 */
        const val MIN_THUMB: Int = 24
    }
}
