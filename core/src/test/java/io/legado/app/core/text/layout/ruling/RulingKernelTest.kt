package io.legado.app.core.text.layout.ruling

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 界行栏线编排内核单测：规格归一、位置编排、去重、线宽取整托底、墨色回落、明度差复核、
 * 统计对账。纯 JVM 夹具，只用 org.junit；不读资产、不联网、不依赖兄弟包。
 *
 * 断言回源生产件口径：每条用例标注「改坏哪条规则会让它红」。本文件不改生产件，不跑本地编译。
 */
class RulingKernelTest {

    private val rules = Rules()
    private val weight = Weight()
    private val contrast = Contrast()

    /** ① 列数 ≤0 或列距 ≤0 判 invalid 返空：结构脏规格不出任何界线。 */
    @Test
    fun `invalid when column count or pitch non positive and rules empty`() {
        val noCols = GridSpec(colCount = 0, colPitchPx = 100.0, thicknessPx = 1.0, everyN = 1, outerFrameOnly = false)
        assertTrue(noCols.invalid)
        assertTrue(rules.rules(noCols).positions.isEmpty())

        val noPitch = GridSpec(colCount = 4, colPitchPx = 0.0, thicknessPx = 1.0, everyN = 1, outerFrameOnly = false)
        assertTrue(noPitch.invalid)
        assertTrue(rules.rules(noPitch).positions.isEmpty())
    }

    /** ② 线粗 ≤0 判 invalid 回落 1px 标 assumed：脏线粗不进编排。 */
    @Test
    fun `non positive thickness falls back to one pixel and marked assumed`() {
        val spec = GridSpec(colCount = 4, colPitchPx = 100.0, thicknessPx = -2.0, everyN = 1, outerFrameOnly = false)
        assertTrue(spec.invalid)
        assertTrue(spec.assumed)
        assertEquals(1.0, spec.effectiveThicknessPx, 1e-9)
        assertFalse(spec.tooThick)
    }

    /** ③ 线粗超列距三成标 tooThick 并压到三成：线粗不能吃掉字位。 */
    @Test
    fun `thickness over thirty percent pitch is capped and marked too thick`() {
        val spec = GridSpec(colCount = 4, colPitchPx = 100.0, thicknessPx = 40.0, everyN = 1, outerFrameOnly = false)
        assertTrue(spec.tooThick)
        assertEquals(30.0, spec.effectiveThicknessPx, 1e-9)

        val atCap = GridSpec(colCount = 4, colPitchPx = 100.0, thicknessPx = 30.0, everyN = 1, outerFrameOnly = false)
        assertFalse(atCap.tooThick)
        assertEquals(30.0, atCap.effectiveThicknessPx, 1e-9)
    }

    /** ④ 步长 ≤0 判 invalid 回落 1 标 assumed：脏步长按每列一条兜底。 */
    @Test
    fun `non positive every n falls back to one and marked assumed`() {
        val spec = GridSpec(colCount = 4, colPitchPx = 100.0, thicknessPx = 1.0, everyN = -3, outerFrameOnly = false)
        assertTrue(spec.invalid)
        assertTrue(spec.assumed)
        assertEquals(1, spec.effectiveEveryN)
    }

    /** ⑤ 只画外框：仅首末两条，中间步长线一律不出。 */
    @Test
    fun `outer frame only emits first and last line`() {
        val spec = GridSpec(colCount = 6, colPitchPx = 40.0, thicknessPx = 1.0, everyN = 2, outerFrameOnly = true)
        val rule = rules.rules(spec)
        assertEquals(2, rule.positions.size)
        assertEquals(0.0, rule.positions.first(), 1e-9)
        assertEquals(240.0, rule.positions.last(), 1e-9)
        assertFalse(rule.dedup)
    }

    /** ⑥ 步长逐条 + 外框必出：位置严格递增且全在上界内。 */
    @Test
    fun `stepped lines plus frame are strictly increasing inside upper bound`() {
        val spec = GridSpec(colCount = 6, colPitchPx = 40.0, thicknessPx = 1.0, everyN = 2, outerFrameOnly = false)
        val rule = rules.rules(spec)
        val upper = 6 * 40.0
        assertEquals(listOf(0.0, 80.0, 160.0, 240.0), rule.positions)
        rule.positions.forEach { assertTrue(it >= 0.0 && it <= upper) }
        rule.positions.zipWithNext().forEach { (a, b) -> assertTrue(b > a) }
    }

