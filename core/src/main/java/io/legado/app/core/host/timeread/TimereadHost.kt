package io.legado.app.core.host.timeread

/**
 * 单章阅读时长估算宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 估算口径：
 * - 分钟数 = 字数 / 速度（整数除法）；剩余字数 × 60 / 速度 单独折算成秒；
 * - 速度低于 [MIN_SPEED] 或章字数为负进 Failed；规则列表为空落 Empty；
 * - 速度不超过 [COARSE_SPEED] 视为粗估，落 Degraded；
 * - 档位由速度落入 [SLOW_BAND_MAX] / [STEADY_BAND_MAX] 两段阈值给出。
 */
class TimereadHost {

    /** 当前估算只读快照（不可变，外部只读）。 */
    var state: ReadState = ReadState(emptyList(), 0, 0, 0L, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadStage = ReadStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadMark = ReadMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TimereadStats = TimereadStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadEvent): ReadState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadEvent.Estimate -> onEstimate(event.rules, event.speedWordsPerMin, event.nowMs)
            ReadEvent.Reset -> onReset()
        }
    }

    private fun onEstimate(rules: List<ReadRule>, speed: Int, nowMs: Long): ReadState {
        if (speed < MIN_SPEED) {
            stage = ReadStage.Failed
            reason = "阅读速度非法：speed=$speed"
            lastMark = ReadMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = ReadState(emptyList(), 0, speed, nowMs, reason)
            return state
        }
        for (rule in rules) {
            if (rule.wordCount < 0) {
                stage = ReadStage.Failed
                reason = "章字数为负：index=${rule.chapterIndex}, wordCount=${rule.wordCount}"
                lastMark = ReadMark.INVALID
                stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
                state = ReadState(emptyList(), 0, speed, nowMs, reason)
                return state
            }
        }
        if (rules.isEmpty()) {
            stage = ReadStage.Empty
            reason = ""
            lastMark = ReadMark.PLAIN
            state = ReadState(emptyList(), 0, speed, nowMs, reason)
            return state
        }
        val entries = rules.map { rule -> estimateOne(rule, speed) }
        val totalSeconds = entries.sumOf { it.seconds }
        val coarse = speed <= COARSE_SPEED
        stage = if (coarse) ReadStage.Degraded else ReadStage.Ready
        reason = if (coarse) "速度过低，时长估算偏粗" else ""
        lastMark = if (coarse) ReadMark.COARSE else ReadMark.PLAIN
        stats = stats.copy(
            estimatedCount = stats.estimatedCount + 1,
            coarseCount = stats.coarseCount + entries.size,
            totalSeconds = totalSeconds,
        )
        state = ReadState(entries, totalSeconds, speed, nowMs, reason)
        return state
    }

    /** 单章秒数：整分钟取整，余数字数按同速度折算成剩余秒。 */
    private fun estimateOne(rule: ReadRule, speed: Int): ReadEntry {
        val words = if (rule.wordCount <= 0) 0 else rule.wordCount
        val minutes = words / speed
        val remainder = words % speed
        val seconds = minutes * 60 + (remainder * 60) / speed
        return ReadEntry(rule.chapterIndex, rule.wordCount, seconds, speed, bandOf(speed))
    }

    /** 速度档位分段：慢读 / 稳读 / 快读。 */
    private fun bandOf(speed: Int): SpeedBand = when {
        speed <= SLOW_BAND_MAX -> SpeedBand.SLOW
        speed <= STEADY_BAND_MAX -> SpeedBand.STEADY
        else -> SpeedBand.SWIFT
    }

    private fun onReset(): ReadState {
        stage = ReadStage.Empty
        reason = ""
        lastMark = ReadMark.PLAIN
        state = ReadState(emptyList(), 0, 0, 0L, "")
        return state
    }
}
