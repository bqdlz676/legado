package io.legado.app.core.text.layout.orphan

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 孤行寡行统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：规格三态、段首两态、段末两态、裁决三态、被挪 / 被拆段数、
 * 平均挪动行数；空样本记零不拿空除。
 */
class OrphanStatsTest {

    private val valid = OrphanSpec.of(minHeadLines = 2, minTailLines = 2, pageLines = 20)

    @Test
    fun `统计计数与录入裁决一一对应`() {
        // 改坏：任一计数漏记、串态，或平均挪动行数口径漂移，即红。
        val stats = OrphanStats()

        val invalid = OrphanSpec.of(2, 2, 0)
        val clamped = OrphanSpec.of(0, 1, 20)
        val impossible = OrphanSpec.of(5, 5, 8)

        val orphan = Widow.widow(Paragraph("a", totalLines = 6), linesOnPage = 1, valid)
        val tiny = Widow.widow(Paragraph("b", totalLines = 1), linesOnPage = 1, valid)

        val widow = WidowTail.widowTail(Paragraph("c", totalLines = 6, prevPageLines = 4), 1, valid)
        val cannot = WidowTail.widowTail(Paragraph("d", totalLines = 6, prevPageLines = 0), 1, valid)

        val moved = Decision("e", DecisionStatus.MOVED, affectedLines = 8)
        val split = Decision("f", DecisionStatus.SPLIT, affectedLines = 2)
        val relaxed = Decision("g", DecisionStatus.RELAXED, affectedLines = 1)

        stats.record(invalid, orphan, widow, moved)
        stats.record(clamped, tiny, cannot, split)
        stats.record(impossible, null, null, relaxed)

        val snap = stats.snapshot()
        assertEquals(3, snap.paragraphCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.impossibleCount)
        assertEquals(1, snap.orphanCount)
        assertEquals(1, snap.tinyParaCount)
        assertEquals(1, snap.widowCount)
        assertEquals(1, snap.cannotPullCount)
        assertEquals(1, snap.movedCount)
        assertEquals(1, snap.splitCount)
        assertEquals(1, snap.relaxedCount)
        assertEquals(1, snap.movedParagraphCount)
        assertEquals(1, snap.splitParagraphCount)
        assertEquals(8f, snap.averageMovedLines, 0.001f)
    }

    @Test
    fun `空样本统计记零不拿空除`() {
        val snap = OrphanStats().snapshot()
        assertEquals(0, snap.paragraphCount)
        assertEquals(0, snap.movedParagraphCount)
        assertEquals(0f, snap.averageMovedLines, 0.001f)
    }
}