    /** ⑦ 外框与 everyN=1 重合：末列位置去重并标 dedup。 */
    @Test
    fun `frame coinciding with every first column is deduplicated`() {
        val spec = GridSpec(colCount = 4, colPitchPx = 30.0, thicknessPx = 1.0, everyN = 1, outerFrameOnly = false)
        val rule = rules.rules(spec)
        assertTrue(rule.dedup)
        assertEquals(1, rule.dedupCount)
        assertEquals(listOf(0.0, 30.0, 60.0, 90.0, 120.0), rule.positions)
    }

    /** ⑧ 半像素取整标 halfPixel；亚像素线钳 1px 标 minWidth。 */
    @Test
    fun `half pixel snapped and sub pixel line clamped to one`() {
        val snapped = weight.weight(1.3, 100.0, 0.5)
        assertTrue(snapped.halfPixel)
        assertFalse(snapped.minWidth)
        assertEquals(1.5, snapped.lineWidthPx, 1e-9)

        val subPixel = weight.weight(0.4, 100.0, 0.5)
        assertTrue(subPixel.minWidth)
        assertEquals(1.0, subPixel.lineWidthPx, 1e-9)

        val whole = weight.weight(1.0, 100.0, 0.5)
        assertFalse(whole.halfPixel)
        assertFalse(whole.minWidth)
        assertEquals(1.0, whole.lineWidthPx, 1e-9)
    }

    /** ⑨ 墨色阶 ≤0 判 invalid 归 0.5：脏墨色不按零墨上屏。 */
    @Test
    fun `non positive ink level falls back to half`() {
        val zero = weight.weight(1.0, 100.0, 0.0)
        assertTrue(zero.invalid)
        assertEquals(0.5, zero.inkLevel, 1e-9)

        val negative = weight.weight(1.0, 100.0, -0.2)
        assertTrue(negative.invalid)
        assertEquals(0.5, negative.inkLevel, 1e-9)
    }

    /** ⑩ 明度越界钳回标 clamped；差过小标 faded；差过大标 dominant 并给压暗建议。 */
    @Test
    fun `contrast clamps faded and dominant with suggested luma`() {
        val clamped = contrast.contrast(1.4, 0.9)
        assertTrue(clamped.invalid)
        assertTrue(clamped.clamped)
        assertEquals(1.0, clamped.lineLuma, 1e-9)
        assertFalse(clamped.faded)
        assertFalse(clamped.dominant)

        val faded = contrast.contrast(0.99, 1.0)
        assertTrue(faded.faded)
        assertFalse(faded.dominant)
        assertNull(faded.suggestedLineLuma)

        val dominant = contrast.contrast(0.0, 0.9)
        assertTrue(dominant.dominant)
        assertFalse(dominant.faded)
        val suggestedLineLuma = assertNotNull(dominant.suggestedLineLuma)
        assertEquals(0.55, suggestedLineLuma, 1e-9)

        val normal = contrast.contrast(0.5, 0.7)
        assertFalse(normal.faded)
        assertFalse(normal.dominant)
        assertNull(normal.suggestedLineLuma)
    }

    /** ⑪ 统计与输入一致：规格 / 线数 / 各留痕次数 / 线宽均值最大 / 压暗条数逐项对账。 */
    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = RulingStats()
        stats.recordSpec(GridSpec(4, 100.0, 1.0, 1, false))
        stats.recordSpec(GridSpec(4, 100.0, -1.0, 1, false))

        val spec = GridSpec(6, 40.0, 1.0, 2, false)
        stats.recordRules(rules.rules(spec))

        stats.recordWeight(weight.weight(1.3, 100.0, 0.5))
        stats.recordWeight(weight.weight(0.4, 100.0, 0.5))

        stats.recordContrast(contrast.contrast(0.99, 1.0))
        stats.recordContrast(contrast.contrast(0.0, 0.9))

        val snap = stats.snapshot()
        assertEquals(2, snap.specCount)
        assertEquals(4, snap.lineCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(0, snap.tooThickCount)
        assertEquals(1, snap.dedupCount)
        assertEquals(2, snap.halfPixelCount)
        assertEquals(1, snap.minWidthCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(1, snap.fadedCount)
        assertEquals(1, snap.dominantCount)
        assertEquals(1.25, snap.avgLineWidthPx, 1e-9)
        assertEquals(1.5, snap.maxLineWidthPx, 1e-9)
        assertEquals(1, snap.darkenedCount)
    }
}
