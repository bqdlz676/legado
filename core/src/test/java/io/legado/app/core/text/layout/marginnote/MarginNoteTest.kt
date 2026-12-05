package io.legado.app.core.text.layout.marginnote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 眉批边注：页边几何、锚定、缩字、溢出裁决与统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：坏边判 none、窄边判单字列、行号钳首末、gap 负值钳 0、坏行不锚定、
 * 低于可读阈 tooSmall、每行字数 <1 invalid、缩放比越界钳制、放得下 fits、
 * 截断 keptHead / 移脚注 moved / 都放不下 dropped 返空、统计与输入一致。
 * 夹具可读阈 12px、批注原始字号 20px。
 */
class MarginNoteTest {

    private val floor = 12f
    private val charSize = 20f

    private fun box(marginPx: Float, charSizePx: Float = charSize, minReadablePx: Float = floor) =
        MarginBox.of(marginPx, minReadablePx, charSizePx, vertical = false)

    private fun note(
        id: String,
        text: String,
        targetLine: Int = 0,
        availableLines: Int = 2,
        footnoteChars: Int = 40,
    ) = MarginNote(id, text, targetLine, availableLines, footnoteChars)

    private fun lines(vararg baseline: Float, height: Float = 20f) =
        baseline.map { BodyLine(baselineY = it, lineHeight = height) }

    @Test
    fun `① marginPx 不大于 0 判 invalid 返 none；字号不大于 0 同样 invalid`() {
        val badWidth = box(marginPx = -4f)
        assertEquals(MarginBox.Status.NONE, badWidth.status)
        assertFalse(badWidth.isValid)
        assertFalse(badWidth.canHoldSingleColumn)

        val badSize = box(marginPx = 60f, charSizePx = 0f)
        assertEquals(MarginBox.Status.NONE, badSize.status)
        assertFalse(badSize.isValid)
    }

    @Test
    fun `② 边宽过窄标 narrow 并判单字列能否放`() {
        // 18px：在可读阈 12 之上、可注入最小边宽 24 之下 → narrow，单字列可放。
        val narrow = box(marginPx = 18f)
        assertEquals(MarginBox.Status.NARROW, narrow.status)
        assertTrue(narrow.canHoldSingleColumn)

        // 8px：连一个可读字宽都不够 → narrow，单字列也放不了。
        val tooNarrow = box(marginPx = 8f)
        assertEquals(MarginBox.Status.NARROW, tooNarrow.status)
        assertFalse(tooNarrow.canHoldSingleColumn)

        val ok = box(marginPx = 60f)
        assertEquals(MarginBox.Status.OK, ok.status)
    }

    @Test
    fun `③ 行号越界钳到首行末行并标 clamped`() {
        val body = lines(10f, 30f, 50f)

        val first = Anchor.anchor(note("a", "批注", targetLine = -1), body, gap = 0f)
        assertEquals(0, first.lineIndex)
        assertEquals(AnchorStatus.CLAMPED, first.status)
        assertEquals(10f, first.baselineY, 0.001f)

        val last = Anchor.anchor(note("b", "批注", targetLine = 9), body, gap = 0f)
        assertEquals(2, last.lineIndex)
        assertEquals(AnchorStatus.CLAMPED, last.status)
        assertEquals(50f, last.baselineY, 0.001f)
    }

    @Test
    fun `④ gap 负值钳到 0 并标 clamped`() {
        val body = lines(30f)

        val result = Anchor.anchor(note("a", "批注"), body, gap = -5f)

        assertEquals(0f, result.gap, 0.001f)
        assertEquals(AnchorStatus.CLAMPED, result.status)
        assertEquals(30f, result.baselineY, 0.001f)
    }

    @Test
    fun `⑤ 锚点行高不大于 0 标 unanchored 回退不锚定`() {
        val body = lines(30f, height = 0f)

        val result = Anchor.anchor(note("a", "批注"), body, gap = 0f)

        assertEquals(AnchorStatus.UNANCHORED, result.status)
        assertEquals(-1, result.lineIndex)
        assertEquals(0f, result.baselineY, 0.001f)
    }

    @Test
    fun `⑥ 缩后字号低于可读阈标 tooSmall 不再缩`() {
        // 10 字压 1 行、边宽 60px：每字仅 6px，低于可读阈 12px → tooSmall。
        val result = Shrink.shrink(note("a", "一二三四五六七八九十", availableLines = 1), box(marginPx = 60f))

        assertEquals(ShrinkStatus.TOO_SMALL, result.status)
        assertTrue(result.clamped)
        assertTrue(result.charsPerLine >= 1)
        // 钳到下限：实际字号不低于可读阈。
        assertTrue(result.shrunkSizePx >= floor)
    }

