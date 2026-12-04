package io.legado.app.core.text.layout.palette

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * [ContrastFix] 对比度修正、步进用尽与阈值钳制单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：不足时沿明度轴修到达标；步进用尽标 exhausted 并回最接近色；
 * minRatio 越界钳到 [1,21] 标 clamped。每条用例标注改坏哪条规则会让它红。
 */
class ContrastFixTest {

    private companion object {
        /** 浮点比对余量。 */
        const val EPS: Double = 1e-6
    }

    /** ⑩对比度不足被修正到达标：浅灰前景压到亮白纸，逐次加深后比值越过阈值。 */
    @Test
    fun `不足时修正到达标`() {
        val fg = Argb.pack(255, 180, 180, 180)
        val bg = Argb.WHITE
        val result = ContrastFix.fix(fg, bg, minRatio = 4.5)
        assertTrue(result.ratioBefore < 4.5 - EPS)
        assertTrue(result.adjusted)
        assertFalse(result.exhausted)
        assertTrue(result.ratioAfter >= 4.5 - EPS)
    }

    /** ⑪步进用尽标 exhausted 并返回最接近色：中灰底上要求极值 21，端点仍达不到。 */
    @Test
    fun `步进用尽标 exhausted 并回最接近色`() {
        val fg = Argb.pack(255, 128, 128, 128)
        val bg = Argb.pack(255, 128, 128, 128)
        val result = ContrastFix.fix(fg, bg, minRatio = 21.0)
        assertTrue(result.exhausted)
        assertTrue(result.ratioAfter < 21.0 - EPS)
        // 最接近色推到了明度端点之一：黑端或白端，不再停留在原灰。
        val fixedLightness = Argb.lightnessOf(result.fixed)
        assertTrue(fixedLightness <= EPS || fixedLightness >= 1.0 - EPS)
    }

    /** 阈值低于 1 钳制标 clamped：非法下限不放开成无约束修正。 */
    @Test
    fun `阈值低于一钳制并标 clamped`() {
        val fg = Argb.pack(255, 128, 128, 128)
        val result = ContrastFix.fix(fg, Argb.WHITE, minRatio = 0.5)
        assertTrue(result.clamped)
    }

    /** 阈值高于 21 钳制标 clamped：超过 WCAG 极值按上限处理。 */
    @Test
    fun `阈值高于二十一钳制并标 clamped`() {
        val fg = Argb.pack(255, 128, 128, 128)
        val result = ContrastFix.fix(fg, Argb.WHITE, minRatio = 30.0)
        assertTrue(result.clamped)
    }

    /** 本就达标时不动前景：比值已过阈值，adjusted 为假、fixed 即原值。 */
    @Test
    fun `已达标不调整`() {
        val fg = Argb.BLACK
        val result = ContrastFix.fix(fg, Argb.WHITE, minRatio = 4.5)
        assertFalse(result.adjusted)
        assertFalse(result.exhausted)
        assertTrue(abs(result.ratioAfter - 21.0) < EPS)
    }
}
