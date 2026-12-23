package io.legado.app.core.host.cranewing

/**
 * 鹤翼翼展测算状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：翼展、羽数 ≥0 合法，负值落 Failed；翼展为 0 或羽数为 0 落 Empty；
 * 每羽间距 = 翼展 / 羽数（整数商，除法前先判羽数非零）；覆盖长度 = 羽数 × 间距；
 * 间距严格小于下限 2 判需减羽并落 Degraded；建议羽数取翼展 / 2，合规时回写原羽数。
 * nowMs 仅入参透传，不取系统时钟；包间互不 import。
 */
class CraneWingHost {

    /** 当前测算结果（不可变，外部只读）。 */
    var state: CraneWingResult = CraneWingResult(
        wingspan = 0,
        featherCount = 0,
        featherGap = 0,
        coverage = 0,
        needReduceFeathers = false,
        advisedFeathers = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CraneWingStage = CraneWingStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CraneWingMark = CraneWingMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CraneWingStats = CraneWingStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: CraneWingEvent): CraneWingResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CraneWingEvent.Measure -> onMeasure(event)
            CraneWingEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(e: CraneWingEvent.Measure): CraneWingResult {
        if (e.wingspan < 0 || e.featherCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CraneWingMark.INVALID
            lastHint = "cranewing-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = CraneWingStage.Failed
            return state
        }
        if (e.wingspan == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CraneWingMark.SPAN_ZERO
            lastHint = "cranewing-span-zero"
            reasonCode = 0
            state = CraneWingResult(
                wingspan = 0,
                featherCount = e.featherCount,
                featherGap = 0,
                coverage = 0,
                needReduceFeathers = false,
                advisedFeathers = 0,
            )
            configured = true
            stage = CraneWingStage.Empty
            return state
        }
        if (e.featherCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = CraneWingMark.FEATHER_ZERO
            lastHint = "cranewing-feather-zero"
            reasonCode = 0
            state = CraneWingResult(
                wingspan = e.wingspan,
                featherCount = 0,
                featherGap = 0,
                coverage = 0,
                needReduceFeathers = false,
                advisedFeathers = 0,
            )
            configured = true
            stage = CraneWingStage.Empty
            return state
        }
        val featherGap = e.wingspan / e.featherCount
        val coverage = e.featherCount * featherGap
        val needReduce = featherGap < MIN_GAP
        val advisedFeathers = if (needReduce) e.wingspan / MIN_GAP else e.featherCount
        state = CraneWingResult(
            wingspan = e.wingspan,
            featherCount = e.featherCount,
            featherGap = featherGap,
            coverage = coverage,
            needReduceFeathers = needReduce,
            advisedFeathers = advisedFeathers,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            reduceCount = stats.reduceCount + if (needReduce) 1 else 0,
            spanTotal = stats.spanTotal + e.wingspan,
            featherTotal = stats.featherTotal + e.featherCount,
        )
        lastMark = if (needReduce) CraneWingMark.REDUCE else CraneWingMark.READY
        lastHint = if (needReduce) "cranewing-reduce-feathers" else ""
        refreshStage(needReduce)
        return state
    }

    private fun onReset(): CraneWingResult {
        state = CraneWingResult(
            wingspan = 0,
            featherCount = 0,
            featherGap = 0,
            coverage = 0,
            needReduceFeathers = false,
            advisedFeathers = 0,
        )
        configured = false
        stage = CraneWingStage.Empty
        reasonCode = 0
        lastMark = CraneWingMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(reduce: Boolean) {
        if (stage == CraneWingStage.Failed) return
        stage = when {
            !configured -> CraneWingStage.Empty
            reduce -> CraneWingStage.Degraded
            else -> CraneWingStage.Ready
        }
    }

    companion object {
        /** 间距下限：每羽间距小于该值即判需减羽。 */
        const val MIN_GAP = 2

        const val CODE_INVALID_INPUT = 1
    }
}
