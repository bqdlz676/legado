package io.legado.app.core.text.layout.sidenote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页边槽位分配单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ⑦–⑩a：按锚行升序稳定排且同锚多条纵向顺延、同侧槽位纵向不交叠、溢出标 spill 且
 * 保留、单条超宽标 tooWide 记需求宽度；附锚行非法跳过留痕。夹具行高 20、页边可用宽 100。
 */
class SlotTest {

    private val lineHeight = 20f
    private val marginWidth = 100f

    private fun note(id: String, line: Int, side: NoteSide, width: Float, char: Int = 0) =
        Note.of(id, line, char, width, side.name, lineHeight)

    private fun plan(notes: List<Note>) =
        SideSlot.slots(notes, marginWidthPx = marginWidth, lineHeightPx = lineHeight)

    // ⑦ 按锚行升序稳定排；同锚行多条批注纵向顺延，后一条上沿接住前一条下沿。
    @Test
    fun `sorted by anchor line stably and same anchor notes stack vertically`() {
        val notes = listOf(
            note("c", 2, NoteSide.LEFT, 40f),
            note("a", 0, NoteSide.LEFT, 40f),
            note("b", 0, NoteSide.LEFT, 40f),
            note("d", 1, NoteSide.RIGHT, 40f),
        )
        val slots = plan(notes).slots

        assertEquals(listOf("a", "b", "d", "c"), slots.map { it.noteId })
        val a = slots.first { it.noteId == "a" }
        val b = slots.first { it.noteId == "b" }
        assertEquals(a.bottomPx, b.topPx, 1e-6f)
        assertEquals(40f, a.heightPx, 1e-6f)
    }

    // ⑧ 同侧槽位纵向区间两两不交叠；左右两侧各自独立计游标。
    @Test
    fun `same side slots do not overlap vertically`() {
        val notes = listOf(
            note("a", 0, NoteSide.LEFT, 40f),
            note("b", 0, NoteSide.LEFT, 40f),
            note("c", 1, NoteSide.LEFT, 40f),
            note("d", 2, NoteSide.RIGHT, 40f),
            note("e", 3, NoteSide.RIGHT, 40f),
        )
        val slots = plan(notes).slots

        for (side in NoteSide.entries) {
            val sameSide = slots.filter { it.side == side }.sortedBy { it.topPx }
            for (index in 1 until sameSide.size) {
                val prev = sameSide[index - 1]
                val cur = sameSide[index]
                assertTrue(
                    "同侧 ${side} 交叠：${prev.noteId} 与 ${cur.noteId}",
                    prev.bottomPx <= cur.topPx + 1e-6f,
                )
            }
        }
    }

    // ⑨ 被顺延挤离锚行的批注标 spill 且保留在槽位里，不直接丢；锚行非法者跳过并留痕。
    @Test
    fun `spill slots are flagged and retained and invalid anchor notes are skipped`() {
        val notes = listOf(
            note("a", 0, NoteSide.LEFT, 40f),
            note("b", 0, NoteSide.LEFT, 40f),
            note("bad", -1, NoteSide.LEFT, 40f),
        )
        val plan = plan(notes)

        assertEquals(listOf("a", "b"), plan.slots.map { it.noteId })
        val b = plan.slots.first { it.noteId == "b" }
        assertTrue(b.spill)
        assertEquals(listOf("bad"), plan.skippedInvalid.map { it.noteId })
        assertTrue(plan.skippedInvalid.all { it.anchorLine < 0 })
    }

    // ⑩a 单条需求宽超页边可用宽标 tooWide，需求宽度原样记入 demandWidthPx 交上层处置。
    @Test
    fun `oversized note flagged tooWide with demand width retained`() {
        val notes = listOf(
            note("thin", 0, NoteSide.LEFT, 80f),
            note("wide", 1, NoteSide.LEFT, 150f),
        )
        val slots = plan(notes).slots

        val thin = slots.first { it.noteId == "thin" }
        val wide = slots.first { it.noteId == "wide" }
        assertFalse(thin.tooWide)
        assertTrue(wide.tooWide)
        assertEquals(150f, wide.demandWidthPx, 1e-6f)
    }

    // 空入参返空计划：无槽位、无跳过，不抛空指针。
    @Test
    fun `empty input returns empty plan`() {
        val plan = plan(emptyList())
        assertTrue(plan.slots.isEmpty())
        assertTrue(plan.skippedInvalid.isEmpty())
    }
}
