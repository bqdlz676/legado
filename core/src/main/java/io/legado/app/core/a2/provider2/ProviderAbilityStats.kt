package io.legado.app.core.a2.provider2

/**
 * 书源能力统计快照（只读不可变，纯 JVM）。
 *
 * 为什么与能力判定 / 排队分件：统计回答「评估了多少源、放行多少、夹取多少、失效多少」，
 * 是跨批次回显口径；累计内聚在 [Recorder]，出账拷成 [Snapshot]，外部拿不到可变状态。
 */
object ProviderAbilityStats {

    /**
     * 只读统计快照（不可变纯数据）。
     *
     * @param evaluatedCount 计入的能力评估批次。
     * @param assumedCount 字段齐备直接放行次数。
     * @param clampedCount 缺省 / 非关键问题被兜底次数。
     * @param invalidCount 关键字段非法次数。
     * @param degradedCount 被降级到队尾的失效源数。
     */
    data class Snapshot(
        val evaluatedCount: Int,
        val assumedCount: Int,
        val clampedCount: Int,
        val invalidCount: Int,
        val degradedCount: Int,
    )

    /** 全零基线：空批次出账用，无记录时不猜可用率、不猜分值。 */
    val EMPTY: Snapshot = Snapshot(0, 0, 0, 0, 0)

    /**
     * 累计记录器：逐条吃能力 / 排队回执，出账时拷成快照。
     * 为什么不用全局单例：不同书源集合独立起止，多份记录互不串账。
     */
    class Recorder {

        private var evaluated = 0
        private var assumed = 0
        private var clamped = 0
        private var invalid = 0
        private var degraded = 0

        /** 计入一条能力判定回执；三态分别归集，不混桶。 */
        fun recordCapability(outcome: SourceCapability.CapabilityOutcome) {
            evaluated += 1
            when (outcome) {
                is SourceCapability.CapabilityOutcome.Assumed -> assumed += 1
                is SourceCapability.CapabilityOutcome.Clamped -> clamped += 1
                is SourceCapability.CapabilityOutcome.Invalid -> invalid += 1
            }
        }

        /**
         * 计入一条排队回执；排队支路只把降级条数并入 degraded 桶，
         * Assumed / Invalid 不进能力评估的三态桶（evaluated / invalid 只记能力判定）。
         */
        fun recordQueue(outcome: SourceQueue.QueueOutcome) {
            when (outcome) {
                is SourceQueue.QueueOutcome.Assumed -> Unit
                is SourceQueue.QueueOutcome.Clamped -> degraded += outcome.degradedCount
                is SourceQueue.QueueOutcome.Invalid -> Unit
            }
        }

        /** 手工补记一次降级；与排队回执自带的降级数并入同一桶。 */
        fun recordDegraded(count: Int) {
            if (count > 0) degraded += count
        }

        /** 手工补记一条直接放行；与能力回执自带的 assumed 数并入同一桶。 */
        fun recordAssumed() {
            assumed += 1
        }

        /** 是否有过有效评估落点；空记录返回 false。 */
        fun hasValidEntry(): Boolean = assumed + clamped > 0

        /** 出只读快照；无记录时各桶归零，不补猜测值。 */
        fun snapshot(): Snapshot = Snapshot(
            evaluatedCount = evaluated,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
            degradedCount = degraded,
        )
    }
}
