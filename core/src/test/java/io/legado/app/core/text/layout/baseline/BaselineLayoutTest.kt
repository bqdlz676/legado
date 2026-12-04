package io.legado.app.core.text.layout.baseline

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 中西混排基线 / 行高 / 上下标偏移单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：字体盒缺损判 invalid、升部低于大写高度钳制标 clamped、自然行高 = 升部+降部、
 * 汉字对齐视觉中线、偏移超上限标 excess、行高取最高元素加行距、负行距钳制标 clamped、
 * 元素不足升部按升部计标 raised、上标上浮下标下沉符号相反、比例越界钳制标 clamped、统计与输入一致；
 * 另附上下标偏移过小钳到最小可见值、元素超高标 oversize、空行与缺损字号兜底四例边界。
 */
class BaselineLayoutTest {

    private companion object {
        // 常规西文盒：升部 16、降部 4、x 高 8、大写高 11。
        const val ASCENT = 16f
        const val DESCENT = 4f
        const val X_HEIGHT = 8f
        const val CAP_HEIGHT = 11f
    }

    private fun normalBox() = FontBox.of(ASCENT, DESCENT, X_HEIGHT, CAP_HEIGHT)

    /** ① 字体盒任一项 ≤0 判 invalid。 */
    @Test
    fun `any metric below zero marks invalid`() {
        assertTrue(FontBox.of(0f, DESCENT, X_HEIGHT, CAP_HEIGHT).invalid)
        assertTrue(FontBox.of(ASCENT, -1f, X_HEIGHT, CAP_HEIGHT).invalid)
        assertTrue(FontBox.of(ASCENT, DESCENT, 0f, CAP_HEIGHT).invalid)
        assertTrue(FontBox.of(ASCENT, DESCENT, X_HEIGHT, -2f).invalid)
        assertFalse(normalBox().invalid)
    }

    /** ② ascent 小于 capHeight 钳到 capHeight 并标 clamped。 */
    @Test
    fun `ascent below cap height is clamped and flagged`() {
        val box = FontBox.of(9f, DESCENT, X_HEIGHT, CAP_HEIGHT)
        assertTrue(box.clamped)
        assertEquals(CAP_HEIGHT, box.ascent, 0.001f)
    }

    /** ③ 自然行高等于 ascent + descent。 */
    @Test
    fun `natural line height equals ascent plus descent`() {
        assertEquals(ASCENT + DESCENT, normalBox().lineHeightNatural, 0.001f)
    }

    /** ④ 汉字偏移对齐西文视觉中线：偏移 =（xHeight − 汉字字号）/ 2。 */
    @Test
    fun `cjk shift aligns to western visual midline`() {
        val shift = CjkAlign.shift(normalBox(), 16f)
        assertEquals((X_HEIGHT - 16f) / 2f, shift.offsetPx, 0.001f)
        assertFalse(shift.excess)
    }

    /** ⑤ 偏移绝对值超上限标 excess，并钳到 ±上限。 */
    @Test
    fun `cjk shift beyond limit flagged excess and clamped`() {
        val shift = CjkAlign.shift(normalBox(), 40f)
        assertTrue(shift.excess)
        assertEquals(-DESCENT, shift.offsetPx, 0.001f)
        assertEquals(-16f, shift.requestedPx, 0.001f)
    }

    /** ⑥ 行高取行内最高元素有效高 + 行间距。 */
    @Test
    fun `line height takes tallest element plus gap`() {
        val tall = LineItem(20f, FontBox.of(10f, DESCENT, X_HEIGHT, 7f))
        val short = LineItem(12f, FontBox.of(10f, DESCENT, X_HEIGHT, 7f))
        val result = LineHeight.height(listOf(tall, short), 4f, 1000f)
        assertEquals(24f, result.lineHeightPx, 0.001f)
        assertEquals(20f, result.maxItemHeightPx, 0.001f)
        assertFalse(result.raised)
    }

    /** ⑦ lineGap 负值钳到 0 并标 clamped。 */
    @Test
    fun `negative line gap clamped to zero and flagged`() {
        val item = LineItem(ASCENT, normalBox())
        val result = LineHeight.height(listOf(item), -3f, 1000f)
        assertTrue(result.clamped)
        assertEquals(0f, result.lineGapPx, 0.001f)
        assertEquals(ASCENT, result.lineHeightPx, 0.001f)
    }

    /** ⑧ 元素自然高不足 ascent 时按 ascent 计并标 raised。 */
    @Test
    fun `element below ascent raised to ascent and flagged`() {
        val item = LineItem(8f, normalBox())
        val result = LineHeight.height(listOf(item), 0f, 1000f)
        assertTrue(result.raised)
        assertEquals(ASCENT, result.maxItemHeightPx, 0.001f)
        assertEquals(ASCENT, result.lineHeightPx, 0.001f)
    }

