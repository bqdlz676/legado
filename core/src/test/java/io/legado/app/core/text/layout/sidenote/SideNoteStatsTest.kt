package io.legado.app.core.text.layout.sidenote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页边批注统计快照单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ⑪：批注数、四方位数、八类标记次数、平均 / 最大槽高、总溢出高度、被顺延数
 * 与输入一致；附空序列回 Empty 全零。夹具行高 20、页宽 600、页边上限 100、页高 500。
 */
class SideNoteStatsTest {

    private val lineHeight = 20f

    private fun note(
        id: String,
        line: Int,
        sideRaw: String,
        width: Float,
        char: Int = 0,
    ) = Note.of(id, line, char, width, sideRaw, lineHeight)

    @Test
    fun `stats match input notes slots and overflow`() {
        val notes = listOf(
            note("n1", 0, "LEFT", 40f),
            note("n2", 0, "RIGHT", 150f),
            note("n3", 1, "???", 40f),
            note("n4", -1, "LEFT", 40f),
            note("n5", 2, "INNER", 40f, char = -3),
            note("n6", 3, "LEFT", 0f),
        )
        val margin = Margin.margin(pageW = 600f, bodyInsetPx = 20f, maxMarginPx = 100f)
        val plan = SideSlot.slots(notes, marginWidthPx = margin.widthPx, lineHeightPx = lineHeight)
        val overflow = OverflowResult.overflow(plan.slots, pageH = 500f)
        val stats = SideNoteStats.of(notes, margin, plan, overflow)

        assertEquals(6, stats.noteCount)
        assertEquals(3, stats.leftCount)
        assertEquals(1, stats.rightCount)
        assertEquals(1, stats.innerCount)
        assertEquals(1, stats.outerCount)

        assertEquals(3, stats.invalidCount)
        assertEquals(2, stats.assumedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(0, stats.tooNarrowCount)
        assertEquals(0, stats.spillCount)
        assertEquals(1, stats.tooWideCount)
        assertEquals(1, stats.fitsCount)
        assertEquals(0, stats.heavyCount)

        // 落槽 5 条：高 40 / 150 / 40 / 40 / 40，均值 62，最大 150。
        assertEquals(5, plan.slots.size)
        assertEquals(62f, stats.averageSlotHeightPx, 1e-6f)
        assertEquals(150f, stats.maxSlotHeightPx, 1e-6f)
        assertEquals(0f, stats.totalOverflowHeightPx, 1e-6f)
        assertEquals(stats.spillCount, stats.displacedCount)
    }

    // 页边 tooNarrow 时计数记 1；空序列快照全零。
    @Test
    fun `too narrow margin recorded and empty snapshot is all zero`() {
        val narrow = Margin.margin(pageW = 100f, bodyInsetPx = 60f, maxMarginPx = 50f)
        val plan = SlotPlan.Empty
        val stats = SideNoteStats.of(emptyList(), narrow, plan, OverflowResult.Empty)

        assertEquals(1, stats.tooNarrowCount)
        assertEquals(0, stats.noteCount)
        assertEquals(0f, stats.averageSlotHeightPx, 1e-6f)
        assertEquals(0f, stats.maxSlotHeightPx, 1e-6f)

        assertTrue(SideNoteStats.Empty.noteCount == 0)
        assertTrue(SideNoteStats.Empty.averageSlotHeightPx == 0f)
    }
}
