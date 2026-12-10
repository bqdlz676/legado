package io.legado.app.core.a2.data2

/**
 * 数据域治理统计画像：跨多次对账/规划累计可用、隔离、问题各桶，出账冻结只读快照。
 *
 * 为什么统计与单次回执分件：单次回执是即时结论，画像是跨轮累计回显；累计放 [Recorder]，
 * 快照拷出后外部拿不到可变状态，避免上层读到半更新计数。
 */
object DataStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param rowsOk 可用行累计。
     * @param quarantined 被隔离坏行累计。
     * @param issues 问题明细条目累计。
     * @param incremental 判为增量的变更集累计。
     * @param full 判为全量的变更集累计。
     * @param assumed 沿用现状未改动的行累计。
     * @param clamped 多出记录被钳出正式集累计。
     * @param invalid 缺件/漂移/损坏/坏行合计累计。
     */
    data class Snapshot(
        val rowsOk: Int,
        val quarantined: Int,
        val issues: Int,
        val incremental: Int,
        val full: Int,
        val assumed: Int,
        val clamped: Int,
        val invalid: Int,
    ) {
        /** 空基线：无记录各桶归零，避免下游对 null 快照拆字段。 */
        companion object {
            val Empty: Snapshot = Snapshot(0, 0, 0, 0, 0, 0, 0, 0)
        }

        /** 合并两份快照：跨记录器汇总时各桶相加，不丢隔离行条目。 */
        fun merge(other: Snapshot): Snapshot = Snapshot(
            rowsOk = rowsOk + other.rowsOk,
            quarantined = quarantined + other.quarantined,
            issues = issues + other.issues,
            incremental = incremental + other.incremental,
            full = full + other.full,
            assumed = assumed + other.assumed,
            clamped = clamped + other.clamped,
            invalid = invalid + other.invalid,
        )
    }

    /** 累计记录器：逐条吃对账回执与变更规划。实例独立累计，勿改全局单例避免串账。 */
    class Recorder {

        private var rowsOk = 0
        private var quarantined = 0
        private var issues = 0
        private var incremental = 0
        private var full = 0
        private var assumed = 0
        private var clamped = 0
        private var invalid = 0

        /** 计入一份清单对账回执。 */
        fun recordReport(report: InventoryReport) {
            issues += report.issues.size
            invalid += report.missing.size + report.drift.size + report.mismatched.size
            clamped += report.extra.size
        }

        /** 计入一份变更规划。 */
        fun recordPlan(plan: ChangePlan) {
            rowsOk += plan.okRows.size
            quarantined += plan.quarantined.size
            invalid += plan.quarantined.size
            when (plan.kind) {
                ChangeKind.INCREMENTAL -> incremental++
                ChangeKind.FULL -> full++
                ChangeKind.MIXED -> Unit
            }
            assumed += plan.okRows.count { it.version <= plan.baseVersion }
        }

        /** 出只读快照；无记录时各桶归零，不猜均值。 */
        fun snapshot(): Snapshot = Snapshot(
            rowsOk = rowsOk,
            quarantined = quarantined,
            issues = issues,
            incremental = incremental,
            full = full,
            assumed = assumed,
            clamped = clamped,
            invalid = invalid,
        )
    }
}
