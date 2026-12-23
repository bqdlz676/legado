package io.legado.app.core.text.glossary.wire

import io.legado.app.core.text.glossary.GlossaryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlossaryPrewarmPlan] 单测：预算内保序预热；超限自动降级为只建索引，原因可读。
 */
class GlossaryPrewarmPlanTest {

    /** 预算内：白名单三类按序预热，不降级。 */
    @Test
    fun `within budget keeps prewarm kinds in declared order`() {
        val plan = GlossaryPrewarmPlan.decide(budgetEntries = 100) { 10 }

        assertFalse(plan.degraded)
        assertFalse(plan.indexOnly)
        assertEquals(GlossaryPrewarmPlan.PREWARM_ORDER, plan.kinds)
        assertEquals(null, plan.degradeReason)
    }

    /** ⑤ 预估超预算：自动降级为只建索引不预热，reason 带 budget_exceeded 与两侧数值。 */
    @Test
    fun `over budget degrades to index-only with readable reason`() {
        val plan = GlossaryPrewarmPlan.decide(budgetEntries = 10) { 1000 }

        assertTrue(plan.degraded)
        assertTrue(plan.indexOnly)
        assertTrue(plan.kinds.isEmpty())
        assertNotNull(plan.degradeReason)
        assertTrue(plan.degradeReason!!.contains("budget_exceeded"))
        // 预估总量为三类合计 3000 条，预算 10 条。
        assertTrue(plan.degradeReason!!.contains("3000"))
        assertTrue(plan.degradeReason!!.contains("10"))
    }

    /** 地名属大表口径：显式不进预热白名单，首启不装配。 */
    @Test
    fun `place kind is excluded from prewarm whitelist`() {
        assertFalse(GlossaryPrewarmPlan.PREWARM_ORDER.contains(GlossaryKind.PLACE))
        assertTrue(GlossaryPrewarmPlan.NON_PREWARM_KINDS.contains(GlossaryKind.PLACE))
    }
}
