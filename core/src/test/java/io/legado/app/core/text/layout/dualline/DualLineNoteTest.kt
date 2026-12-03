package io.legado.app.core.text.layout.dualline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 双行小注列宽 / 行高联动与单双切换内核单测（纯 JVM，只用 org.junit 与 kotlin 标准库）。
 *
 * 断言回源生产件 KDoc 口径：任一尺寸 ≤0 判 invalid 回落默认；注字号超上限钳制标 tooBig；
 * 容注行数恒 ≥1、为 0 抬 1 标 raised；列数非法回落 1；空注标 empty；切块还原逐字等于原文；
 * 两列高差超一行重切标 uneven；短注标 single 不撑双列；溢出续行标 continued 且去标记可还原；
 * 注高超正文行高判 overHeight 并给需增行数；统计与输入逐条对账。
 */
class DualLineNoteTest {

    /** 夹具：正文 16px、小注 8px、正文行高 28px、注间距 4px；每行正文容 2 行小字、单列每行 2 字。 */
    private val cell: NoteCell = NoteCell(
        bodyCharPx = 16f,
        noteCharPx = 8f,
        bodyLineHeightPx = 28f,
        noteGapPx = 4f,
    )

    // ① 任一尺寸 ≤0 判 invalid 回落默认：正文宽 0 与负注字号两条，生效几何取默认、不产零字号。
    @Test
    fun `nonPositiveSize flagged invalid and falls back to defaults`() {
        val zeroBody = NoteCell(0f, 8f, 28f, 4f)
        assertTrue(zeroBody.invalid)
        assertEquals(NoteCell.DEFAULT_BODY_CHAR_PX, zeroBody.effectiveBodyCharPx, 1e-6f)
        assertEquals(NoteCell.DEFAULT_NOTE_CHAR_PX, zeroBody.effectiveNoteCharPx, 1e-6f)
        assertEquals(NoteCell.DEFAULT_LINES_PER_BODY_LINE, zeroBody.linesPerBodyLine)
        assertFalse(zeroBody.tooBig)
        assertFalse(zeroBody.raised)

        val negativeNote = NoteCell(16f, -2f, 28f, 4f)
        assertTrue(negativeNote.invalid)
        assertEquals(NoteCell.DEFAULT_BODY_LINE_HEIGHT_PX, negativeNote.effectiveBodyLineHeightPx, 1e-6f)
    }

    // ② 注字号超上限钳制标 tooBig：正文 16、上限比 0.75 → 上限 12；注字号 14 钳到 12。
    @Test
    fun `noteCharOverRatio clamped and flagged tooBig`() {
        val over = NoteCell(bodyCharPx = 16f, noteCharPx = 14f, bodyLineHeightPx = 28f, noteGapPx = 4f)
        assertTrue(over.tooBig)
        assertEquals(12f, over.effectiveNoteCharPx, 1e-6f)
        assertFalse(over.invalid)

        val within = NoteCell(bodyCharPx = 16f, noteCharPx = 12f, bodyLineHeightPx = 28f, noteGapPx = 4f)
        assertFalse(within.tooBig)
        assertEquals(12f, within.effectiveNoteCharPx, 1e-6f)
    }

    // ③ linesPerBodyLine ≥1：正常 2 行；正文行高 10、注行高 14 算得 0，抬到 1 标 raised。
    @Test
    fun `linesPerBodyLine never zero and raised when floored to zero`() {
        assertEquals(2, cell.linesPerBodyLine)

        val lineHeight = 10f
        val cramped = NoteCell(bodyCharPx = 16f, noteCharPx = 12f, bodyLineHeightPx = lineHeight, noteGapPx = 2f)
        assertTrue(cramped.raised)
        assertEquals(1, cramped.linesPerBodyLine)
    }

    // ④ columns 非法回落 1：3 与 0 都判 invalid，生效列数 1，右列为空。
    @Test
    fun `invalidColumns fall back to single`() {
        val three = DualSplit.split("甲乙丙丁", cell, columns = 3)
        assertTrue(three.invalid)
        assertEquals(1, three.columns)
        assertTrue(three.right.isEmpty())

        val zero = DualSplit.split("甲乙丙丁", cell, columns = 0)
        assertTrue(zero.invalid)
        assertEquals(1, zero.columns)
    }

    // ⑤ 空注文标 empty：空串与纯空白都不产行、不产列。
    @Test
    fun `blankNote flagged empty`() {
        val blank = DualSplit.split("   ", cell, columns = 2)
        assertTrue(blank.empty)
        assertTrue(blank.rows.isEmpty())
        assertTrue(blank.left.isEmpty())
        assertTrue(blank.right.isEmpty())

        val flow = DualFlow.flow("", cell, bodyLines = 2)
        assertTrue(flow.empty)
        assertTrue(flow.segments.isEmpty())
    }

    // ⑥ 切块还原逐字等于原文：左右列按序拼回，与原文逐字一致；切点不落字中间。
    @Test
    fun `split restores verbatim by character boundary`() {
        val note = "关关雎鸠在河之洲"
        val result = DualSplit.split(note, cell, columns = 2, charsPerColumnLine = 3)
        assertFalse(result.empty)
        assertEquals(note, result.restored())
        assertEquals(note, result.rows.joinToString(""))
    }

