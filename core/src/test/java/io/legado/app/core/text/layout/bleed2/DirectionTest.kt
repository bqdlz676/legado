package io.legado.app.core.text.layout.bleed2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纤维走向单测：角度归一回环、越界钳制、非有限兜底、椭圆两轴长短比。
 * 纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class DirectionTest {

    // ⑨ 合法区间内角标 normalized；越界先归一标 clamped；非有限归 0 标 assumed / invalid。
    @Test
    fun `angle normalized clamped and assumed branches`() {
        val inside = DirectionResult.direction(grainAngleDeg = 90.0, radiusPx = 5.0)
        assertTrue(inside.normalized)
        assertFalse(inside.clamped)
        assertFalse(inside.assumed)
        assertFalse(inside.invalid)

        val over = DirectionResult.direction(grainAngleDeg = 200.0, radiusPx = 5.0)
        assertEquals(20.0, over.angleDeg, 1e-9)
        assertTrue(over.clamped)
        assertFalse(over.normalized)

        val under = DirectionResult.direction(grainAngleDeg = -30.0, radiusPx = 5.0)
        assertEquals(150.0, under.angleDeg, 1e-9)
        assertTrue(under.clamped)

        val nonFinite = DirectionResult.direction(grainAngleDeg = Double.NaN, radiusPx = 5.0)
        assertTrue(nonFinite.invalid)
        assertTrue(nonFinite.assumed)
        assertEquals(0.0, nonFinite.angleDeg, 1e-9)
    }

    // ⑩ 长轴沿纤维 = 半径 ×1，短轴垂直纤维 = 半径 ×0.6。
    @Test
    fun `ellipse axes follow one to zero point six ratio`() {
        val result = DirectionResult.direction(grainAngleDeg = 30.0, radiusPx = 5.0)
        assertEquals(5.0, result.longAxisPx, 1e-9)
        assertEquals(3.0, result.shortAxisPx, 1e-9)
    }

    // 半径非有限或负值兜底 0，不出负轴 / 非有限轴。
    @Test
    fun `invalid radius falls back to zero axes`() {
        val result = DirectionResult.direction(grainAngleDeg = 30.0, radiusPx = -2.0)
        assertEquals(0.0, result.longAxisPx, 1e-9)
        assertEquals(0.0, result.shortAxisPx, 1e-9)
    }
}