    @Test
    fun `⑦ 每行字数小于 1 判 invalid`() {
        // 5px：缩到可读阈 12px 后一行仍容不下一字。
        val result = Shrink.shrink(note("a", "短批"), box(marginPx = 5f))

        assertEquals(ShrinkStatus.INVALID, result.status)
        assertEquals(0, result.charsPerLine)
    }

    @Test
    fun `⑧ 缩放比越下限钳制标 clamped`() {
        val result = Shrink.shrink(note("a", "一二三四五六七八九十", availableLines = 1), box(marginPx = 60f))

        assertTrue(result.clamped)
        assertTrue(result.ratio in 0f..1f)
        // 钳到下限：缩后字号不低于可读阈。
        assertTrue(result.shrunkSizePx >= floor)

        // 6 字排 2 行、边宽 60px：每行 3 字、每字 20px 恰为原字号，不越界不钳制。
        val normal = Shrink.shrink(note("a", "六字批注示例", availableLines = 2), box(marginPx = 60f))
        assertFalse(normal.clamped)
        assertEquals(1f, normal.ratio, 0.001f)
    }

    @Test
    fun `⑨ 放得下标 fits 注文完整`() {
        val result = Overflow.overflow(
            note = note("a", "六字批注示例", availableLines = 2),
            box = box(marginPx = 60f),
            mode = OverflowMode.TRUNCATE,
        )

        assertEquals(Placement.FITS, result.placement)
        assertEquals("六字批注示例", result.output)
        assertFalse(result.reflowed)
    }

    @Test
    fun `⑩ 截断保首行完整 keptHead；移脚注 moved；都放不下 dropped 返空`() {
        // 边宽 60px、压到可读阈每行 5 字；注文 12 字、侧边只留 1 行 → 截断。
        val truncated = Overflow.overflow(
            note = note("a", "训诂名物地理音注异文考释", availableLines = 1),
            box = box(marginPx = 60f),
            mode = OverflowMode.TRUNCATE,
        )
        assertEquals(Placement.KEPT_HEAD, truncated.placement)
        assertTrue(truncated.output.startsWith("训诂名物地"))
        assertTrue(truncated.output.endsWith(Overflow.ELLIPSIS))

        // 请求脚注策略：整条移走，注文原样。
        val moved = Overflow.overflow(
            note = note("b", "整条移入脚注区的批注", footnoteChars = 40),
            box = box(marginPx = 60f),
            mode = OverflowMode.FOOTNOTE,
        )
        assertEquals(Placement.MOVED, moved.placement)
        assertEquals("整条移入脚注区的批注", moved.output)

        // 脚注容量也不够：丢弃，返回空串，不留半截。
        val dropped = Overflow.overflow(
            note = note("c", "两边都接不住的长批注", footnoteChars = 0),
            box = box(marginPx = 60f),
            mode = OverflowMode.FOOTNOTE,
        )
        assertEquals(Placement.DROPPED, dropped.placement)
        assertTrue(dropped.output.isEmpty())
    }

    @Test
    fun `⑪ 统计与输入落位降级标记一致`() {
        val outcomes = listOf(
            MarginOutcome(false, false, false, false, false, Placement.FITS, 1f, 3),
            MarginOutcome(false, false, false, false, false, Placement.FITS, 0.8f, 3),
            MarginOutcome(false, true, true, false, false, Placement.KEPT_HEAD, 1f, 3),
            MarginOutcome(false, false, false, true, false, Placement.MOVED, 1f, 0),
            MarginOutcome(true, false, false, false, true, Placement.DROPPED, 0.6f, 0),
        )
        val stats = MarginStats.of(outcomes)

        assertEquals(5, stats.noteCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.narrowCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.unanchoredCount)
        assertEquals(1, stats.tooSmallCount)
        assertEquals(2, stats.fitsCount)
        assertEquals(1, stats.keptHeadCount)
        assertEquals(1, stats.movedCount)
        assertEquals(1, stats.droppedCount)
        // 降级 = tooSmall + moved + dropped。
        assertEquals(3, stats.degradedCount)
        assertEquals((1.0 + 0.8 + 1.0 + 1.0 + 0.6) / 5.0, stats.avgRatio, 0.001)
        assertEquals((3 + 3 + 3 + 0 + 0) / 5.0, stats.avgCharsPerLine, 0.001)
    }

    @Test
    fun `⑫ 空批注集合统计全零`() {
        assertEquals(MarginStats.Empty, MarginStats.of(emptyList()))
    }
}
