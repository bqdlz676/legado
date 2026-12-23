package io.legado.app.core.host.typescale

/** 最近一次事件的处置标记；私有封闭，不对外暴露动作。 */
enum class TypescaleMark {
    PLAIN,
    OK,
    DEGRADED,
    FAIL,
}

/**
 * 竖排字号分级器（纯 JVM，可单测，整数运算）。
 *
 * 输入正文基准字号（px）与档位（-2…+4），收口各级字号、首行缩进与标点占位宽：
 * - 字号 = 基准字号 × 档位千分比 / 1000，整除截断；
 * - 首行缩进 = 两个全角字宽 = 2 × 字号；
 * - 标点占位宽 = 字号 / 2，字号非正先拦截再做除法。
 *
 * 判据对应：
 * - 判据①：档位 -2…+4 各档千分比固定，越界判非法；
 * - 判据②：基准字号 12…48 为舒适区间，9…11 与 49…64 为边缘降级；
 * - 判据③：首行缩进随字号联动，恒为两字宽；
 * - 判据④：标点占位宽取半字宽，整除前先判零；
 * - 判据⑤：非法入参独立收口，不混入分级结果；
 * - 判据⑥：Ready / Degraded / Empty / Failed 四态封闭。
 */
class TypescaleHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: TypescaleHostState = TypescaleHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: TypescaleState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TypescaleStats = TypescaleStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: TypescaleMark = TypescaleMark.PLAIN
        private set

    private val history: MutableList<TypescaleResult> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TypescaleEvent): TypescaleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TypescaleEvent.Evaluate -> onEvaluate(
                baseFontPx = event.baseFontPx,
                level = event.level,
                nowMs = event.nowMs,
            )
            TypescaleEvent.Reset -> onReset()
        }
    }

    private fun onEvaluate(baseFontPx: Int, level: Int, nowMs: Long): TypescaleState {
        if (baseFontPx <= 0 || baseFontPx > MAX_BASE_FONT || level < MIN_LEVEL || level > MAX_LEVEL) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            history.add(invalidResult(baseFontPx, level, nowMs))
            lastMark = TypescaleMark.FAIL
            refreshHostState()
            return snapshot()
        }
        val ratio = ratioForLevel(level)
        val fontPx = baseFontPx * ratio / RATIO_FULL
        val firstLineIndentPx = fontPx * INDENT_GLYPHS
        val punctuationSlotPx = if (fontPx > 0) fontPx / PUNCTUATION_HALF else 0
        val result = TypescaleResult(
            baseFontPx = baseFontPx,
            level = level,
            fontPx = fontPx,
            firstLineIndentPx = firstLineIndentPx,
            punctuationSlotPx = punctuationSlotPx,
            atMs = nowMs,
        )
        history.add(result)
        val edge = baseFontPx in EDGE_LOW..EDGE_HIGH_LOW || baseFontPx in EDGE_HIGH..MAX_BASE_FONT
        stats = if (edge) {
            stats.copy(degradedCount = stats.degradedCount + 1)
        } else {
            stats.copy(readyCount = stats.readyCount + 1)
        }
        lastMark = if (edge) TypescaleMark.DEGRADED else TypescaleMark.OK
        refreshHostState()
        return snapshot()
    }

    /** 档位千分比：-2 收缩到 850，+4 放大到 1300，逐档 75。 */
    private fun ratioForLevel(level: Int): Int = when (level) {
        -2 -> 850
        -1 -> 925
        0 -> 1000
        1 -> 1075
        2 -> 1150
        3 -> 1225
        else -> 1300
    }

    private fun invalidResult(baseFontPx: Int, level: Int, nowMs: Long): TypescaleResult = TypescaleResult(
        baseFontPx = baseFontPx,
        level = level,
        fontPx = 0,
        firstLineIndentPx = 0,
        punctuationSlotPx = 0,
        atMs = nowMs,
    )

    private fun onReset(): TypescaleState {
        history.clear()
        stats = stats.copy(resetCount = stats.resetCount + 1)
        lastMark = TypescaleMark.PLAIN
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：非法入参为 Failed；边缘字号为 Degraded；正常为 Ready；无记录为 Empty。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = TypescaleHostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.fontPx == 0 && latest.baseFontPx <= 0 -> TypescaleHostState.Failed
            latest.level < MIN_LEVEL || latest.level > MAX_LEVEL -> TypescaleHostState.Failed
            latest.baseFontPx > MAX_BASE_FONT -> TypescaleHostState.Failed
            latest.baseFontPx in EDGE_LOW..EDGE_HIGH_LOW || latest.baseFontPx in EDGE_HIGH..MAX_BASE_FONT -> TypescaleHostState.Degraded
            else -> TypescaleHostState.Ready
        }
    }

    private fun snapshot(): TypescaleState {
        state = TypescaleState(
            latest = history.lastOrNull() ?: placeholderResult(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderResult(): TypescaleResult = TypescaleResult(
        baseFontPx = 0,
        level = 0,
        fontPx = 0,
        firstLineIndentPx = 0,
        punctuationSlotPx = 0,
        atMs = 0L,
    )

    private fun emptyState(): TypescaleState = TypescaleState(
        latest = placeholderResult(),
        history = emptyList(),
    )

    private companion object {
        const val MIN_LEVEL = -2
        const val MAX_LEVEL = 4
        const val RATIO_FULL = 1000
        const val INDENT_GLYPHS = 2
        const val PUNCTUATION_HALF = 2
        const val MAX_BASE_FONT = 64
        const val EDGE_LOW = 9
        const val EDGE_HIGH_LOW = 11
        const val EDGE_HIGH = 49
    }
}
