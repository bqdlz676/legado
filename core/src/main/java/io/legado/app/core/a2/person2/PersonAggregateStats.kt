package io.legado.app.core.a2.person2

/**
 * 人物聚合统计快照（只读不可变，纯 JVM）。
 *
 * 为什么与归并 / 消歧分件：统计回答「这批人物跑了多少次归并、合并、消歧、剔坏、累计
 * 出场多少」，是跨批次回显口径；累计内聚在 [Recorder]，出账拷成 [Snapshot]，
 * 外部拿不到可变状态。
 */
object PersonAggregateStats {

    /**
     * 只读统计快照（不可变纯数据）。
     *
     * @param mergeCount 计入的归并批次。
     * @param entryCount 合并后计入的人物条数。
     * @param resolvedCount 唯一消歧命中次数。
     * @param invalidCount 输入非法 / 消歧失败次数。
     * @param droppedCount 归并时被剔除的脏条目数。
     * @param appearanceTotal 累计出场人次。
     */
    data class Snapshot(
        val mergeCount: Int,
        val entryCount: Int,
        val resolvedCount: Int,
        val invalidCount: Int,
        val droppedCount: Int,
        val appearanceTotal: Int,
    )

    /** 全零基线：空批次出账用，无记录时不猜均值、不猜出场。 */
    val EMPTY: Snapshot = Snapshot(0, 0, 0, 0, 0, 0)

    /**
     * 累计记录器：逐条吃归并 / 消歧回执，出账时拷成快照。
     * 为什么不用全局单例：不同人物集合独立起止，多份记录互不串账。
     */
    class Recorder {

        private var merges = 0
        private var entries = 0
        private var resolved = 0
        private var invalid = 0
        private var dropped = 0
        private var appearances = 0

        /** 计入一条归并回执；Clamped 的剔条数并入 dropped 桶，成功条目数并入 entryCount。 */
        fun recordMerge(outcome: PersonMerger.MergeOutcome) {
            merges += 1
            when (outcome) {
                is PersonMerger.MergeOutcome.Assumed -> entries += outcome.merged.size
                is PersonMerger.MergeOutcome.Clamped -> {
                    entries += outcome.merged.size
                    dropped += outcome.droppedCount
                }
                is PersonMerger.MergeOutcome.Invalid -> invalid += 1
            }
        }

        /** 计入一条消歧回执；唯一命中进 resolved，失败进 invalid，并列不计成功。 */
        fun recordResolve(outcome: PersonNameResolver.ResolveOutcome) {
            when (outcome) {
                is PersonNameResolver.ResolveOutcome.Assumed -> resolved += 1
                is PersonNameResolver.ResolveOutcome.Clamped -> Unit
                is PersonNameResolver.ResolveOutcome.Invalid -> invalid += 1
            }
        }

        /** 手工补记一批出场人次；负数不计入累计。 */
        fun recordAppearances(count: Int) {
            if (count > 0) appearances += count
        }

        /** 归并与消歧是否都有过有效落点；空记录返回 false。 */
        fun hasValidEntry(): Boolean = entries + resolved > 0

        /** 出只读快照；无记录时各桶归零，不补猜测值。 */
        fun snapshot(): Snapshot = Snapshot(
            mergeCount = merges,
            entryCount = entries,
            resolvedCount = resolved,
            invalidCount = invalid,
            droppedCount = dropped,
            appearanceTotal = appearances,
        )
    }
}
