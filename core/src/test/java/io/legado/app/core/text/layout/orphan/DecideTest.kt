package io.legado.app.core.text.layout.orphan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 整页统一裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧挪得动整段挪页标 moved；⑨整段超页就地拆标 split 且两侧不破下限；
 * ⑩多段互挤无解时依次放宽并收敛标 relaxed（断言循环次数有界）。
 */
class DecideTest {

    private val spec = OrphanSpec.of(minHeadLines = 2, minTailLines = 2, pageLines = 20)

    private fun pending(id: String, totalLines: Int, linesOnPage: Int) =
        PendingParagraph(Paragraph(id, totalLines), linesOnPage)

    @Test
    fun `整段放得进一页优先整段挪页标 moved`() {
        // 改坏：能整段走却就地留残片，即红。
        val result = Decide.decide(spec, listOf(pending("a", totalLines = 8, linesOnPage = 8)))
        assertEquals(1, result.decisions.size)
        val decision = result.decisions.first()
        assertEquals(DecisionStatus.MOVED, decision.status)
        assertEquals(8, decision.affectedLines)
        assertEquals(0, result.relaxedCount)
        assertEquals(0, result.relaxationSteps)
    }

    @Test
    fun `整段超页就地拆标 split 两侧不破下限`() {
        // 改坏：超页整段挪不动却硬走 moved，或拆开后侧跌破下限，即红。
        val result = Decide.decide(spec, listOf(pending("a", totalLines = 30, linesOnPage = 20)))
        val decision = result.decisions.first()
        assertEquals(DecisionStatus.SPLIT, decision.status)
        assertEquals(2, decision.affectedLines)
        // 本页留段首 2 行；下一页段末 28 行，两侧均不低于规格下限。
        assertTrue(30 - decision.affectedLines >= spec.minTailLines)
    }

    @Test
    fun `多段互挤无解按段长降序放宽到一行并收敛`() {
        // 改坏：互挤死锁时不收口、循环无界、或放宽后跌破一行地板，即红。
        val tight = OrphanSpec.of(minHeadLines = 2, minTailLines = 2, pageLines = 5)
        val pending = listOf(
            pending("a", totalLines = 6, linesOnPage = 3),
            pending("b", totalLines = 6, linesOnPage = 2),
            pending("c", totalLines = 6, linesOnPage = 2),
            pending("d", totalLines = 9, linesOnPage = 2),
        )

        val result = Decide.decide(tight, pending)

        assertEquals(4, result.decisions.size)
        assertEquals(2, result.relaxedCount)
        // 放宽轮数有界：每轮只放一段，上界即待裁段数，不许死循环。
        assertTrue(result.relaxationSteps > 0)
        assertTrue(result.relaxationSteps <= pending.size)

        val relaxed = result.decisions.filter { it.status == DecisionStatus.RELAXED }
        assertEquals(2, relaxed.size)
        for (decision in relaxed) {
            assertEquals(1, decision.affectedLines)
            val total = pending.first { it.paragraph.id == decision.paragraphId }.paragraph.totalLines
            assertTrue(total - decision.affectedLines >= 1)
        }
    }

    @Test
    fun `空待裁集安全返回空裁决`() {
        val result = Decide.decide(spec, emptyList())
        assertTrue(result.decisions.isEmpty())
        assertEquals(0, result.relaxationSteps)
    }
}
