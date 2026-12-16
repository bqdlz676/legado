package io.legado.app.core.text.glossary.wire

import io.legado.app.core.text.glossary.GlossaryCatalog
import io.legado.app.core.text.glossary.GlossaryKind

/**
 * 首启预热方案：顺序、预算与超限降级口径。
 *
 * 为什么单列编排：预热发生在启动链路，装哪几类、装到多大规模不能散落在调用方；本件只做
 * 纯决策（不碰句柄、不建索引），生产装配拿方案回写缓存，单测可直接喂预估数验降级分支。
 *
 * 〔预热白名单〕典故 → 人物（含别名 / 神祇）→ 名物；地名不预热——世界城市等大表十几万行，
 * 流式过表成本高，留到首屏真正扫描时按需装配，避免首启被大表拖住。
 */
object GlossaryPrewarmPlan {

    /** 预热类别顺序；数组序即首启装配先后。 */
    val PREWARM_ORDER: List<GlossaryKind> = listOf(
        GlossaryKind.ALLUSION,
        GlossaryKind.PERSON,
        GlossaryKind.ENTITY,
    )

    /** 显式不预热的类别：大表地名首启不装配，按需再建索引。 */
    val NON_PREWARM_KINDS: Set<GlossaryKind> = setOf(GlossaryKind.PLACE)

    /**
     * 预热方案：[kinds] 为本轮提前装配的类别（保序）；[budgetEntries] 为条目预算；
     * [degraded] 为超限降级态，[degradeReason] 降级原因可读（未降级为 null）。
     */
    data class Plan(
        val kinds: List<GlossaryKind>,
        val budgetEntries: Int,
        val degraded: Boolean,
        val degradeReason: String?,
    ) {
        /** 降级态：只建索引不预热，预热类别收空。 */
        val indexOnly: Boolean get() = degraded
    }

    /**
     * 按白名单顺序与预算定方案。[wanted] 为空集表示白名单全量；[estimate] 给出某类预估
     * 条目数（生产口径用 [quotaEstimate] 配额合计）。预估总量超预算 → 降级为只建索引不预热，
     * [Plan.degradeReason] 写明预估数与预算数，供体检页读。
     */
    fun decide(
        wanted: Set<GlossaryKind> = emptySet(),
        budgetEntries: Int,
        estimate: (GlossaryKind) -> Int = { 0 },
    ): Plan {
        val ordered = if (wanted.isEmpty()) PREWARM_ORDER else PREWARM_ORDER.filter { it in wanted }
        val estimated = ordered.sumOf { estimate(it) }
        if (estimated > budgetEntries) {
            return Plan(
                kinds = emptyList(),
                budgetEntries = budgetEntries,
                degraded = true,
                degradeReason = "budget_exceeded: 预估 $estimated 条超过预算 $budgetEntries 条，降级为只建索引不预热",
            )
        }
        return Plan(
            kinds = ordered,
            budgetEntries = budgetEntries,
            degraded = false,
            degradeReason = null,
        )
    }

    /** 配额合计预估：按 Catalog 源清单对类别求配额和；供 [decide] 的 estimate 默认口径。 */
    fun quotaEstimate(kind: GlossaryKind): Int =
        GlossaryCatalog.sources.filter { it.kind == kind }.sumOf { it.quota }
}
