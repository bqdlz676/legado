package io.legado.app.core.text.layout.cache

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行数预算守卫单测：超预算按 LRU 逐出并报 evicted；单页超预算不缓存且带标记。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class BudgetGuardTest {

    /** ⑧ 超预算：逐出最旧条目，回执带 evicted 清单，剩余占用回到预算内。 */
    @Test
    fun `over budget evicts oldest and reports evicted`() {
        val guard = BudgetGuard(maxLines = 10)
        val entries = listOf(
            BudgetEntry(PageRef(0, 0), lines = 6),
            BudgetEntry(PageRef(0, 1), lines = 4),
        )

        val verdict = guard.admit(PageRef(1, 0), candidateLines = 3, entries = entries)

        assertTrue(verdict is BudgetVerdict.Admit)
        val admit = verdict as BudgetVerdict.Admit
        assertEquals(1, admit.evicted.size)
        assertEquals(PageRef(0, 0), admit.evicted.first().ref)
        assertEquals(6, admit.evicted.first().lines)
        assertEquals(7, admit.totalLines)
    }

    /** ⑨ 单页超预算：自身行数 > 整份预算，不入库，回执标 RejectOversize 并带引用。 */
    @Test
    fun `single oversized page rejected and marked`() {
        val guard = BudgetGuard(maxLines = 10)
        val entries = listOf(BudgetEntry(PageRef(0, 0), lines = 4))

        val verdict = guard.admit(PageRef(1, 0), candidateLines = 12, entries = entries)

        assertTrue(verdict is BudgetVerdict.RejectOversize)
        val reject = verdict as BudgetVerdict.RejectOversize
        assertEquals(PageRef(1, 0), reject.ref)
        assertEquals(12, reject.pageLines)
    }
}
