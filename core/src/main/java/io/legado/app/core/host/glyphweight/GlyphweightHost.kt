package io.legado.app.core.host.glyphweight

/**
 * 字重与字距换算状态机迁移器（纯 JVM，纯整数档表；事件进结论出）。
 *
 * 迁移要点（对应派单判据）：
 * - 三档补偿：细 −2/+1、常规 0/0、粗 +3/−1，叠加到基准值（判据①）；
 * - 笔画钳位 [0, 32]，字距钳位 [−16, 16]（判据②）；
 * - 任一要素越界即 clamped=true，记一次降级并累加钳位次数（判据③）；
 * - 基准笔画 / 字距为负判 Failed（判据④）；
 * - 档表 when 全覆盖三枚举，无默认兜底分支（判据⑤）；
 * - 四态收口：Ready / Degraded / Empty / Failed（判据⑥）。
 *
 * 边界兜底：非法输入不写入结论；重复换算覆盖上一轮结果。
 */
class GlyphweightHost {

    var state: WeightState = WeightState.Empty
        private set

    var stage: GlyphweightStage = GlyphweightStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: GlyphweightMark = GlyphweightMark.PLAIN
        private set

    var stats: GlyphweightStats = GlyphweightStats.Empty
        private set

    private var lastResult: WeightResult? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GlyphweightEvent): WeightState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GlyphweightEvent.Apply -> onApply(event.query)
            is GlyphweightEvent.Reset -> onReset()
        }
    }

    private fun onApply(query: WeightQuery): WeightState {
        if (query.baseStroke < 0 || query.baseTracking < 0) {
            reason = "基准值为负：stroke=${query.baseStroke}, tracking=${query.baseTracking}"
            stage = GlyphweightStage.Failed
            lastMark = GlyphweightMark.FAILED
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return publish(query.nowMs)
        }
        val profile = profile(query.grade)
        val rawStroke = query.baseStroke + profile.strokeComp
        val rawTracking = query.baseTracking + profile.trackingAdd
        val stroke = rawStroke.coerceIn(STROKE_MIN, STROKE_MAX)
        val tracking = rawTracking.coerceIn(TRACK_MIN, TRACK_MAX)
        val strokeClamped = stroke != rawStroke
        val trackClamped = tracking != rawTracking
        val clamped = strokeClamped || trackClamped
        val clampHits = (if (strokeClamped) 1 else 0) + (if (trackClamped) 1 else 0)
        lastResult = WeightResult(query.grade, stroke, tracking, clamped)
        if (clamped) {
            stage = GlyphweightStage.Degraded
            lastMark = GlyphweightMark.CLAMPED
            stats = stats.copy(
                degradedCount = stats.degradedCount + 1,
                clampCount = stats.clampCount + clampHits,
            )
        } else {
            stage = GlyphweightStage.Ready
            lastMark = GlyphweightMark.PLAIN
        }
        stats = stats.copy(applyCount = stats.applyCount + 1)
        return publish(query.nowMs)
    }

    private fun onReset(): WeightState {
        lastResult = null
        reason = ""
        stage = GlyphweightStage.Empty
        lastMark = GlyphweightMark.PLAIN
        return publish(0L)
    }

    private fun publish(nowMs: Long): WeightState {
        state = WeightState(lastResult, nowMs)
        return state
    }

    companion object {

        /** 档位补偿表：细 / 常规 / 粗三档全覆盖。 */
        fun profile(grade: WeightGrade): WeightProfile = when (grade) {
            WeightGrade.Thin -> WeightProfile(WeightGrade.Thin, strokeComp = -2, trackingAdd = 1)
            WeightGrade.Regular -> WeightProfile(WeightGrade.Regular, strokeComp = 0, trackingAdd = 0)
            WeightGrade.Bold -> WeightProfile(WeightGrade.Bold, strokeComp = 3, trackingAdd = -1)
        }
    }
}
