package io.legado.app.core.host.typetrack

/** 最近一次事件的处置标记；私有封闭，不对外暴露动作。 */
enum class TypetrackMark {
    PLAIN,
    OK,
    DEGRADED,
    FAIL,
}

/**
 * 字距量宽器（纯 JVM，可单测，整数运算）。
 *
 * 输入字距模式、字数与字号（px），收口单字字距、整行宽增量与是否提前换行：
 * - 紧排字距 = −字号 / 20，松排字距 = 字号 / 10，正常为零；
 * - 整行宽增量 = 单字字距 × 字数；
 * - 仅松排且整行增量超过一个字宽时，记提前换行。
 *
 * 判据对应：
 * - 判据①：紧 / 正常 / 松三模式字距口径固定；
 * - 判据②：单字字距按字号整除得出，字号为正才做除法；
 * - 判据③：整行宽增量随字数联动，取具体差值；
 * - 判据④：提前换行只由松排大增量触发，紧排与正常不触发；
 * - 判据⑤：字数为零记降级，非法入参独立记失败；
 * - 判据⑥：Ready / Degraded / Empty / Failed 四态封闭。
 */
class TypetrackHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: TypetrackHostState = TypetrackHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: TypetrackState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TypetrackStats = TypetrackStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: TypetrackMark = TypetrackMark.PLAIN
        private set

    private val history: MutableList<TypetrackResult> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TypetrackEvent): TypetrackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TypetrackEvent.Measure -> onMeasure(
                mode = event.mode,
                glyphCount = event.glyphCount,
                fontPx = event.fontPx,
                nowMs = event.nowMs,
            )
            TypetrackEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(mode: TrackMode, glyphCount: Int, fontPx: Int, nowMs: Long): TypetrackState {
        if (fontPx <= 0 || glyphCount < 0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            history.add(invalidResult(mode, glyphCount, fontPx, nowMs))
            lastMark = TypetrackMark.FAIL
            refreshHostState()
            return snapshot()
        }
        val trackingPx = trackingForMode(mode, fontPx)
        val lineWidthDelta = trackingPx * glyphCount
        val earlyWrap = mode == TrackMode.LOOSE && lineWidthDelta > fontPx
        val result = TypetrackResult(
            mode = mode,
            glyphCount = glyphCount,
            fontPx = fontPx,
            trackingPx = trackingPx,
            lineWidthDelta = lineWidthDelta,
            earlyWrap = earlyWrap,
            atMs = nowMs,
        )
        history.add(result)
        when {
            glyphCount == 0 -> stats = stats.copy(degradedCount = stats.degradedCount + 1)
            else -> stats = stats.copy(readyCount = stats.readyCount + 1)
        }
        if (earlyWrap) {
            stats = stats.copy(earlyWrapCount = stats.earlyWrapCount + 1)
        }
        lastMark = when {
            glyphCount == 0 -> TypetrackMark.DEGRADED
            else -> TypetrackMark.OK
        }
        refreshHostState()
        return snapshot()
    }

    private fun trackingForMode(mode: TrackMode, fontPx: Int): Int = when (mode) {
        TrackMode.TIGHT -> -(fontPx / TIGHT_DIVISOR)
        TrackMode.NORMAL -> 0
        TrackMode.LOOSE -> fontPx / LOOSE_DIVISOR
    }

    private fun invalidResult(mode: TrackMode, glyphCount: Int, fontPx: Int, nowMs: Long): TypetrackResult =
        TypetrackResult(
            mode = mode,
            glyphCount = glyphCount,
            fontPx = fontPx,
            trackingPx = 0,
            lineWidthDelta = 0,
            earlyWrap = false,
            atMs = nowMs,
        )

    private fun onReset(): TypetrackState {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = TypetrackMark.PLAIN
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：非法入参为 Failed；空字数为 Degraded；有效量宽为 Ready；无记录为 Empty。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = TypetrackHostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.fontPx <= 0 || latest.glyphCount < 0 -> TypetrackHostState.Failed
            latest.glyphCount == 0 -> TypetrackHostState.Degraded
            else -> TypetrackHostState.Ready
        }
    }

    private fun snapshot(): TypetrackState {
        state = TypetrackState(
            latest = history.lastOrNull() ?: placeholderResult(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderResult(): TypetrackResult = TypetrackResult(
        mode = TrackMode.NORMAL,
        glyphCount = 0,
        fontPx = 0,
        trackingPx = 0,
        lineWidthDelta = 0,
        earlyWrap = false,
        atMs = 0L,
    )

    private fun emptyState(): TypetrackState = TypetrackState(
        latest = placeholderResult(),
        history = emptyList(),
    )

    private companion object {
        const val TIGHT_DIVISOR = 20
        const val LOOSE_DIVISOR = 10
    }
}
