package io.legado.app.core.host.petalweight

/**
 * 瓣面留白测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣宽、线宽 ≥0 合法，负值落 Failed；瓣宽为 0 或线宽为 0 落 Empty；
 * 空白净宽 = 瓣宽 − 2 × 线宽，跌破 0 截到 0；空白率 = 空白净宽 × 1000 / 瓣宽，除法前先判瓣宽非零；
 * 空白率严格低于糊瓣阈值记糊瓣并落 Degraded；糊瓣时建议线宽 = 瓣宽 / 建议除数，下限 1。
 */
class PetalweightHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: WeightResult = WeightResult(
        petalWidth = 0,
        strokeWidth = 0,
        blankWidth = 0,
        blankPermille = 0,
        clogged = false,
        suggestedStroke = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PetalweightStats = PetalweightStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WeightEvent): WeightResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Measure -> onMeasure(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: WeightEvent.Measure): WeightResult {
        if (e.petalWidth < 0 || e.strokeWidth < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "weight-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = WeightStage.Failed
            return state
        }
        if (e.petalWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.WIDTH_ZERO
            lastHint = "weight-no-petal-width"
            reasonCode = 0
            state = WeightResult(
                petalWidth = 0,
                strokeWidth = e.strokeWidth,
                blankWidth = 0,
                blankPermille = 0,
                clogged = false,
                suggestedStroke = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        if (e.strokeWidth == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.STROKE_ZERO
            lastHint = "weight-no-stroke"
            reasonCode = 0
            state = WeightResult(
                petalWidth = e.petalWidth,
                strokeWidth = 0,
                blankWidth = 0,
                blankPermille = 0,
                clogged = false,
                suggestedStroke = 0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        val rawBlank = e.petalWidth - 2 * e.strokeWidth
        val blankWidth = if (rawBlank > 0) rawBlank else 0
        val blankPermille = blankWidth * PERMILLE_FULL / e.petalWidth
        val clogged = blankPermille < CLOG_LIMIT
        val suggestedStroke = if (clogged) {
            val byDivisor = e.petalWidth / SUGGEST_DIVISOR
            if (byDivisor >= 1) byDivisor else 1
        } else {
            e.strokeWidth
        }
        state = WeightResult(
            petalWidth = e.petalWidth,
            strokeWidth = e.strokeWidth,
            blankWidth = blankWidth,
            blankPermille = blankPermille,
            clogged = clogged,
            suggestedStroke = suggestedStroke,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            cloggedCount = stats.cloggedCount + if (clogged) 1 else 0,
            widthTotal = stats.widthTotal + e.petalWidth,
            strokeTotal = stats.strokeTotal + e.strokeWidth,
        )
        lastMark = if (clogged) WeightMark.CLOGGED else WeightMark.READY
        lastHint = if (clogged) "weight-clogged" else ""
        refreshStage(clogged)
        return state
    }

    private fun onReset(): WeightResult {
        state = WeightResult(
            petalWidth = 0,
            strokeWidth = 0,
            blankWidth = 0,
            blankPermille = 0,
            clogged = false,
            suggestedStroke = 0,
        )
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(clogged: Boolean) {
        if (stage == WeightStage.Failed) return
        stage = when {
            !configured -> WeightStage.Empty
            clogged -> WeightStage.Degraded
            else -> WeightStage.Ready
        }
    }

    companion object {
        /** 糊瓣阈值：空白率（千分比）低于该值判糊瓣。 */
        const val CLOG_LIMIT = 200

        /** 建议线宽除数：瓣宽除以该除数得到留白充足的线宽。 */
        const val SUGGEST_DIVISOR = 5

        /** 千分比满格。 */
        const val PERMILLE_FULL = 1000

        const val CODE_INVALID_INPUT = 1
    }
}
