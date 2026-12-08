package io.legado.app.core.text.layout.metal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 金属反射内核单测：材质阶钳制与插值端点、菲涅尔钳制与掠射保护、高光钳零与上限截断、
 * 色偏方向 / 越界 / 限角、统计对账。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class MetalKernelTest {

    private val gold = MetalGrade.create(
        name = "黄金",
        baseArgb = 0xFFFFD700.toInt(),
        darkArgb = 0xFF8B5A00.toInt(),
        specStrength = 0.8,
        edgeBoost = 0.5,
    )

    /** ① specStrength / edgeBoost 越 [0,1] 钳制标 clamped。 */
    @Test
    fun `grade spec and edge out of range are clamped and marked`() {
        val grade = MetalGrade.create("赤金", 0xFFB7410E.toInt(), 0xFF3E1F0C.toInt(), -0.3, 1.8)
        assertTrue(grade.clamped)
        assertEquals(0.0, grade.specStrength, 1e-9)
        assertEquals(1.0, grade.edgeBoost, 1e-9)

        val clean = MetalGrade.create("青金", 0xFF7FB3A3.toInt(), 0xFF1F3A33.toInt(), 0.4, 0.7)
        assertFalse(clean.clamped)
    }

    /** ② gradientAt t 越界钳 0..1 标 clamped。 */
    @Test
    fun `gradient t out of range is clamped and marked`() {
        val low = gold.gradientAt(-0.2)
        assertTrue(low.clamped)
        assertEquals(0.0, low.t, 1e-9)

        val high = gold.gradientAt(1.4)
        assertTrue(high.clamped)
        assertEquals(1.0, high.t, 1e-9)

        val middle = gold.gradientAt(0.5)
        assertFalse(middle.clamped)
        assertEquals(0.5, middle.t, 1e-9)
    }

    /** ③ 插值端点等于 base 与 dark。 */
    @Test
    fun `gradient endpoints equal base and dark`() {
        val atZero = gold.gradientAt(0.0)
        val atOne = gold.gradientAt(1.0)
        assertEquals(gold.baseArgb, atZero.argb)
        assertEquals(gold.darkArgb, atOne.argb)
    }

    /** ④ cosTheta 越 [0,1] 钳制标 clamped。 */
    @Test
    fun `cos theta out of range is clamped and marked`() {
        val low = Fresnel.reflectivity(-0.4, 0.5)
        assertTrue(low.clamped)
        assertEquals(Fresnel.GRAZE_EPS, low.cosTheta, 1e-9)

        val high = Fresnel.reflectivity(1.6, 0.5)
        assertTrue(high.clamped)
        assertEquals(1.0, high.cosTheta, 1e-9)

        val inRange = Fresnel.reflectivity(0.5, 0.5)
        assertFalse(inRange.clamped)
    }

    /** ⑤ f0 越 (0,1) 钳制标 clamped。 */
    @Test
    fun `f zero out of range is clamped and marked`() {
        val low = Fresnel.reflectivity(0.5, -0.2)
        assertTrue(low.clamped)
        assertTrue(low.f0 > 0.0)

        val high = Fresnel.reflectivity(0.5, 1.5)
        assertTrue(high.clamped)
        assertEquals(1.0, high.f0, 1e-9)

        val inRange = Fresnel.reflectivity(0.5, 0.5)
        assertFalse(inRange.clamped)
    }

    /** ⑥ cosTheta 近 0 不除零标 grazing，反射率有限非 NaN。 */
    @Test
    fun `near grazing cos theta is protected and marked grazing`() {
        val zero = Fresnel.reflectivity(0.0, 0.5)
        assertTrue(zero.grazing)
        assertTrue(zero.reflectivity.isFinite())
        assertTrue(zero.reflectivity in 0.0..1.0)

        val tiny = Fresnel.reflectivity(1e-9, 0.5)
        assertTrue(tiny.grazing)
        assertTrue(tiny.reflectivity.isFinite())

        val front = Fresnel.reflectivity(1.0, 0.5)
        assertFalse(front.grazing)
    }

    /** ⑦ shininess ≤0 钳 1 标 clamped。 */
    @Test
    fun `shininess below or equal zero is clamped to one and marked`() {
        val zero = Specular.spec(normalDotHalf = 0.8, shininess = 0.0, strength = 0.6)
        assertTrue(zero.clamped)
        assertEquals(1.0, zero.shininess, 1e-9)

        val negative = Specular.spec(normalDotHalf = 0.8, shininess = -3.0, strength = 0.6)
        assertTrue(negative.clamped)
        assertEquals(1.0, negative.shininess, 1e-9)

        val clean = Specular.spec(normalDotHalf = 0.8, shininess = 8.0, strength = 0.6)
        assertFalse(clean.clamped)
    }

    /** ⑧ 高光不超可注入上限标 capped。 */
    @Test
    fun `specular is capped at injectable upper bound`() {
        val capped = Specular.spec(normalDotHalf = 1.0, shininess = 2.0, strength = 5.0, upperBound = 0.4)
        assertTrue(capped.capped)
        assertEquals(0.4, capped.intensity, 1e-9)

        val defaultCap = Specular.spec(normalDotHalf = 1.0, shininess = 1.0, strength = 2.0)
        assertTrue(defaultCap.capped)
        assertEquals(1.0, defaultCap.intensity, 1e-9)

        val within = Specular.spec(normalDotHalf = 0.5, shininess = 4.0, strength = 0.3)
        assertFalse(within.capped)
        assertTrue(within.intensity in 0.0..1.0)
    }

    /** ⑨ 正对与大角色相偏移方向不同：正对偏亮黄，掠射偏暗褐。 */
    @Test
    fun `front and grazing angles shift hue in opposite directions`() {
        val front = HueShift.shift(gold, angleDeg = 0.0)
        assertEquals(HueDirection.FRONT_YELLOW, front.direction)
        assertTrue(front.shiftDeg > 0.0)

        val grazing = HueShift.shift(gold, angleDeg = 180.0)
        assertEquals(HueDirection.EDGE_BROWN, grazing.direction)
        assertTrue(grazing.shiftDeg < 0.0)
    }

    /** ⑩ angleDeg 越 [0,180] 钳制标 clamped。 */
    @Test
    fun `hue angle out of range is clamped and marked`() {
        val low = HueShift.shift(gold, angleDeg = -20.0)
        assertTrue(low.clamped)
        assertEquals(0.0, low.angleDeg, 1e-9)

        val high = HueShift.shift(gold, angleDeg = 200.0)
        assertTrue(high.clamped)
        assertEquals(180.0, high.angleDeg, 1e-9)

        val clean = HueShift.shift(gold, angleDeg = 60.0)
        assertFalse(clean.clamped)
    }

    /** 补充 色偏越过限角标 excess。 */
    @Test
    fun `hue shift beyond max angle is marked excess`() {
        val excess = HueShift.shift(gold, angleDeg = 0.0, maxShiftDeg = 5.0)
        assertTrue(excess.excess)
        assertEquals(5.0, excess.shiftDeg, 1e-9)

        val loose = HueShift.shift(gold, angleDeg = 0.0, maxShiftDeg = 60.0)
        assertFalse(loose.excess)
    }

    /** ⑪ 统计与输入一致：四类标记、均值、峰值、各阶采样数逐项对账。 */
    @Test
    fun `stats match recorded inputs`() {
        val stats = MetalStats()

        val f1 = Fresnel.reflectivity(0.5, 0.5)
        val f2 = Fresnel.reflectivity(-0.2, 0.5)
        val f3 = Fresnel.reflectivity(0.0, 0.5)
        stats.recordFresnel(f1)
        stats.recordFresnel(f2)
        stats.recordFresnel(f3)

        val s1 = Specular.spec(0.8, 8.0, 0.6)
        val s2 = Specular.spec(-0.3, 0.0, 0.6)
        val s3 = Specular.spec(1.0, 2.0, 5.0, upperBound = 0.5)
        stats.recordSpecular(s1)
        stats.recordSpecular(s2)
        stats.recordSpecular(s3)

        val h1 = HueShift.shift(gold, angleDeg = 30.0)
        val h2 = HueShift.shift(gold, angleDeg = 200.0)
        val h3 = HueShift.shift(gold, angleDeg = 0.0, maxShiftDeg = 5.0)
        stats.recordHue(h1)
        stats.recordHue(h2)
        stats.recordHue(h3)

        val copper = MetalGrade.create("赤金", 0xFFB7410E.toInt(), 0xFF3E1F0C.toInt(), 0.7, 0.5)
        stats.recordGrade(gold)
        stats.recordGrade(gold)
        stats.recordGrade(copper)

        val snap = stats.snapshot()
        assertEquals(3, snap.clampedCount)
        assertEquals(1, snap.grazingCount)
        assertEquals(1, snap.cappedCount)
        assertEquals(1, snap.excessCount)

        val expectedAvgReflectivity = (f1.reflectivity + f2.reflectivity + f3.reflectivity) / 3.0
        val avgReflectivity = requireNotNull(snap.avgReflectivity) { "平均反射率应在场" }
        assertEquals(expectedAvgReflectivity, avgReflectivity, 1e-9)

        val expectedMaxSpecular = maxOf(s1.intensity, s2.intensity, s3.intensity)
        val maxSpecular = requireNotNull(snap.maxSpecular) { "最大高光应在场" }
        assertEquals(expectedMaxSpecular, maxSpecular, 1e-9)

        val expectedAvgHue = (h1.shiftDeg + h2.shiftDeg + h3.shiftDeg) / 3.0
        val avgHueShift = requireNotNull(snap.avgHueShift) { "平均色相偏移应在场" }
        assertEquals(expectedAvgHue, avgHueShift, 1e-9)

        assertEquals(2, snap.gradeSamples[gold.name])
        assertEquals(1, snap.gradeSamples[copper.name])
    }

    /** 补充 空统计全零，均值 / 峰值为空，采样表为空。 */
    @Test
    fun `empty stats are all zero with no averages or peak`() {
        val snap = MetalStats.Empty
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.grazingCount)
        assertEquals(0, snap.cappedCount)
        assertEquals(0, snap.excessCount)
        assertNull(snap.avgReflectivity)
        assertNull(snap.maxSpecular)
        assertNull(snap.avgHueShift)
        assertTrue(snap.gradeSamples.isEmpty())
    }
}
