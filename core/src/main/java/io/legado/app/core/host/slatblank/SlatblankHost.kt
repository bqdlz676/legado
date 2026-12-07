package io.legado.app.core.host.slatblank

/**
 * 空态排查迁移器（纯 JVM，可单测；全程整数）。
 *
 * 判定口径：
 * - 先判时刻合法性，负时刻落 Failed，不抛异常；
 * - 负数量属非法入参落 Failed；
 * - 简数为零、简宽非正、绳数为零依次命中三种空态，各给稳定文案键与处置建议；
 * - 简宽超上限落 Degraded，建议拆分编绳；其余参数齐备落 Ready；
 * - 四态 Ready / Degraded / Empty / Failed，无 null 兜底。
 */
class SlatblankHost {

    private companion object {
        /** 简宽合法上限，超出提示拆分编绳。 */
        const val WIDE_MAX = 4096
    }

    /** 当前空态面孔（不可变，外部只读）。 */
    var state: SlatblankFace = emptyFace(0L)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SlatblankStage = SlatblankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SlatblankMark = SlatblankMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SlatblankStats = SlatblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: SlatblankEvent): SlatblankFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SlatblankEvent.Inspect -> onInspect(event.count, event.width, event.cords, event.nowMs)
            SlatblankEvent.Reset -> onReset()
        }
    }

    /** 一次空态排查，装配对应面孔。 */
    fun inspect(count: Int, width: Int, cords: Int, nowMs: Long): SlatblankFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "nowMs is negative", nowMs)
        }
        if (count < 0 || width < 0 || cords < 0) {
            return markInvalid("negative-value", "count/width/cords is negative", nowMs)
        }

        when {
            count == 0 -> {
                state = face(
                    case = BlankCase.COUNT_ZERO,
                    messageKey = "slatblank.count_zero",
                    adviceKey = "slatblank.advice.add_count",
                    actionable = true,
                    nowMs = nowMs,
                )
                stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
                lastMark = SlatblankMark.EMPTY
                lastHint = "count-zero"
                stage = SlatblankStage.Empty
            }
            width <= 0 -> {
                state = face(
                    case = BlankCase.WIDTH_INVALID,
                    messageKey = "slatblank.width_invalid",
                    adviceKey = "slatblank.advice.check_width",
                    actionable = false,
                    nowMs = nowMs,
                )
                stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
                lastMark = SlatblankMark.EMPTY
                lastHint = "width-invalid"
                stage = SlatblankStage.Empty
            }
            cords == 0 -> {
                state = face(
                    case = BlankCase.CORD_ZERO,
                    messageKey = "slatblank.cord_zero",
                    adviceKey = "slatblank.advice.add_cord",
                    actionable = true,
                    nowMs = nowMs,
                )
                stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
                lastMark = SlatblankMark.EMPTY
                lastHint = "cord-zero"
                stage = SlatblankStage.Empty
            }
            width > WIDE_MAX -> {
                state = face(
                    case = BlankCase.NONE,
                    messageKey = "slatblank.width_too_wide",
                    adviceKey = "slatblank.advice.split_bundle",
                    actionable = true,
                    nowMs = nowMs,
                )
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                lastMark = SlatblankMark.DEGRADED
                lastHint = "width-too-wide"
                stage = SlatblankStage.Degraded
            }
            else -> {
                state = face(
                    case = BlankCase.NONE,
                    messageKey = "slatblank.ready",
                    adviceKey = "slatblank.advice.none",
                    actionable = true,
                    nowMs = nowMs,
                )
                stats = stats.copy(finishedCount = stats.finishedCount + 1)
                lastMark = SlatblankMark.READY
                lastHint = ""
                stage = SlatblankStage.Ready
            }
        }
        reason = ""
        return state
    }

    private fun onInspect(count: Int, width: Int, cords: Int, nowMs: Long): SlatblankFace =
        inspect(count, width, cords, nowMs)

    private fun face(
        case: BlankCase,
        messageKey: String,
        adviceKey: String,
        actionable: Boolean,
        nowMs: Long,
    ): SlatblankFace = SlatblankFace(
        case = case,
        messageKey = messageKey,
        adviceKey = adviceKey,
        actionable = actionable,
        nowMs = nowMs,
    )

    private fun markInvalid(hint: String, cause: String, nowMs: Long): SlatblankFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = SlatblankMark.INVALID
        lastHint = hint
        stage = SlatblankStage.Failed
        reason = cause
        state = face(
            case = BlankCase.NONE,
            messageKey = "slatblank.invalid",
            adviceKey = "slatblank.advice.recheck",
            actionable = false,
            nowMs = nowMs,
        )
        return state
    }

    private fun onReset(): SlatblankFace {
        state = emptyFace(0L)
        stage = SlatblankStage.Empty
        reason = ""
        lastMark = SlatblankMark.PLAIN
        lastHint = ""
        return state
    }

    private fun emptyFace(nowMs: Long): SlatblankFace = SlatblankFace(
        case = BlankCase.NONE,
        messageKey = "",
        adviceKey = "",
        actionable = false,
        nowMs = nowMs,
    )
}
