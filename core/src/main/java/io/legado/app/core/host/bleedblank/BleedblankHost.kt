package io.legado.app.core.host.bleedblank

/**
 * 空态判定状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、结果出，三种空态的优先级、
 * 文案键与处置建议收口在本类，接线侧只能发事件不能就地改结果；
 * 适用条件：不依赖系统时钟、不碰平台类型，全程整数，包间互不 import）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ink == 0 命中墨量为空，文案键 blank.ink.zero。
 * - ② absorbency < 0 或 > 1000 命中吸水性非法，文案键 blank.absorbency.illegal。
 * - ③ radius ≤ 0 命中半径为空，文案键 blank.radius.zero。
 * - ④ 优先级：墨量为零 → 吸水性非法 → 半径为零 → 正常；Ready / Degraded / Empty / Failed。
 */
class BleedblankHost {

    private companion object {
        /** 吸水性下限（判据②）。 */
        const val ABS_MIN = 0

        /** 吸水性上限（判据②）。 */
        const val ABS_MAX = 1000

        /** 墨量为零文案键（判据①）。 */
        const val KEY_INK_ZERO = "blank.ink.zero"

        /** 吸水性非法文案键（判据②）。 */
        const val KEY_ABS_ILLEGAL = "blank.absorbency.illegal"

        /** 半径为零文案键（判据③）。 */
        const val KEY_RADIUS_ZERO = "blank.radius.zero"

        /** 非空态文案键（判据④）。 */
        const val KEY_NORMAL = "blank.none"

        /** 墨量为零处置建议（判据①）。 */
        const val SUGGEST_INK_ZERO = "蘸墨后再落纸"

        /** 吸水性非法处置建议（判据②）。 */
        const val SUGGEST_ABS_ILLEGAL = "更换吸水性已知的纸张"

        /** 半径为零处置建议（判据③）。 */
        const val SUGGEST_RADIUS_ZERO = "墨量不足，渗化半径为零"

        /** 非空态处置建议（判据④）。 */
        const val SUGGEST_NORMAL = "落墨正常"
    }

    /** 当前判定结果（不可变，外部只读）。 */
    var outcome: BlankOutcome = BlankOutcome(
        kind = BlankKind.Normal,
        key = "",
        suggestion = "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BlankStats = BlankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankOutcome {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Classify -> onClassify(event.ink, event.absorbency, event.radius)
            is BlankEvent.Invalidate -> onInvalidate(event.reason)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onClassify(ink: Int, absorbency: Int, radius: Int): BlankOutcome {
        if (stage == BlankStage.Failed) {
            return reject()
        }

        when {
            // 判据①：墨量为零优先收口。
            ink == 0 -> {
                outcome = BlankOutcome(BlankKind.InkZero, KEY_INK_ZERO, SUGGEST_INK_ZERO)
                stage = BlankStage.Empty
                lastMark = BlankMark.EMPTY
                stats = stats.copy(inkZeroCount = stats.inkZeroCount + 1)
            }
            // 判据②：吸水性越界收口为非法。
            absorbency < ABS_MIN || absorbency > ABS_MAX -> {
                outcome = BlankOutcome(BlankKind.AbsorbencyIllegal, KEY_ABS_ILLEGAL, SUGGEST_ABS_ILLEGAL)
                stage = BlankStage.Degraded
                lastMark = BlankMark.ILLEGAL
                stats = stats.copy(absorbencyIllegalCount = stats.absorbencyIllegalCount + 1)
            }
            // 判据③：半径非正收口为空态。
            radius <= 0 -> {
                outcome = BlankOutcome(BlankKind.RadiusZero, KEY_RADIUS_ZERO, SUGGEST_RADIUS_ZERO)
                stage = BlankStage.Empty
                lastMark = BlankMark.EMPTY
                stats = stats.copy(radiusZeroCount = stats.radiusZeroCount + 1)
            }
            // 判据④：三项均正常。
            else -> {
                outcome = BlankOutcome(BlankKind.Normal, KEY_NORMAL, SUGGEST_NORMAL)
                stage = BlankStage.Ready
                lastMark = BlankMark.PLAIN
                stats = stats.copy(normalCount = stats.normalCount + 1)
            }
        }
        return outcome
    }

    private fun onInvalidate(reasonText: String): BlankOutcome {
        reason = reasonText
        stage = BlankStage.Failed
        lastMark = BlankMark.INVALID
        return outcome
    }

    private fun onReset(): BlankOutcome {
        outcome = BlankOutcome(BlankKind.Normal, "", "")
        reason = ""
        stage = BlankStage.Empty
        lastMark = BlankMark.PLAIN
        return outcome
    }

    private fun reject(): BlankOutcome {
        lastMark = BlankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return outcome
    }
}
