package io.legado.app.core.host.fleckblank

/**
 * 空态文案迁移器（纯 JVM，可单测；全程整数，不返 null 兜底）。
 *
 * 判定口径：
 * - 先判时刻与取值合法性，非法落 Failed，不抛异常；
 * - 三类空态各配固定文案键与补救建议，面孔字段全部带具体取值；
 * - 空态累计达到三次判 Degraded，提示引导链路可能需要人工介入。
 */
class FleckblankHost {

    /** 连续空态次数阈值：达到即判 Degraded。 */
    private val repeatLimit: Int = 3

    /** 初始占位面孔：未命中空态。 */
    var state: FleckblankFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FleckblankStage = FleckblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FleckblankMark = FleckblankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FleckblankStats = FleckblankStats.Empty
        private set

    /** 命中空态的累计次数。 */
    private var blankCount: Int = 0

    /** 事件入口：每条事件先累计 eventTotal，再按三类空态或 Reset 分发；
     *  计数与收口在同一处，避免漏计事件或把复位误当成一次空态结论。 */
    fun dispatch(event: FleckblankEvent): FleckblankFace {
        return when (event) {
            is FleckblankEvent.TotalZero -> totalZero(event.total, event.nowMs)
            is FleckblankEvent.AreaIllegal -> areaIllegal(event.area, event.nowMs)
            is FleckblankEvent.DiameterZero -> diameterZero(event.diameter, event.nowMs)
            // Reset 只回空面孔，不计入事件总数。
            FleckblankEvent.Reset -> onReset()
        }
    }

    /** 总数为零空态。 */
    fun totalZero(total: Int, nowMs: Long): FleckblankFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "blank time is negative")
        }
        if (total < 0) {
            return markInvalid("total-negative", "total must not be negative")
        }
        if (total != 0) {
            return markInvalid("total-not-zero", "total-zero state requires 0")
        }
        return acceptBlank(
            kind = "total_zero",
            sample = total,
            suggestion = "请先撒下第一片金屑",
            prompt = "金屑总数为零，纸面尚空",
        )
    }

    /** 面积非法空态：面积为负或为零均归此态。 */
    fun areaIllegal(area: Int, nowMs: Long): FleckblankFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "blank time is negative")
        }
        if (area > 0) {
            return markInvalid("area-not-illegal", "area-illegal state requires non-positive area")
        }
        return acceptBlank(
            kind = "area_illegal",
            sample = area,
            suggestion = "请重新量取纸面面积",
            prompt = "纸面面积非法（$area），无法排布",
        )
    }

    /** 直径为零空态。 */
    fun diameterZero(diameter: Int, nowMs: Long): FleckblankFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "blank time is negative")
        }
        if (diameter < 0) {
            return markInvalid("diameter-negative", "diameter must not be negative")
        }
        if (diameter != 0) {
            return markInvalid("diameter-not-zero", "diameter-zero state requires 0")
        }
        return acceptBlank(
            kind = "diameter_zero",
            sample = diameter,
            suggestion = "请设定金片直径",
            prompt = "金片直径为零，无法落片",
        )
    }

    private fun acceptBlank(kind: String, sample: Int, suggestion: String, prompt: String): FleckblankFace {
        blankCount++
        stats = stats.copy(
            eventTotal = stats.eventTotal + 1,
            placeholderCount = stats.placeholderCount + 1,
        )
        val face = FleckblankFace(
            kind = kind,
            sample = sample,
            copyKey = "fleckblank.$kind",
            suggestion = suggestion,
            prompt = prompt,
        )
        state = face
        lastMark = FleckblankMark.EMPTY
        lastHint = kind
        reason = ""
        stage = if (blankCount >= repeatLimit) FleckblankStage.Degraded else FleckblankStage.Empty
        if (stage == FleckblankStage.Degraded) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        return state
    }

    private fun markInvalid(hint: String, cause: String): FleckblankFace {
        stats = stats.copy(
            eventTotal = stats.eventTotal + 1,
            invalidCount = stats.invalidCount + 1,
        )
        lastMark = FleckblankMark.INVALID
        lastHint = hint
        stage = FleckblankStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): FleckblankFace {
        state = emptyFace()
        blankCount = 0
        stage = FleckblankStage.Empty
        reason = ""
        lastMark = FleckblankMark.PLAIN
        lastHint = ""
        return state
    }

    private fun emptyFace(): FleckblankFace = FleckblankFace(
        kind = "",
        sample = 0,
        copyKey = "",
        suggestion = "",
        prompt = "",
    )
}
