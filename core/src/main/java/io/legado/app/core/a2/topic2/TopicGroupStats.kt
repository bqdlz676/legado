package io.legado.app.core.a2.topic2

/**
 * 专题聚合统计快照（只读不可变，纯 JVM）。
 *
 * 为什么与归并 / 消歧分件：统计回答「这批专题跑了多少次归并、合并、消歧、剔坏」，
 * 是跨批次回显口径；累计内聚在 [Recorder]，出账拷成 [Snapshot]，外部拿不到可变状态。
 */
object TopicGroupStats {

    /**
     * 只读统计快照（不可变纯数据）。
     *
     * @param groupCount 计入的归并批次。
     * @param mergedCount 条目去重合并次数。
     * @param disambiguatedCount 唯一消歧命中次数。
     * @param invalidCount 输入非法次数。
     * @param droppedCount 归并时被剔除的脏条目数。
     */
    data class Snapshot(
        val groupCount: Int,
        val mergedCount: Int,
        val disambiguatedCount: Int,
        val invalidCount: Int,
        val droppedCount: Int,
    )

    /** 全零基线：空批次出账用，无记录时不猜均值、不猜覆盖率。 */
    val EMPTY: Snapshot = Snapshot(0, 0, 0, 0, 0)

    /**
     * 累计记录器：逐条吃归并 / 消歧回执，出账时拷成快照。
     * 为什么不用全局单例：不同专题集合独立起止，多份记录互不串账。
     */
    class Recorder {

        private var groups = 0
        private var merged = 0
        private var disambiguated = 0
        private var invalid = 0
        private var dropped = 0

        /** 计入一条归并回执；Clamped 的剔条数并入 dropped 桶。 */
        fun recordGroup(outcome: TopicGrouper.GroupOutcome) {
            groups += 1
            when (outcome) {
                is TopicGrouper.GroupOutcome.Assumed -> Unit
                is TopicGrouper.GroupOutcome.Clamped -> dropped += outcome.droppedCount
                is TopicGrouper.GroupOutcome.Invalid -> invalid += 1
            }
        }

        /** 计入一次去重合并；合并口径由核心件裁定，记录器只计数。 */
        fun recordMerge() {
            merged += 1
        }

        /** 手工补记一批被剔除的脏条目；与归并回执自带的剔条数并入同一 dropped 桶。 */
        fun recordDropped(count: Int) {
            if (count > 0) dropped += count
        }

        /** 计入一条消歧回执；唯一命中进 disambiguated，非法进 invalid，并列不计成功。 */
        fun recordDisambig(outcome: AliasDisambiguator.DisambigOutcome) {
            when (outcome) {
                is AliasDisambiguator.DisambigOutcome.Assumed -> disambiguated += 1
                is AliasDisambiguator.DisambigOutcome.Clamped -> Unit
                is AliasDisambiguator.DisambigOutcome.Invalid -> invalid += 1
            }
        }

        /** 归并与消歧是否都有过有效落点；空记录返回 false。 */
        fun hasValidEntry(): Boolean = disambiguated + groups > 0

        /** 出只读快照；无记录时各桶归零，不补猜测值。 */
        fun snapshot(): Snapshot = Snapshot(
            groupCount = groups,
            mergedCount = merged,
            disambiguatedCount = disambiguated,
            invalidCount = invalid,
            droppedCount = dropped,
        )
    }
}
