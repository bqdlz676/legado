package io.legado.app.core.host.permplan.deny

import io.legado.app.core.host.permplan.ask.PermKind

/**
 * 一条待展示的降级说明：种类 + 已收口的文案。文案由 [DenyCopy] 产出，本类只做收纳。
 */
data class DenyItem(
    val kind: PermKind,
    val copy: String,
)

/**
 * 预算裁决结果。
 *
 * @property kept 保留逐条展示的条目（最前若干条）。
 * @property mergedSummary 超限后合并出的一条汇总说明；未超限为 `null`。
 * @property mergedCount 被并入汇总说明的条目数；未超限为 0。
 */
data class DenyBudgetResult(
    val kept: List<DenyItem>,
    val mergedSummary: String?,
    val mergedCount: Int,
)

/**
 * 同一页降级条数上限：超限后尾部条目合并成一条汇总说明，避免一屏堆一串权限提示。
 *
 * 为什么保留 `limit - 1` 条而不是全并：汇总说明本身占一条展示位，留出位置给它；
 * 上限 ≤0 兜底为 1，避免构造出「一条都不许留」的非法预算。
 */
class DenyBudget(private val limit: Int) {

    private val effectiveLimit: Int = if (limit <= 0) 1 else limit

    /** 按预算收纳条目；返回不可变快照。 */
    fun admit(items: List<DenyItem>): DenyBudgetResult {
        if (items.size <= effectiveLimit) {
            return DenyBudgetResult(items.toList(), null, 0)
        }
        val keepCount = effectiveLimit - 1
        val kept = items.take(keepCount)
        val merged = items.drop(keepCount)
        val summary = "另有 ${merged.size} 项降级说明已合并：" +
            merged.joinToString("；") { it.copy }
        return DenyBudgetResult(kept, summary, merged.size)
    }
}
