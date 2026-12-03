package io.legado.app.core.text.layout.range

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选区跨行跨列几何与区间合并单测（纯 JVM，只用 org.junit）。
 *
 * 夹具：章 0 内若干行，每行字数由 [lineLengths] 回灌；行号越界返回 -1 表示行不存在。
 * 每条用例标注改坏哪条生产规则会让它红。
 */
class RangeGeometryTest {

    private fun anchor(chapter: Int, line: Int, offset: Int) = Anchor(chapter, line, offset)

    /** 按行号回灌行长；越界行返 -1（行不存在）。 */
    private fun lineLengths(vararg lengths: Int): (Int, Int) -> Int =
        { _, line -> lengths.getOrElse(line) { -1 } }

    /** ① 任一坐标为负判 invalid；三段皆非负才是有效锚点。 */
    @Test
    fun `negative coordinate marks anchor invalid`() {
        // 改坏：invalid 判定漏某一段，或负坐标仍参与比较 → 本用例红。
        assertTrue(Anchor(-1, 0, 0).invalid)
        assertTrue(Anchor(0, -1, 0).invalid)
        assertTrue(Anchor(0, 0, -1).invalid)
        assertFalse(Anchor(0, 0, 0).invalid)
    }

    /** ② 三段字典序比较与 equal 判定：章 → 行 → 偏移逐级决胜。 */
    @Test
    fun `three segment lexicographic order and equal`() {
        // 改坏：比较只比偏移，或行 / 章层级颠倒 → 本用例红。
        val a = anchor(0, 1, 2)
        val b = anchor(0, 1, 3)
        val c = anchor(0, 2, 0)
        val d = anchor(1, 0, 0)

        assertTrue(a.before(b))
        assertTrue(b.after(a))
        assertTrue(b.before(c))
        assertTrue(c.before(d))
        assertTrue(a.equal(a))
        assertFalse(a.equal(b))
        assertEquals(0, a.compareTo(anchor(0, 1, 2)))
    }

    /** ③ start 晚于 end 自动交换并标 reversed；交换后两端内容不丢。 */
    @Test
    fun `reversed endpoints auto swap and flag`() {
        // 改坏：颠倒不换位，或换位丢端 → 本用例红。
        val lo = anchor(0, 0, 1)
        val hi = anchor(0, 0, 5)
        val r = Range.of(hi, lo)
        assertTrue(r.reversed)
        assertEquals(lo, r.start)
        assertEquals(hi, r.end)
    }

    /** ④ start == end 标 collapsed（点选，长度 0）。 */
    @Test
    fun `equal endpoints mark collapsed`() {
        // 改坏：重合区间未标 collapsed，或误标 reversed → 本用例红。
        val p = anchor(0, 0, 3)
        val r = Range.of(p, p)
        assertTrue(r.collapsed)
        assertFalse(r.reversed)
        assertTrue(r.start.equal(r.end))
    }

    /** ⑤ 输出恒 start ≤ end；invalid 区间不抛断言、不交换。 */
    @Test
    fun `output always start before or equal end`() {
        // 改坏：归一化后仍 start > end，或 invalid 区间误入序断言 → 本用例红。
        val ordered = Range.of(anchor(0, 0, 2), anchor(0, 0, 7))
        assertTrue(ordered.start.before(ordered.end) || ordered.start.equal(ordered.end))

        val swapped = Range.of(anchor(0, 0, 7), anchor(0, 0, 2))
        assertTrue(swapped.start.before(swapped.end))

        val bad = Range.of(anchor(-1, 0, 0), anchor(0, 0, 2))
        assertTrue(bad.invalid)
    }

    /** ⑥ 逐行片段不重叠：跨行拆三片，行号与起止偏移按序归位，列号随列行数折算。 */
    @Test
    fun `line fragments split without overlap`() {
        // 改坏：两片挤进同一行，或片段顺序颠倒 → 不重叠自检 / 本用例红。
        val rng = Range.of(anchor(0, 0, 2), anchor(0, 2, 4))
        val frags = Lines.lines(rng, linesPerColumn = 2, lineLengths(10, 10, 10))

        assertEquals(3, frags.size)
        assertEquals(0, frags[0].lineIndex)
        assertEquals(2, frags[0].from)
        assertEquals(10, frags[0].to)
        assertEquals(1, frags[1].lineIndex)
        assertEquals(0, frags[1].from)
        assertEquals(10, frags[1].to)
        assertEquals(2, frags[2].lineIndex)
        assertEquals(0, frags[2].from)
        assertEquals(4, frags[2].to)

        // 每列两行：行 0、1 属列 0，行 2 属列 1。
        assertEquals(0, frags[0].columnIndex)
        assertEquals(0, frags[1].columnIndex)
        assertEquals(1, frags[2].columnIndex)

        for (i in 1 until frags.size) {
            assertTrue(frags[i - 1].lineIndex < frags[i].lineIndex)
        }
    }

