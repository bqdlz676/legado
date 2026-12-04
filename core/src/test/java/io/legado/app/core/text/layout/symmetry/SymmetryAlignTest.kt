package io.legado.app.core.text.layout.symmetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对开基线 / 页码 / 书眉对齐单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：规格尺寸判坏、行高钳 1、书沟钳 0、首末基线同线、非整数倍标 subPixel、
 * 超上限标 excess、页码左右同高、盒高越界钳制、竖排按 x 对齐、书眉镜像与负值钳 0、
 * 统计与输入一致。
 */
class SymmetryAlignTest {

    private fun spec(
        leftW: Int = 200,
        rightW: Int = 200,
        gutter: Int = 20,
        lineHeight: Int = 24,
        vertical: Boolean = false,
    ) = SpreadSpec(leftW, rightW, gutter, lineHeight, vertical)

    // ① 页宽任一 ≤0 判 invalid；合法规格不判坏
    @Test
    fun `① 页宽非正判 invalid`() {
        val zeroW = spec(leftW = 0)
        val negW = spec(rightW = -5)
        val ok = spec()

        assertTrue(zeroW.invalid)
        assertTrue(negW.invalid)
        assertFalse(ok.invalid)
    }

    // ② lineHeight ≤0 钳 1 标 clamped；正值不标
    @Test
    fun `② 行高非正钳到 1 并标 clamped`() {
        val zero = spec(lineHeight = 0)
        val neg = spec(lineHeight = -3)
        val ok = spec(lineHeight = 24)

        assertEquals(1, zero.lineHeight)
        assertTrue(zero.clamped)
        assertEquals(1, neg.lineHeight)
        assertTrue(neg.clamped)
        assertEquals(24, ok.lineHeight)
        assertFalse(ok.clamped)
    }

    // ③ gutter 负值钳 0 标 clamped；0 与正值不标
    @Test
    fun `③ 书沟负值钳到 0 并标 clamped`() {
        val neg = spec(gutter = -5)
        val zero = spec(gutter = 0)
        val ok = spec(gutter = 20)

        assertEquals(0, neg.gutter)
        assertTrue(neg.clamped)
        assertEquals(0, zero.gutter)
        assertFalse(zero.clamped)
        assertEquals(20, ok.gutter)
        assertFalse(ok.clamped)
    }

    // ④ 高差为行高整数倍时偏移为 0，两侧首末基线同时同线
    @Test
    fun `④ 整数倍高差基线零偏移首末同线`() {
        val s = spec(lineHeight = 24)

        val equal = BaselineAlign.align(s, leftBodyH = 300, rightBodyH = 300)
        val multiple = BaselineAlign.align(s, leftBodyH = 300, rightBodyH = 348)

        assertEquals(0, equal.leftOffsetPx)
        assertEquals(0, equal.rightOffsetPx)
        assertFalse(equal.subPixel)
        assertEquals(0, multiple.leftOffsetPx)
        assertEquals(0, multiple.rightOffsetPx)
        assertFalse(multiple.subPixel)
    }

    // ⑤ 高差非行高整数倍标 subPixel；偏移取最小余量方向
    @Test
    fun `⑤ 非整数倍高差标 subPixel 并取最小偏移`() {
        val s = spec(lineHeight = 24)

        val r = BaselineAlign.align(s, leftBodyH = 300, rightBodyH = 310)

        assertTrue(r.subPixel)
        assertFalse(r.invalid)
        // 余量 10：上提 -10 优于下压 14，偏移绝对值不超过半行高。
        assertEquals(-10, r.rightOffsetPx)
        assertEquals(0, r.leftOffsetPx)
    }

    // ⑥ 偏移绝对值超可注入上限标 excess；默认行高上限不标
    @Test
    fun `⑥ 偏移超上限标 excess`() {
        val s = spec(lineHeight = 24)

        val tight = BaselineAlign.align(s, leftBodyH = 300, rightBodyH = 310, injectCapPx = 4)
        val loose = BaselineAlign.align(s, leftBodyH = 300, rightBodyH = 310)

        assertTrue(tight.excess)
        assertFalse(loose.excess)
    }

    // ⑦ 页码左右同一高度
    @Test
    fun `⑦ 页码左右页 y 同高`() {
        val s = spec()

        val r = FooterAlign.footer(s, pageHeightPx = 800, footerHeightPx = 24)

        assertEquals(r.leftYPx, r.rightYPx)
        assertEquals(776, r.leftYPx)
        assertFalse(r.invalid)
    }

