package io.legado.app.core.a2.badge2

/**
 * 角标画像只读快照：各阅读态计数 + 叠加栈计数。
 *
 * 为什么用不可变快照：计数在书架链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param byState 各状态出现次数的只读快照
 * @param stackedCount 含次级角标的叠加栈次数
 * @param emptyCount 无任何角标的空栈次数
 */
data class BadgeStats2(
    val byState: Map<BookState2, Long>,
    val stackedCount: Long,
    val emptyCount: Long,
) {
    /** 各状态角标累计总数。 */
    fun totalBadges(): Long = byState.values.sum()

    /** 占比最高的状态；分布为空时返 null。 */
    fun dominantState(): BookState2? =
        byState.maxByOrNull { it.value }?.key

    companion object {
        /** 空基线：分布为空、计数归零，避免下游对 null 快照拆字段。 */
        val Empty: BadgeStats2 = BadgeStats2(emptyMap(), 0, 0)
    }
}

/**
 * 可变累加器：角标定型就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；判定与叠加归 [BadgeResolver2] / [BadgeStacker2]。
 */
class BadgeStatsRecorder {

    private val stateCounts = HashMap<BookState2, Long>()
    private var stacked = 0L
    private var empty = 0L

    /** 上报一枚定型角标的状态。 */
    fun recordBadge(state: BookState2) {
        stateCounts[state] = (stateCounts[state] ?: 0L) + 1L
    }

    /** 上报一个叠加栈：是否含次级、是否为空栈。 */
    fun recordStack(stack: BadgeStack2) {
        if (stack.primary == null) {
            empty++
        } else {
            if (stack.secondary.isNotEmpty()) stacked++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): BadgeStats2 =
        BadgeStats2(stateCounts.toMap(), stacked, empty)
}
