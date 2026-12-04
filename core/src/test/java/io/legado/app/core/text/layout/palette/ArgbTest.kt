package io.legado.app.core.text.layout.palette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * [Argb] 拆装钳制、相对亮度端点与 WCAG 对比度单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：越界通道钳 0..255 并标 clamped；sRGB 反伽马后黑端 0、白端 1；
 * 黑白对比度极值 21。每条用例标注改坏哪条规则会让它红。
 */
class ArgbTest {

    private companion object {
        /** 浮点比对余量，覆盖 gamma 反解尾差。 */
        const val EPS: Double = 1e-6
    }

    /** ①通道越界钳制标 clamped：负值落 0、超 255 落 255，标记位为真。 */
    @Test
    fun `越界通道钳到 0 与 255 并标 clamped`() {
        val color = Argb.pack(300, -10, 128, 999)
        assertTrue(color.clamped)
        assertEquals(255, color.alpha)
        assertEquals(0, color.red)
        assertEquals(128, color.green)
        assertEquals(255, color.blue)
    }

    /** ①合法通道不标 clamped：输入在域内时标记位必须为假，避免统计虚高。 */
    @Test
    fun `域内通道不标 clamped`() {
        val color = Argb.pack(255, 200, 100, 50)
        assertFalse(color.clamped)
    }

    /** ②luminance 黑白端点正确：黑端趋近 0，白端趋近 1。 */
    @Test
    fun `亮度黑端为零白端为一`() {
        assertTrue(abs(Argb.luminance(Argb.BLACK) - 0.0) < EPS)
        assertTrue(abs(Argb.luminance(Argb.WHITE) - 1.0) < EPS)
    }

    /** ③contrastRatio 黑白为 21：亮白加 0.05 除以暗黑加 0.05 得极值。 */
    @Test
    fun `黑白对比度极值为 21`() {
        val ratio = Argb.contrastRatio(Argb.BLACK, Argb.WHITE)
        assertTrue(abs(ratio - 21.0) < EPS)
    }

    /** 同色对比度恒为 1：亮度相同时分子分母对齐，比值不应低于 1。 */
    @Test
    fun `同色对比度恒为一`() {
        val gray = Argb.pack(255, 128, 128, 128)
        assertTrue(abs(Argb.contrastRatio(gray, gray) - 1.0) < EPS)
    }
}
