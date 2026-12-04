package io.legado.app.core.a2.gesture2

/** 裁决结果：唯一胜出标 resolved；并列最高标 tie，交上层再定。 */
sealed interface VetoOutcome {

    /** 唯一胜出型。 */
    data class Resolved(val winner: GestureType) : VetoOutcome

    /** 最高优先级并列的候选；空候选也算并列，由上层走未分类支路。 */
    data class Tie(val candidates: List<GestureType>) : VetoOutcome
}

/**
 * 冲突裁决：多型同时命中时按优先级取一。
 *
 * 为什么优先级按「信号硬度」排：滑动由位移几何决定，最不易误判；长按由时长决定次之；
 * 双击是两次点击的时序合成，最易被连点误触发，故靠后；纯点击信号最弱垫底。
 */
object Veto {

    /** 优先级数值越大越优先；与枚举序分开写，便于调参不动 GestureType 声明。 */
    private val priority = mapOf(
        GestureType.SLIDE to 4,
        GestureType.LONG_PRESS to 3,
        GestureType.DOUBLE_TAP to 2,
        GestureType.TAP to 1,
    )

    /** 查某型优先级；测试与上层排序复用同一张表，避免另写一份口径。 */
    fun rank(type: GestureType): Int = priority.getValue(type)

    /**
     * 对候选列表裁决。
     *
     * 去重后只留最高优先级者：唯一即 Resolved，多个并列即 Tie；重复同型不参与并列。
     */
    fun arbitrate(candidates: List<GestureType>): VetoOutcome {
        if (candidates.isEmpty()) return VetoOutcome.Tie(emptyList())
        val top = candidates.maxOf { rank(it) }
        val winners = candidates.filter { rank(it) == top }.distinct()
        return if (winners.size == 1) {
            VetoOutcome.Resolved(winners.first())
        } else {
            VetoOutcome.Tie(winners)
        }
    }
}
