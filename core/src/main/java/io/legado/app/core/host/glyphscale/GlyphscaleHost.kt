package io.legado.app.core.host.glyphscale

/**
 * 字号缩放链状态机迁移器（纯 JVM，纯整数半角单位；事件进结论出）。
 *
 * 迁移要点（对应派单判据）：
 * - 半角单位存储字号，每级下探半角数减 1，对应 0.5 磅（判据①）；
 * - 当前级整行宽按整数比例折算，向下取整（判据②）；
 * - 基准字号钳位 [8, 96]，越界记 clipped 并计入钳位统计（判据③）；
 * - 缩到半角下限仍宽于预算判 overflow=true、进 Failed（判据④）；
 * - 基准字号 / 预算非正或推进宽为负判 Failed（判据⑤）；
 * - 四态收口：Ready / Degraded / Empty / Failed（判据⑥）。
 *
 * 边界兜底：空序列、非法输入都不崩；重复查询覆盖上一轮结论。
 */
class GlyphscaleHost {

    var state: ScaleState = ScaleState.Empty
        private set

    var stage: GlyphscaleStage = GlyphscaleStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: GlyphscaleMark = GlyphscaleMark.PLAIN
        private set

    var stats: GlyphscaleStats = GlyphscaleStats.Empty
        private set

    private var lastResult: ScaleResult? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GlyphscaleEvent): ScaleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GlyphscaleEvent.Scale -> onScale(event.query)
            is GlyphscaleEvent.Reset -> onReset()
        }
    }

    private fun onScale(query: ScaleQuery): ScaleState {
        if (query.baseSize <= 0 || query.budget <= 0) {
            fail("基准字号或预算非正：baseSize=${query.baseSize}, budget=${query.budget}")
            return publish(query.nowMs)
        }
        if (query.advances.isEmpty()) {
            lastResult = ScaleResult(
                actualSize = query.baseSize,
                level = 0,
                halfUnits = query.baseSize * 2,
                totalWidth = 0,
                clipped = false,
                overflow = false,
            )
            stage = GlyphscaleStage.Empty
            lastMark = GlyphscaleMark.PLAIN
            stats = stats.copy(scaledCount = stats.scaledCount + 1)
            return publish(query.nowMs)
        }
        if (query.advances.any { it < 0 }) {
            fail("存在负推进宽：advances=${query.advances}")
            return publish(query.nowMs)
        }
        val clampedBase = query.baseSize.coerceIn(SIZE_MIN, SIZE_MAX)
        val clipped = clampedBase != query.baseSize
        val baseHalf = clampedBase * 2
        var halfUnits = baseHalf
        var level = 0
        var totalWidth = widthAt(halfUnits, baseHalf, query.advances)
        while (totalWidth > query.budget && halfUnits > HALF_MIN) {
            halfUnits -= 1
            level += 1
            totalWidth = widthAt(halfUnits, baseHalf, query.advances)
        }
        if (totalWidth > query.budget) {
            lastResult = ScaleResult(
                actualSize = halfUnits / 2,
                level = level,
                halfUnits = halfUnits,
                totalWidth = totalWidth,
                clipped = clipped,
                overflow = true,
            )
            fail("最小字号仍溢出：totalWidth=$totalWidth, budget=${query.budget}")
            return publish(query.nowMs)
        }
        lastResult = ScaleResult(
            actualSize = halfUnits / 2,
            level = level,
            halfUnits = halfUnits,
            totalWidth = totalWidth,
            clipped = clipped,
            overflow = false,
        )
        val degraded = level > 0 || clipped
        when {
            clipped -> lastMark = GlyphscaleMark.CLAMPED
            level > 0 -> lastMark = GlyphscaleMark.SCALED
            else -> lastMark = GlyphscaleMark.PLAIN
        }
        stage = if (degraded) GlyphscaleStage.Degraded else GlyphscaleStage.Ready
        stats = stats.copy(
            scaledCount = stats.scaledCount + 1,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
            clampCount = stats.clampCount + if (clipped) 1 else 0,
        )
        return publish(query.nowMs)
    }

    private fun onReset(): ScaleState {
        lastResult = null
        reason = ""
        stage = GlyphscaleStage.Empty
        lastMark = GlyphscaleMark.PLAIN
        return publish(0L)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = GlyphscaleStage.Failed
        lastMark = GlyphscaleMark.FAILED
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(nowMs: Long): ScaleState {
        state = ScaleState(lastResult, nowMs)
        return state
    }

    private fun widthAt(halfUnits: Int, baseHalf: Int, advances: List<Int>): Int =
        advances.sumOf { it * halfUnits / baseHalf }
}
