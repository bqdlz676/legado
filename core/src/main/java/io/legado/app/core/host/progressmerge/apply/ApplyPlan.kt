package io.legado.app.core.host.progressmerge.apply

import io.legado.app.core.host.progressmerge.record.ProgressRecord

/**
 * 一条待写回条目：记录 + 规划时观测到的批次版本号 + 幂等标记。
 *
 * @property record 待写回记录。
 * @property observedVersion 规划时读到的来源批次版本；写回前由 [ApplyGuard] 比对当前版本。
 * @property idempotent 幂等标记：与书内当前在册记录同章、同下标、同跳转来源，
 *   重放不改变在册状态（时刻刷新不影响位置幂等性）。
 */
data class PlanEntry(
    val record: ProgressRecord,
    val observedVersion: Long,
    val idempotent: Boolean,
)

/**
 * 写回计划：条目按书聚合；对外只出只读视图，外部改返回值不回写内部。
 */
data class ApplyPlan(
    val entries: List<PlanEntry>,
) {
    /** 按书 id 聚合：键为 trim 后书 id，值为该书全部待写回条目。 */
    fun byBook(): Map<String, List<PlanEntry>> =
        entries.groupBy { it.record.normalizedBookId }

    /** 取某书的待写回条目；未命中返回空表。 */
    fun forBook(bookId: String): List<PlanEntry> =
        byBook()[bookId.trim()].orEmpty()

    val size: Int get() = entries.size

    companion object {
        /**
         * 规划写回：逐条与当前在册记录比对，打幂等标记。
         *
         * @param records 待写回记录。
         * @param observedVersion 规划时观测到的批次版本号。
         * @param current 当前在册记录（键为书 id）；缺书视为非幂等。
         */
        fun from(
            records: List<ProgressRecord>,
            observedVersion: Long,
            current: Map<String, ProgressRecord>,
        ): ApplyPlan {
            val built = records.map { r ->
                val cur = current[r.normalizedBookId]
                val idempotent = cur != null &&
                    cur.samePositionAs(r) &&
                    cur.manualJump == r.manualJump
                PlanEntry(r, observedVersion, idempotent)
            }
            return ApplyPlan(built)
        }
    }
}