    /** ⑦ 末片段 to 超行末标 overEnd 并钳到行末，不越界读下一行。 */
    @Test
    fun `over end clamps to line end and flags`() {
        // 改坏：越界不钳制，或钳了不置 overEnd → 本用例红。
        val stats = RangeStats()
        val sameLine = Range.of(anchor(0, 0, 1), anchor(0, 0, 9))
        val frags = Lines.lines(sameLine, linesPerColumn = 1, lineLengths(5), stats)

        assertEquals(1, frags.size)
        assertTrue(frags[0].overEnd)
        assertEquals(5, frags[0].to)
        assertEquals(1, frags[0].from)
        assertEquals(1, stats.snapshot().overEnd)

        val crossLine = Range.of(anchor(0, 0, 2), anchor(0, 1, 9))
        val tail = Lines.lines(crossLine, linesPerColumn = 1, lineLengths(10, 5))
        assertEquals(2, tail.size)
        assertTrue(tail[1].overEnd)
        assertEquals(5, tail[1].to)
    }

    /** ⑧ 相邻相接与互相交叠都合并标 merged；并集取最左起点、最右终点。 */
    @Test
    fun `adjacent and overlapping ranges merge and flag`() {
        // 改坏：相邻不并 / 交叠不并，或并入不记 merged → 本用例红。
        val adjacent = listOf(
            Range.of(anchor(0, 0, 0), anchor(0, 0, 2)),
            Range.of(anchor(0, 0, 3), anchor(0, 0, 5)),
        )
        val adjStats = RangeStats()
        val adjOut = Merge.merge(adjacent, stats = adjStats)
        assertEquals(1, adjOut.size)
        assertEquals(1, adjStats.snapshot().merged)
        assertEquals(0, adjOut[0].start.charOffset)
        assertEquals(5, adjOut[0].end.charOffset)

        val overlapping = listOf(
            Range.of(anchor(0, 0, 1), anchor(0, 0, 4)),
            Range.of(anchor(0, 0, 3), anchor(0, 0, 6)),
        )
        val ovStats = RangeStats()
        val ovOut = Merge.merge(overlapping, stats = ovStats)
        assertEquals(1, ovOut.size)
        assertEquals(1, ovStats.snapshot().merged)
        assertEquals(1, ovOut[0].start.charOffset)
        assertEquals(6, ovOut[0].end.charOffset)
    }

    /** ⑨ 重复区间去重标 duplicate；只保留首条。 */
    @Test
    fun `duplicate ranges dedupe and flag`() {
        // 改坏：重复区间保留两条，或去重不记 duplicate → 本用例红。
        val first = Range.of(anchor(0, 0, 1), anchor(0, 0, 6))
        val dup = Range.of(anchor(0, 0, 1), anchor(0, 0, 6))
        val stats = RangeStats()
        val out = Merge.merge(listOf(first, dup), stats = stats)

        assertEquals(1, out.size)
        assertEquals(1, stats.snapshot().duplicate)
    }

    /** ⑩ 空输入标 empty 返空表；超上限标 overCap 但仍合并完不截断。 */
    @Test
    fun `empty input flags empty and over cap still merges all`() {
        // 改坏：空表不标 empty；超限截断输入 → 本用例红。
        val emptyStats = RangeStats()
        val emptyOut = Merge.merge(emptyList(), stats = emptyStats)
        assertTrue(emptyOut.isEmpty())
        assertEquals(1, emptyStats.snapshot().empty)

        val threeDisjoint = listOf(
            Range.of(anchor(0, 0, 0), anchor(0, 0, 2)),
            Range.of(anchor(0, 1, 0), anchor(0, 1, 2)),
            Range.of(anchor(0, 2, 0), anchor(0, 2, 2)),
        )
        val capStats = RangeStats()
        val capOut = Merge.merge(threeDisjoint, cap = 2, stats = capStats)
        assertEquals(1, capStats.snapshot().overCap)
        assertEquals(3, capOut.size) // 超限不截断：三条全部进合并结果
    }

    /** ⑪ 统计口径与输入一致：各类留痕次数、总字数、平均与最长长度逐项对账。 */
    @Test
    fun `stats snapshot agrees with input`() {
        // 改坏：计数漏记 / 重复记，或长度口径与回灌不符 → 本用例红。
        val inputs = listOf(
            Range.of(anchor(0, 0, 6), anchor(0, 0, 1)), // reversed，归一化为 [1,6)
            Range.of(anchor(0, 2, 0), anchor(0, 2, 0)), // collapsed 点选
            Range.of(anchor(-1, 0, 0), anchor(0, 0, 2)), // invalid
            Range.of(anchor(0, 0, 2), anchor(0, 0, 4)), // 与首条交叠，并入
            Range.of(anchor(0, 0, 1), anchor(0, 0, 6)), // 首条重复
            Range.of(anchor(0, 1, 0), anchor(0, 1, 3)), // 不相交，独立成条
        )
        val stats = RangeStats()
        val out = Merge.merge(inputs, stats = stats)
        val snap = stats.snapshot()

        assertEquals(6, snap.inputRanges)
        assertEquals(3, snap.mergedRanges)
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.reversed)
        assertEquals(1, snap.collapsed)
        assertEquals(1, snap.merged)
        assertEquals(1, snap.duplicate)

        // 长度按合并后三条回灌：5 + 3 + 0（点选零长不计）。
        out.forEach { r ->
            stats.recordRangeLength(r.end.charOffset - r.start.charOffset)
        }
        val lenSnap = stats.snapshot()
        assertEquals(8, lenSnap.totalChars)
        assertEquals(5, lenSnap.maxLength)
        assertEquals(8.0 / 3.0, lenSnap.avgLength, 1e-9)
    }
}
