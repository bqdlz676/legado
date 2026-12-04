package io.legado.app.core.text.layout.numbering2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 编号核对单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑧缺号标 gap 并给缺号；⑨重复号标 duplicate 给两处位置；
 * ⑩章内乱序标 outOfOrder、悬空引用标 danglingRef、全通过标 clean。
 */
class AuditTest {

    private fun entry(slot: Int, kind: Kind, chapter: Int, number: Int) = AssignedEntry(
        slot = slot,
        kind = kind,
        chapter = chapter,
        number = number,
        label = "",
        schemeTag = "perChapter",
        invalid = false,
        assumed = false,
        orphanChapter = false,
        overCap = false,
    )

    @Test
    fun `缺号标 gap 并给出缺失的号`() {
        val entries = listOf(
            entry(0, Kind.FIGURE, 1, 1),
            entry(1, Kind.FIGURE, 1, 3),
        )

        val report = NumberingAudit.audit(entries, emptyList())

        assertEquals(1, report.gaps.size)
        assertEquals(listOf(2), report.gaps.single().missing)
        assertFalse(report.clean)
    }

    @Test
    fun `重复号标 duplicate 给两处位置`() {
        val entries = listOf(
            entry(0, Kind.TABLE, 1, 2),
            entry(1, Kind.TABLE, 1, 2),
        )

        val report = NumberingAudit.audit(entries, emptyList())

        assertEquals(1, report.duplicates.size)
        val duplicate = report.duplicates.single()
        assertEquals(Kind.TABLE, duplicate.kind)
        assertEquals(2, duplicate.number)
        assertEquals(listOf(0, 1), duplicate.positions)
    }

    @Test
    fun `章内编号乱序标 outOfOrder`() {
        val entries = listOf(
            entry(0, Kind.FIGURE, 1, 1),
            entry(1, Kind.FIGURE, 1, 3),
            entry(2, Kind.FIGURE, 1, 2),
        )

        val report = NumberingAudit.audit(entries, emptyList())

        assertEquals(1, report.outOfOrder.size)
        val outOfOrder = report.outOfOrder.single()
        assertEquals(3, outOfOrder.previous)
        assertEquals(2, outOfOrder.actual)
        assertEquals(2, outOfOrder.slot)
    }

    @Test
    fun `正文引用找不到编号标 danglingRef`() {
        val entries = listOf(entry(0, Kind.FIGURE, 1, 1))
        val refs = listOf(Ref(Kind.TABLE, 1, 9))

        val report = NumberingAudit.audit(entries, refs)

        assertEquals(1, report.danglingRefs.size)
        val dangling = report.danglingRefs.single()
        assertEquals(Kind.TABLE, dangling.kind)
        assertEquals(1, dangling.chapter)
        assertEquals(9, dangling.number)
    }

    @Test
    fun `全部通过标 clean`() {
        val entries = listOf(
            entry(0, Kind.FIGURE, 1, 1),
            entry(1, Kind.FIGURE, 1, 2),
            entry(2, Kind.NOTE, 1, 1),
        )
        val refs = listOf(Ref(Kind.FIGURE, 1, 1))

        val report = NumberingAudit.audit(entries, refs)

        assertTrue(report.clean)
        assertTrue(report.gaps.isEmpty())
        assertTrue(report.duplicates.isEmpty())
        assertTrue(report.outOfOrder.isEmpty())
        assertTrue(report.danglingRefs.isEmpty())
    }
}
