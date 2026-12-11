package io.legado.app.core.a2.notify2

/**
 * 通知画像只读快照：到期 / 超期 / 去重合并 / 抑制计数。
 *
 * 为什么用不可变快照：计数在提醒链路持续累加，直接暴露可变字段会让上层读到
 * 半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param dueCount 判为到期的条目数
 * @param overdueCount 判为超期的条目数
 * @param dedupMergedCount 被去重窗口合并的条数
 * @param suppressedCount 被静音或已读抑制的条数
 */
data class NotifyStats2(
    val dueCount: Long,
    val overdueCount: Long,
    val dedupMergedCount: Long,
    val suppressedCount: Long,
) {
    /** 到期与超期合计；供可投递量对账。 */
    fun deliverableCount(): Long = dueCount + overdueCount

    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: NotifyStats2 = NotifyStats2(0, 0, 0, 0)
    }
}

/**
 * 可变累加器：判定与抑制结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；判定归 [NotifyDueEvaluator2]，去重抑制归 [NotifyDedup2]。
 */
class NotifyStatsRecorder {

    private var due = 0L
    private var overdue = 0L
    private var merged = 0L
    private var suppressed = 0L

    /** 上报一条到期态判定结果。 */
    fun recordDue(state: NotifyDue2) {
        when (state) {
            NotifyDue2.DUE -> due++
            NotifyDue2.OVERDUE -> overdue++
            NotifyDue2.PENDING -> Unit
        }
    }

    /** 上报一次去重合并。 */
    fun recordMerged(count: Int) { merged += count }

    /** 上报一次抑制。 */
    fun recordSuppressed(count: Int) { suppressed += count }

    /** 取当前计数只读快照。 */
    fun snapshot(): NotifyStats2 =
        NotifyStats2(due, overdue, merged, suppressed)
}
