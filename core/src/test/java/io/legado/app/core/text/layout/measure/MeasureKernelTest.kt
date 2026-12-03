package io.legado.app.core.text.layout.measure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排版度量自检内核单测：规格脏值判定、行距钳制与比值、横竖排区间、窄屏下调、区间回落、
 * 逐行裁决、空行 / 孤字特例、排序乘行数与 ratioOff 优先、统计复算逐类断言。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class MeasureKernelTest {

    private fun spec(charSize: Double = 16.0, lineGap: Double = 8.0, vertical: Boolean = false, shortSide: Double = 360.0) =
        MeasureSpec.of(charSize, lineGap, vertical, shortSide)

    /** ① 字号 ≤0 或屏幕短边 ≤0 判 invalid。 */
    @Test
    fun `invalid when char size or short side non positive`() {
        assertTrue(spec(charSize = 0.0).invalid)
        assertTrue(spec(charSize = -1.0).invalid)
        assertTrue(spec(shortSide = 0.0).invalid)
        assertTrue(spec(shortSide = -12.0).invalid)
        assertTrue(spec(charSize = Double.NaN).invalid)
        assertTrue(spec(shortSide = Double.POSITIVE_INFINITY).invalid)
        assertFalse(spec().invalid)
    }

    /** ② 行距负值钳 0 并标 clamped；非负行距原样不标。 */
    @Test
    fun `negative line gap clamps to zero and marks clamped`() {
        val negative = spec(lineGap = -4.0)
        assertTrue(negative.clamped)
        assertEquals(0.0, negative.effectiveLineGapPx, 0.0)

        val normal = spec(lineGap = 8.0)
        assertFalse(normal.clamped)
        assertEquals(8.0, normal.effectiveLineGapPx, 0.0)
    }

    /** ③ lineRatio = (字号 + 行距) / 字号；钳制后按 0 行距复算。 */
    @Test
    fun `line ratio computes from char size and gap`() {
        assertEquals(1.5, spec(charSize = 16.0, lineGap = 8.0).lineRatio, 1e-9)
        assertEquals(1.0, spec(charSize = 16.0, lineGap = -4.0).lineRatio, 1e-9)
        assertEquals(0.0, spec(charSize = 0.0, lineGap = 8.0).lineRatio, 1e-9)
    }

    /** ④ 横竖排给出不同上下限。 */
    @Test
    fun `range differs between horizontal and vertical`() {
        val rule = CharRange()

        val horizontal = rule.range(spec(vertical = false))
        val vertical = rule.range(spec(vertical = true))

        assertEquals(30, horizontal.lower)
        assertEquals(45, horizontal.upper)
        assertEquals(22, vertical.lower)
        assertEquals(36, vertical.upper)
        assertFalse(horizontal.narrow)
        assertFalse(vertical.invalid)
    }

    /** ⑤ 窄屏（短边 <320px）上下限各下调并标 narrow。 */
    @Test
    fun `narrow screen drops bounds and marks narrow`() {
        val rule = CharRange()

        val narrow = rule.range(spec(shortSide = 300.0))

        assertTrue(narrow.narrow)
        assertEquals(25, narrow.lower)
        assertEquals(40, narrow.upper)
        assertFalse(narrow.invalid)
    }

    /** ⑥ 上限小于下限判 invalid，回落默认横排带宽。 */
    @Test
    fun `inverted range falls back to default and marks invalid`() {
        val rule = CharRange()

        val band = rule.range(spec(), override = 40..20)

        assertTrue(band.invalid)
        assertFalse(band.narrow)
        assertEquals(30, band.lower)
        assertEquals(45, band.upper)
    }

    /** ⑦ 逐行判过短 / 过长 / 落区，偏离字数按缺口与超出复算。 */
    @Test
    fun `audit judges short long and in range with deviation`() {
        val audit = LineAuditor().audit(listOf(10, 38, 52), CharRange().range(spec()))

        assertEquals(LineVerdict.TOO_SHORT, audit.lines[0].verdict)
        assertEquals(20, audit.lines[0].deviation)
        assertEquals(LineVerdict.IN_RANGE, audit.lines[1].verdict)
        assertEquals(0, audit.lines[1].deviation)
        assertEquals(LineVerdict.TOO_LONG, audit.lines[2].verdict)
        assertEquals(7, audit.lines[2].deviation)
        assertEquals(1, audit.shortCount)
        assertEquals(1, audit.longCount)
        assertEquals(27, audit.totalDeviation)
        assertEquals(20, audit.maxDeviation)
    }

    /** ⑧ 零字行标 blank，偏离恒 0，不计入总偏离。 */
    @Test
    fun `blank line marked and excluded from deviation`() {
        val audit = LineAuditor().audit(listOf(0, 38), CharRange().range(spec()))

        assertEquals(LineVerdict.BLANK, audit.lines[0].verdict)
        assertEquals(0, audit.lines[0].deviation)
        assertEquals(1, audit.blankCount)
        assertEquals(0, audit.totalDeviation)
    }

    /** ⑨ 单字行标 lonely，按缺口计偏离并单独计数。 */
    @Test
    fun `single char line marked lonely with shortfall deviation`() {
        val audit = LineAuditor().audit(listOf(1), CharRange().range(spec()))

        assertEquals(LineVerdict.LONELY, audit.lines[0].verdict)
        assertEquals(29, audit.lines[0].deviation)
        assertEquals(1, audit.lonelyCount)
        assertEquals(29, audit.totalDeviation)
    }

    /** ⑩ 排序按偏离量乘行数；行距比失衡项 ratioOff 压过字数项优先。 */
    @Test
    fun `rank multiplies deviation by affected lines and ratio off wins priority`() {
        // 失衡趟：行距比 1.25 落出 1.5..2.0；两行偏短，字数项偏离和 40、牵动 2 行。
        val ratioSpec = spec(charSize = 16.0, lineGap = 4.0)
        val offAudit = LineAuditor().audit(listOf(10, 10, 38), CharRange().range(ratioSpec))
        val offRank = RankFix().rank(offAudit, ratioSpec)

        assertTrue(offRank.ratioOff)
        assertEquals(FixTarget.LINE_GAP, offRank.items.first().target)
        assertTrue(offRank.items.first().ratioOff)
        assertEquals(FixDirection.INCREASE, offRank.items.first().direction)
        assertEquals(0.25 * 3.0, offRank.items.first().score, 1e-9)

        // 达标趟：行距比 1.5 落在舒适区；两行偏短，偏离和 20、牵动 2 行，字数项得分 40。
        val steadySpec = spec(charSize = 16.0, lineGap = 8.0)
        val steadyAudit = LineAuditor().audit(listOf(20, 20), CharRange().range(steadySpec))
        val steadyRank = RankFix().rank(steadyAudit, steadySpec)

        assertFalse(steadyRank.ratioOff)
        assertEquals(FixTarget.FONT_SIZE, steadyRank.items[0].target)
        assertEquals(40.0, steadyRank.items[0].score, 1e-9)
        assertEquals(2, steadyRank.items[0].affectedLines)
        assertEquals(FixDirection.DECREASE, steadyRank.items[0].direction)
        assertEquals(FixTarget.BLOCK_WIDTH, steadyRank.items[1].target)
        assertEquals(FixDirection.INCREASE, steadyRank.items[1].direction)
    }

    /** ⑪ 统计快照与录入输入逐项一致。 */
    @Test
    fun `stats snapshot matches recorded input`() {
        val s = spec()
        val range = CharRange().range(s)
        val audit = LineAuditor().audit(listOf(0, 1, 38, 52), range)
        val rank = RankFix().rank(audit, s)
        val stats = MeasureStats()

        stats.record(s, range, audit, rank)
        val snap = stats.snapshot()

        assertEquals(4, snap.lineCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.narrowCount)
        assertEquals(1, snap.blankCount)
        assertEquals(1, snap.lonelyCount)
        assertEquals(0, snap.okCount)
        assertEquals(0, snap.ratioOffCount)
        assertEquals(91.0 / 3.0, snap.averageChars, 1e-9)
        assertEquals(1, snap.shortestChars)
        assertEquals(52, snap.longestChars)
        assertEquals(1.5, snap.lineRatio, 1e-9)
        assertEquals(29, snap.maxDeviation)
    }
}
