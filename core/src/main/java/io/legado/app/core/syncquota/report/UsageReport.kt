package io.legado.app.core.syncquota.report

/**
 * 用量环比报告：对比两张快照，按类型分组出 [UsageReportRow]。
 * 纯函数：不读时钟；前后快照时刻各自保留在快照内。
 */
class UsageReport private constructor(
    val rows: List<UsageReportRow>,
) {
    /** 按类型取行；未出现在任一张快照中的类型无行。 */
    fun rowOf(kind: String): UsageReportRow? = rows.firstOrNull { it.kind == kind }

    /** 增长行数概览。 */
    val grewCount: Int get() = rows.count { it.grew }

    companion object {
        /**
         * 生成环比：类型并集（前快照 ∪ 现快照），逐类型配对。
         * 前值缺项按 0、现值缺项按 0；前值 0 的除零保护见 [UsageReportRow.ratio]。
         */
        fun compare(previous: UsageSnapshot, current: UsageSnapshot): UsageReport {
            val kinds = previous.byKind.keys + current.byKind.keys
            val rows = kinds.map { kind ->
                UsageReportRow(
                    kind = kind,
                    previous = previous.countOf(kind),
                    current = current.countOf(kind),
                )
            }.sortedBy { it.kind }
            return UsageReport(rows)
        }
    }
}