    /** ⑨ 上标上浮、下标下沉，符号相反，量级一致。 */
    @Test
    fun `super rises and sub sinks with opposite signs`() {
        val sup = ScriptShift.shift(16f, ScriptShift.Script.SUPER, 0.5f)
        val sub = ScriptShift.shift(16f, ScriptShift.Script.SUB, 0.5f)
        assertTrue(sup.offsetPx > 0f)
        assertTrue(sub.offsetPx < 0f)
        assertEquals(abs(sup.offsetPx), abs(sub.offsetPx), 0.001f)
        assertEquals(8f, sup.scriptSizePx, 0.001f)
        assertEquals(8f, sub.scriptSizePx, 0.001f)
    }

    /** ⑩ ratio 越出 (0,1) 钳到 [0,1] 并标 clamped。 */
    @Test
    fun `ratio outside open interval clamped and flagged`() {
        val up = ScriptShift.shift(16f, ScriptShift.Script.SUPER, 1.5f)
        val down = ScriptShift.shift(16f, ScriptShift.Script.SUB, -0.2f)
        assertTrue(up.clamped)
        assertTrue(down.clamped)
        assertEquals(1f, up.ratio, 0.001f)
        assertEquals(0f, down.ratio, 0.001f)
    }

    /** ⑪ 统计计数与累加和输入一致。 */
    @Test
    fun `stats match recorded inputs`() {
        val stats = BaselineStats()

        stats.recordBox(FontBox.of(0f, DESCENT, X_HEIGHT, CAP_HEIGHT)) // invalid 1
        stats.recordBox(FontBox.of(9f, DESCENT, X_HEIGHT, CAP_HEIGHT)) // clamped 1

        stats.recordCjk(CjkShift(offsetPx = -4f, requestedPx = -16f, excess = true))

        stats.recordLineHeight(
            LineHeightResult(24f, 20f, 4f, clamped = false, raised = true, oversize = true),
        )
        stats.recordLineHeight(
            LineHeightResult(16f, 16f, 0f, clamped = true, raised = false, oversize = false),
        )

        stats.recordScript(ScriptShift.shift(16f, ScriptShift.Script.SUPER, 0.5f))
        stats.recordScript(ScriptShift.shift(16f, ScriptShift.Script.SUB, 0.5f))
        stats.recordScript(ScriptShift.shift(16f, ScriptShift.Script.SUPER, 0.05f)) // tiny 1

        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.clampedCount) // 盒升部钳制 + 负行距钳制
        assertEquals(1, stats.excessCount)
        assertEquals(1, stats.raisedCount)
        assertEquals(1, stats.oversizeCount)
        assertEquals(1, stats.tinyCount)
        assertEquals(20f, stats.averageLineHeightPx(), 0.001f)
        assertEquals(-4f, stats.averageCjkOffsetPx(), 0.001f)
        assertEquals(4.5f, stats.averageSuperOffsetPx(), 0.001f)
        assertEquals(-8f, stats.averageSubOffsetPx(), 0.001f)
        assertEquals(20f, stats.maxItemHeightPx(), 0.001f)
    }

    /** 附：偏移不足最小可见值钳到下限并保留方向，标 tiny。 */
    @Test
    fun `script shift below minimum visible clamped to floor and flagged`() {
        val sup = ScriptShift.shift(16f, ScriptShift.Script.SUPER, 0.05f)
        val sub = ScriptShift.shift(16f, ScriptShift.Script.SUB, 0.05f)
        assertTrue(sup.tiny)
        assertTrue(sub.tiny)
        assertEquals(1f, sup.offsetPx, 0.001f)
        assertEquals(-1f, sub.offsetPx, 0.001f)
    }

    /** 附：元素有效高超整页可排高标 oversize，行高仍照算不裁。 */
    @Test
    fun `element beyond page height flagged oversize without truncating height`() {
        val item = LineItem(100f, normalBox())
        val result = LineHeight.height(listOf(item), 0f, 60f)
        assertTrue(result.oversize)
        assertEquals(100f, result.lineHeightPx, 0.001f)
    }

    /** 附：空行与缺损字号不抛异常，返零几何。 */
    @Test
    fun `empty line and defective size fall back to zero geometry`() {
        val empty = LineHeight.height(emptyList(), 2f, 1000f)
        assertEquals(0f, empty.lineHeightPx, 0.001f)
        val dead = ScriptShift.shift(0f, ScriptShift.Script.SUPER, 0.5f)
        assertEquals(0f, dead.offsetPx, 0.001f)
        assertEquals(0f, dead.scriptSizePx, 0.001f)
        assertFalse(dead.tiny)
    }
}