    // ⑧ footerHeight ≤0 兜底、超页高 1/4 封顶，均标 clamped
    @Test
    fun `⑧ 页码盒高越界钳制并标 clamped`() {
        val s = spec()

        val zero = FooterAlign.footer(s, pageHeightPx = 800, footerHeightPx = 0)
        val over = FooterAlign.footer(s, pageHeightPx = 800, footerHeightPx = 300)
        val ok = FooterAlign.footer(s, pageHeightPx = 800, footerHeightPx = 24)

        assertTrue(zero.clamped)
        assertEquals(FooterAlign.DEFAULT_FOOTER_HEIGHT, zero.footerHeightPx)
        assertTrue(over.clamped)
        assertEquals(200, over.footerHeightPx)
        assertFalse(ok.clamped)
        assertEquals(24, ok.footerHeightPx)
    }

    // ⑨ 竖排页码按 x 外侧槽位对齐标 verticalAxis；横排不标
    @Test
    fun `⑨ 竖排页码按 x 对齐标 verticalAxis`() {
        val v = spec(vertical = true)
        val h = spec()

        val vr = FooterAlign.footer(v, pageHeightPx = 800, footerHeightPx = 24)
        val hr = FooterAlign.footer(h, pageHeightPx = 800, footerHeightPx = 24)

        assertTrue(vr.verticalAxis)
        assertEquals(0, vr.leftXPx)
        assertEquals(420, vr.rightXPx) // 200 + 20 + 200
        assertFalse(hr.verticalAxis)
        assertEquals(0, hr.rightXPx)
    }

    // ⑩ 等宽两页书眉内偏移镜像相等；左页偏窄镜像值为负钳 0 标 clamped
    @Test
    fun `⑩ 书眉内偏移镜像且负值钳 0`() {
        val even = spec(leftW = 200, rightW = 200, gutter = 20)
        val narrow = spec(leftW = 100, rightW = 200, gutter = 20)

        val er = HeadlineAlign.headline(even, headlineHeightPx = 40)
        val nr = HeadlineAlign.headline(narrow, headlineHeightPx = 40)

        assertEquals(er.leftInnerPx, er.rightInnerPx)
        assertEquals(20, er.leftInnerPx)
        assertFalse(er.clamped)
        assertEquals(0, nr.leftInnerPx)
        assertEquals(20, nr.rightInnerPx)
        assertTrue(nr.clamped)
        assertEquals(er.leftYPx, er.rightYPx)
        assertEquals(40, er.leftYPx)
    }

    // ⑪ 统计次数与最新偏移 / 坐标 / 内偏移差和输入一致
    @Test
    fun `⑪ 统计与登记输入一致`() {
        val baseline = BaselineResult(0, -10, subPixel = true, excess = true, invalid = false)
        val footer = FooterResult(776, 776, 0, 420, 24, clamped = true, verticalAxis = true, invalid = false)
        val headline = HeadlineResult(40, 40, 0, 20, 40, clamped = true, invalid = false)

        val stats = SymmetryStats.summarize(listOf(baseline), listOf(footer), listOf(headline))

        assertEquals(0, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(1, stats.subPixelCount)
        assertEquals(1, stats.excessCount)
        assertEquals(1, stats.verticalAxisCount)
        assertEquals(-10, stats.baselineOffsetPx)
        assertEquals(776, stats.footerYPx)
        assertEquals(40, stats.headlineYPx)
        assertEquals(20, stats.innerInsetDiffPx)

        // 坏规格三件计入 invalid，其余标记不叠加。
        val badBase = BaselineResult(0, 0, subPixel = false, excess = false, invalid = true)
        val badFooter = FooterResult(0, 0, 0, 0, 0, clamped = false, verticalAxis = false, invalid = true)
        val badHead = HeadlineResult(0, 0, 0, 0, 0, clamped = false, invalid = true)
        val bad = SymmetryStats.summarize(listOf(badBase), listOf(badFooter), listOf(badHead))

        assertEquals(3, bad.invalidCount)
        assertEquals(0, bad.clampedCount)
        assertEquals(0, bad.subPixelCount)
        assertEquals(0, bad.excessCount)
        assertEquals(0, bad.verticalAxisCount)
    }
}
