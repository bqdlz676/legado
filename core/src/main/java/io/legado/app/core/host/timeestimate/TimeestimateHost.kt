package io.legado.app.core.host.timeestimate

/**
 * 全书剩余时长估算宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 估算口径：
 * - 剩余秒数 = 剩余字数 / 速度 × 60 + 余数字数 × 60 / 速度（整数取整）；
 * - 速度低于 [MIN_SPEED]、剩余字数或总字数为负进 Failed；剩余字数为 0 落 Empty；
 * - 秒数不足 1 分记 MINUTES 档「不足 1 分」；不足 1 小时记「分 秒」；
 *   达到 1 小时记「小时 分」，秒在上界被截断；
 * - 速度不超过 [LOW_SPEED] 视为粗估，落 Degraded；
 * - 置信档：低速记 LOW；稳速且样本充足记 HIGH；其余记 MEDIUM。
 */
class TimeestimateHost {

    /** 当前估算只读快照（不可变，外部只读）。 */
    var state: EstimateState = EstimateState(
        EstimateOutcome(0, 0, "", RemainUnit.DONE, Confidence.MEDIUM),
        0L,
        "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: EstimateStage = EstimateStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: EstimateMark = EstimateMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TimeestimateStats = TimeestimateStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EstimateEvent): EstimateState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is EstimateEvent.Estimate -> onEstimate(event.rule, event.nowMs)
            EstimateEvent.Reset -> onReset()
        }
    }

    private fun onEstimate(rule: EstimateRule, nowMs: Long): EstimateState {
        if (rule.speedWordsPerMin < MIN_SPEED) {
            stage = EstimateStage.Failed
            reason = "阅读速度非法：speed=${rule.speedWordsPerMin}"
            lastMark = EstimateMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = EstimateState(state.outcome, nowMs, reason)
            return state
        }
        if (rule.remainingWords < 0 || rule.totalWords < 0) {
            stage = EstimateStage.Failed
            reason = "字数非法：remaining=${rule.remainingWords}, total=${rule.totalWords}"
            lastMark = EstimateMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = EstimateState(state.outcome, nowMs, reason)
            return state
        }
        if (rule.remainingWords == 0) {
            stage = EstimateStage.Empty
            reason = ""
            lastMark = EstimateMark.PLAIN
            val done = EstimateOutcome(0, 0, "已读完", RemainUnit.DONE, Confidence.MEDIUM)
            state = EstimateState(done, nowMs, reason)
            return state
        }
        val speed = rule.speedWordsPerMin
        val minutes = rule.remainingWords / speed
        val remainder = rule.remainingWords % speed
        val remainingSeconds = minutes * 60 + (remainder * 60) / speed
        val unit = unitOf(remainingSeconds)
        val label = labelOf(remainingSeconds, unit)
        val confidence = confidenceOf(speed, rule.remainingWords)
        val loose = speed <= LOW_SPEED
        stage = if (loose) EstimateStage.Degraded else EstimateStage.Ready
        reason = if (loose) "速度过低，剩余时长估计偏粗" else ""
        lastMark = if (loose) EstimateMark.LOOSE else EstimateMark.PLAIN
        stats = stats.copy(
            estimateCount = stats.estimateCount + 1,
            looseCount = stats.looseCount + if (loose) 1 else 0,
            totalRemainingSeconds = remainingSeconds,
        )
        val outcome = EstimateOutcome(rule.remainingWords, remainingSeconds, label, unit, confidence)
        state = EstimateState(outcome, nowMs, reason)
        return state
    }

    /** 展示单位：不足 1 小时记 MINUTES，达到 1 小时记 HOURS。 */
    private fun unitOf(remainingSeconds: Int): RemainUnit = when {
        remainingSeconds < 3600 -> RemainUnit.MINUTES
        else -> RemainUnit.HOURS
    }

    /** 分档文本：不足 1 分 / 分秒 / 时分；时分档截断秒，分秒档截断时。 */
    private fun labelOf(remainingSeconds: Int, unit: RemainUnit): String = when (unit) {
        RemainUnit.DONE -> "已读完"
        RemainUnit.MINUTES -> if (remainingSeconds < 60) {
            "不足 1 分"
        } else {
            "${remainingSeconds / 60} 分 ${remainingSeconds % 60} 秒"
        }
        RemainUnit.HOURS -> {
            val hours = remainingSeconds / 3600
            val minutes = (remainingSeconds % 3600) / 60
            "$hours 小时 $minutes 分"
        }
    }

    /** 置信档：低速 LOW；稳速且样本充足 HIGH；其余 MEDIUM。 */
    private fun confidenceOf(speed: Int, remainingWords: Int): Confidence = when {
        speed <= LOW_SPEED -> Confidence.LOW
        speed >= STEADY_SPEED && remainingWords >= SMALL_SAMPLE -> Confidence.HIGH
        else -> Confidence.MEDIUM
    }

    private fun onReset(): EstimateState {
        stage = EstimateStage.Empty
        reason = ""
        lastMark = EstimateMark.PLAIN
        state = EstimateState(
            EstimateOutcome(0, 0, "", RemainUnit.DONE, Confidence.MEDIUM),
            0L,
            "",
        )
        return state
    }
}