    // ⑦ 两列高差超一行时重切使差 ≤1 行标 uneven：8 行、左列自然排 2 行右列 6 行，重切 4/4。
    @Test
    fun `unevenColumns rebalanced to withinOneRow`() {
        val note = "关关雎鸠在河之洲"
        val result = DualSplit.split(note, cell, columns = 2, charsPerColumnLine = 1)
        assertTrue(result.uneven)
        assertEquals(4, result.left.size)
        assertEquals(4, result.right.size)
        assertTrue(abs(result.left.size - result.right.size) <= 1)
        assertEquals(note, result.restored())
    }

    // ⑧ 短注标 single 不撑双列：2 字注折 1 行，占一列；右列空、不产双列块。
    @Test
    fun `shortNote flagged single without emptySecondColumn`() {
        val flow = DualFlow.flow("短注", cell, bodyLines = 2)
        assertTrue(flow.single)
        assertFalse(flow.continued)
        assertEquals(1, flow.segments.size)

        val split = DualSplit.split("短注", cell, columns = 2)
        assertFalse(split.twoColumn)
        assertTrue(split.right.isEmpty())
    }

    // ⑨ 溢出续到下一正文行标 continued：6 字折 3 行，首段 2 行、次段 1 行带标记；去标记逐字还原。
    @Test
    fun `overflow continued with marker and restorable`() {
        val note = "蒹葭苍苍白露"
        val flow = DualFlow.flow(note, cell, bodyLines = 2)
        assertTrue(flow.continued)
        assertFalse(flow.single)
        assertEquals(2, flow.segments.size)
        assertEquals(1, flow.overflowFromLine)

        val continued = flow.segments[1]
        assertTrue(continued.continued)
        assertTrue(continued.rows.first().startsWith(DualFlow.DEFAULT_CONTINUATION_MARKER))
        assertEquals(note, flow.restored())
    }

    // ⑩ 注高超占用正文行高判 overHeight 并给需增行数；恰好相等标 exact；输入 ≤0 判 invalid。
    @Test
    fun `heightFit flags overHeight exact and invalid`() {
        val over = DualHeightFit.fit(cell, bodyTextPx = 28f, noteTextPx = 40f)
        assertTrue(over.overHeight)
        assertFalse(over.exact)
        assertEquals(1, over.rowsToAdd)

        val exact = DualHeightFit.fit(cell, bodyTextPx = 28f, noteTextPx = 28f)
        assertTrue(exact.exact)
        assertFalse(exact.overHeight)
        assertEquals(0, exact.rowsToAdd)

        val spare = DualHeightFit.fit(cell, bodyTextPx = 40f, noteTextPx = 28f)
        assertFalse(spare.overHeight)
        assertFalse(spare.exact)

        val bad = DualHeightFit.fit(cell, bodyTextPx = 0f, noteTextPx = 10f)
        assertTrue(bad.invalid)
        assertEquals(0, bad.rowsToAdd)
    }

    // ⑪ 统计与输入一致：4 注条、无效 2、tooBig 1、raised 1、empty 1、uneven 1、single 1、
    // 接续段 2、overHeight 1、exact 1、双列 2、溢出 2，均值按有效注格 5/3。
    @Test
    fun `stats match input batch`() {
        val cells = listOf(
            cell,
            NoteCell(16f, 14f, 28f, 4f),
            NoteCell(16f, 12f, 10f, 2f),
            NoteCell(0f, 8f, 28f, 4f),
        )
        val splits = listOf(
            DualSplit.split("关关雎鸠在河之洲", cell, columns = 2, charsPerColumnLine = 2),
            DualSplit.split("关关雎鸠在河之洲", cell, columns = 2, charsPerColumnLine = 1),
            DualSplit.split("", cell, columns = 2),
            DualSplit.split("甲乙丙丁", cell, columns = 3),
        )
        val flows = listOf(
            DualFlow.flow("关关雎鸠在河之洲", cell, bodyLines = 2),
            DualFlow.flow("蒹葭苍苍白露", cell, bodyLines = 2),
            DualFlow.flow("短注", cell, bodyLines = 2),
            DualFlow.flow("", cell, bodyLines = 2),
        )
        val fits = listOf(
            DualHeightFit.fit(cell, bodyTextPx = 28f, noteTextPx = 40f),
            DualHeightFit.fit(cell, bodyTextPx = 28f, noteTextPx = 28f),
            DualHeightFit.fit(cell, bodyTextPx = 40f, noteTextPx = 28f),
        )

        val stats = DualStats.summarize(cells, splits, flows, fits)
        assertEquals(4, stats.noteCount)
        assertEquals(2, stats.invalidCount)
        assertEquals(1, stats.tooBigCount)
        assertEquals(1, stats.raisedCount)
        assertEquals(1, stats.emptyCount)
        assertEquals(1, stats.unevenCount)
        assertEquals(1, stats.singleCount)
        assertEquals(2, stats.continuedCount)
        assertEquals(1, stats.overHeightCount)
        assertEquals(1, stats.exactCount)
        assertEquals(2, stats.twoColumnCount)
        assertEquals(2, stats.overflowCount)
        assertEquals(5f / 3f, stats.avgNoteLinesPerBodyLine, 1e-4f)
    }

    // 附：空输入统计全零、均值记 0，不抛空指针。
    @Test
    fun `emptyInput yields zeroStats`() {
        val stats = DualStats.summarize(emptyList(), emptyList(), emptyList(), emptyList())
        assertEquals(DualStats.Empty, stats)
        assertEquals(0f, stats.avgNoteLinesPerBodyLine, 1e-6f)
    }
}
