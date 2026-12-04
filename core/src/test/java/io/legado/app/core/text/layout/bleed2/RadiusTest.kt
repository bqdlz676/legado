package io.legado.app.core.text.layout.bleed2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 洇散半径单测：字号×吸收×粘度、系数越界钳回、一成二上限、非法字号、不可辨小半径。
 * 纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class RadiusTest {

    // ④ 半径按字号 × 吸收系数 × 粘度系数计算，未触上限时原样返回。
    @Test
    fun `radius is char size times absorb times viscosity`() {
        val result = RadiusResult.radius(charSizePx = 10.0, paperAbsorb = 0.2, inkViscosity = 0.2)
        assertEquals(0.4, result.radiusPx, 1e-9)
        assertFalse(result.capped)
        assertFalse(result.clamped)
        assertFalse(result.invalid)
    }

    // ⑤ 吸收与粘度越 [0,1] 钳回并标 clamped；合法系数不标。
    @Test
    fun `absorb and viscosity out of range clamped and flagged`() {
        val high = RadiusResult.radius(10.0, paperAbsorb = 1.6, inkViscosity = 1.5)
        assertTrue(high.clamped)
        assertFalse(high.invalid)

        val low = RadiusResult.radius(10.0, paperAbsorb = -0.3, inkViscosity = -0.1)
        assertTrue(low.clamped)
        assertEquals(0.0, low.radiusPx, 1e-9)

        val normal = RadiusResult.radius(10.0, paperAbsorb = 0.5, inkViscosity = 0.5)
        assertFalse(normal.clamped)
    }

    // ⑥ 半径超字号一成二压回上限，标 capped。
    @Test
    fun `radius above twelve percent of char size capped`() {
        val result = RadiusResult.radius(charSizePx = 10.0, paperAbsorb = 1.0, inkViscosity = 1.0)
        assertTrue(result.capped)
        assertEquals(1.2, result.radiusPx, 1e-9)
    }

    // ⑦ charSizePx ≤0 判 invalid 返 0；非有限字号同样非法。
    @Test
    fun `non positive char size judged invalid and returns zero`() {
        val zero = RadiusResult.radius(charSizePx = 0.0, paperAbsorb = 0.5, inkViscosity = 0.5)
        assertTrue(zero.invalid)
        assertEquals(0.0, zero.radiusPx, 1e-9)

        val negative = RadiusResult.radius(charSizePx = -4.0, paperAbsorb = 0.5, inkViscosity = 0.5)
        assertTrue(negative.invalid)
        assertEquals(0.0, negative.radiusPx, 1e-9)
    }

    // ⑧ 半径小于 0.1px 标 invisible：小于半像素的洇看不见，等于没做。
    @Test
    fun `radius below tenth pixel flagged invisible`() {
        val result = RadiusResult.radius(charSizePx = 10.0, paperAbsorb = 0.01, inkViscosity = 0.01)
        assertTrue(result.invisible)
        assertFalse(result.invalid)

        val visible = RadiusResult.radius(charSizePx = 10.0, paperAbsorb = 0.5, inkViscosity = 0.5)
        assertFalse(visible.invisible)
    }
}
