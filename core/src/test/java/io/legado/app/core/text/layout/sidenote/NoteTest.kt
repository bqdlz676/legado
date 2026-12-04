package io.legado.app.core.text.layout.sidenote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批注规格钳制单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ①–④：未知方位归 OUTER 标 assumed、锚行 <0 判 invalid 跳过、锚字 <0 钳 0 标
 * clamped、需求尺寸 ≤0 回落两行高；附合法规格原样生效。
 */
class NoteTest {

    private val lineHeight = 20f

    // ① 未知 side：判 invalid 归 OUTER 标 assumed；四个已知方位忽略大小写认位。
    @Test
    fun `unknown side judges invalid and falls back to outer with assumed`() {
        val unknown = Note.of("n1", 2, 0, 40f, "SIDEBAR", lineHeight)
        assertTrue(unknown.invalid)
        assertTrue(unknown.assumed)
        assertFalse(unknown.clamped)
        assertEquals(NoteSide.OUTER, unknown.side)

        assertEquals(NoteSide.LEFT, Note.of("n2", 2, 0, 40f, "left", lineHeight).side)
        assertEquals(NoteSide.RIGHT, Note.of("n3", 2, 0, 40f, "RIGHT", lineHeightPx = lineHeight).side)
        assertEquals(NoteSide.INNER, Note.of("n4", 2, 0, 40f, "inner", lineHeight).side)
        assertEquals(NoteSide.OUTER, Note.of("n5", 2, 0, 40f, "Outer", lineHeight).side)
    }

    // ② anchorLine <0：判 invalid，锚行原值保留；槽位层据此跳过，不许乱放。
    @Test
    fun `negative anchor line judges invalid and is kept for skipping`() {
        val note = Note.of("n2", -1, 0, 40f, "LEFT", lineHeight)
        assertTrue(note.invalid)
        assertEquals(-1, note.anchorLine)
        assertFalse(note.assumed)
    }

    // ③ anchorChar <0：钳 0 标 clamped；字位非法不牵连锚行与尺寸判定。
    @Test
    fun `negative anchor char clamps to zero with clamped`() {
        val note = Note.of("n3", 1, -5, 40f, "LEFT", lineHeight)
        assertTrue(note.clamped)
        assertEquals(0, note.anchorChar)
        assertFalse(note.invalid)
        assertFalse(note.assumed)
    }

    // ④ textLenPx ≤0：判 invalid 回落两行高标 assumed；行高基准坏时退回默认 24 的两行。
    @Test
    fun `nonpositive length falls back to two lines with assumed`() {
        val zero = Note.of("n4", 1, 0, 0f, "LEFT", lineHeight)
        assertTrue(zero.invalid)
        assertTrue(zero.assumed)
        assertEquals(2 * lineHeight, zero.textLenPx, 1e-6f)

        val negative = Note.of("n5", 1, 0, -8f, "RIGHT", lineHeightPx = lineHeight)
        assertTrue(negative.invalid)
        assertEquals(2 * lineHeight, negative.textLenPx, 1e-6f)

        val badLine = Note.of("n6", 1, 0, 0f, "LEFT", lineHeightPx = 0f)
        assertEquals(2 * Note.DEFAULT_LINE_HEIGHT_PX, badLine.textLenPx, 1e-6f)
    }

    // 合法规格原样生效，不标 invalid / assumed / clamped。
    @Test
    fun `valid note passes through`() {
        val note = Note.of("n7", 3, 7, 46f, "INNER", lineHeight)
        assertFalse(note.invalid)
        assertFalse(note.assumed)
        assertFalse(note.clamped)
        assertEquals(NoteSide.INNER, note.side)
        assertEquals(3, note.anchorLine)
        assertEquals(7, note.anchorChar)
        assertEquals(46f, note.textLenPx, 1e-6f)
    }
}
