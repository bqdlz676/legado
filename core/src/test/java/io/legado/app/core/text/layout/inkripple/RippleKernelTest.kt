package io.legado.app.core.text.layout.inkripple

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨滴波纹内核单测：非法寿命、半径钳制、sqrt 外扩、出生前收口、指数钳制、
 * 不透明度升降、峰值钳制、过寿归零、未越界原环、边缘镜像与上限、统计对账。
 * 纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class RippleKernelTest {

    private fun ripple(
        cx: Double = 50.0,
        cy: Double = 50.0,
        bornMs: Long = 0L,
        lifeMs: Long = 1000L,
        maxRadiusPx: Double = 100.0,
        seed: Long = 0L,
    ) = Ripple.create(cx, cy, bornMs, lifeMs, maxRadiusPx, seed)

    // ① lifeMs ≤0 判 invalid：0 与负值都非法；正寿命不非法。
    @Test
    fun `lifeMs non positive judged invalid`() {
        assertTrue(ripple(lifeMs = 0L).invalid)
        assertTrue(ripple(lifeMs = -5L).invalid)
        assertFalse(ripple(lifeMs = 100L).invalid)
    }

    // ② maxRadius ≤0 钳到 1 并标 clamped；正常半径不标。
    @Test
    fun `non positive max radius clamped and flagged`() {
        val zero = ripple(maxRadiusPx = 0.0)
        assertTrue(zero.clamped)
        assertEquals(1.0, zero.maxRadiusPx, 1e-9)

        val negative = ripple(maxRadiusPx = -3.0)
        assertTrue(negative.clamped)
        assertEquals(1.0, negative.maxRadiusPx, 1e-9)

        val normal = ripple(maxRadiusPx = 100.0)
        assertFalse(normal.clamped)
    }

    // ③ 半径按 sqrt 曲线：progress 0.25 时半径为最大半径的 0.5 倍。
    @Test
    fun `radius follows square root curve`() {
        val r = ripple(bornMs = 0L, lifeMs = 1000L, maxRadiusPx = 100.0)
        val result = RadiusCurve.radiusAt(r, nowMs = 250L)
        assertEquals(50.0, result.radiusPx, 1e-9)
        assertFalse(result.clamped)
    }

    // ④ nowMs 早于 bornMs：半径返 0 并标 clamped。
    @Test
    fun `before birth radius zero and clamped`() {
        val r = ripple(bornMs = 500L, lifeMs = 1000L, maxRadiusPx = 100.0)
        val result = RadiusCurve.radiusAt(r, nowMs = 100L)
        assertEquals(0.0, result.radiusPx, 1e-9)
        assertTrue(result.clamped)
    }

    // ⑤ 指数越 (0,1] 钳制标 clamped；合法指数不标。
    @Test
    fun `exponent out of range clamped and flagged`() {
        val r = ripple()
        assertTrue(RadiusCurve.radiusAt(r, 250L, exponent = 2.0).clamped)
        assertTrue(RadiusCurve.radiusAt(r, 250L, exponent = -0.2).clamped)
        assertFalse(RadiusCurve.radiusAt(r, 250L, exponent = 0.5).clamped)
    }

    // ⑥ alpha 先升后降：起点 0、峰值处满幅、中段回落、终点 0。
    @Test
    fun `alpha rises then falls to zero`() {
        val r = ripple(bornMs = 0L, lifeMs = 1000L)
        assertEquals(0.0, AlphaCurve.alphaAt(r, 0L, peak = 0.2).alpha, 1e-9)
        assertEquals(1.0, AlphaCurve.alphaAt(r, 200L, peak = 0.2).alpha, 1e-9)
        assertEquals(0.625, AlphaCurve.alphaAt(r, 500L, peak = 0.2).alpha, 1e-9)
        assertEquals(0.0, AlphaCurve.alphaAt(r, 1000L, peak = 0.2).alpha, 1e-9)
    }

    // ⑦ peak 越 [0,1] 钳制标 clamped；合法峰值不标。
    @Test
    fun `peak out of range clamped and flagged`() {
        val r = ripple()
        assertTrue(AlphaCurve.alphaAt(r, 200L, peak = 1.5).clamped)
        assertTrue(AlphaCurve.alphaAt(r, 200L, peak = -0.3).clamped)
        assertFalse(AlphaCurve.alphaAt(r, 200L, peak = 0.2).clamped)
    }

    // ⑧ progress 超 1（已过寿）：alpha 为 0。
    @Test
    fun `alpha zero after lifetime exceeded`() {
        val r = ripple(bornMs = 0L, lifeMs = 1000L)
        assertEquals(0.0, AlphaCurve.alphaAt(r, 1200L).alpha, 1e-9)
    }

    // ⑨ 未越界：只返原环，中心与半径不变。
    @Test
    fun `inside bounds returns original ring only`() {
        val r = ripple(cx = 50.0, cy = 50.0, maxRadiusPx = 20.0)
        val result = EdgeReflect.reflect(r, boundsW = 100.0, boundsH = 100.0)
        assertFalse(result.capped)
        assertEquals(1, result.rings.size)
        val ring = result.rings[0]
        assertEquals(50.0, ring.cx, 1e-9)
        assertEquals(50.0, ring.cy, 1e-9)
        assertEquals(20.0, ring.radiusPx, 1e-9)
    }

    // ⑩ 越界产生镜像环且不超镜像上限；上限为 0 时截断标 capped。
    @Test
    fun `out of bounds produces mirrors within cap`() {
        val r = ripple(cx = 10.0, cy = 50.0, maxRadiusPx = 30.0)
        val result = EdgeReflect.reflect(r, boundsW = 100.0, boundsH = 100.0)
        assertFalse(result.capped)
        assertEquals(2, result.rings.size)
        val mirror = result.rings[1]
        assertEquals(-10.0, mirror.cx, 1e-9)
        assertEquals(50.0, mirror.cy, 1e-9)
        assertEquals(30.0, mirror.radiusPx, 1e-9)
        assertTrue(result.rings.size <= 1 + EdgeReflect.DEFAULT_MAX_MIRRORS)

        val capped = EdgeReflect.reflect(r, 100.0, 100.0, maxMirrors = 0)
        assertTrue(capped.capped)
        assertEquals(1, capped.rings.size)
    }

    // ⑪ 统计与输入逐项对账：存活数、三段计数、均值、最大半径、平均不透明度、反射环总数。
    @Test
    fun `stats match input samples`() {
        val alive = listOf(ripple(), ripple(cx = 80.0, cy = 20.0))
        val samples = listOf(
            RippleSample(radiusPx = 40.0, alpha = 0.5, ringCount = 2),
            RippleSample(radiusPx = 60.0, alpha = 0.9, ringCount = 3),
        )
        val stats = RippleStats.of(
            alive = alive,
            samples = samples,
            invalidCount = 1,
            clampedCount = 2,
            cappedCount = 1,
        )
        assertEquals(2, stats.aliveCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(1, stats.cappedCount)
        assertEquals(50.0, stats.averageRadiusPx, 1e-9)
        assertEquals(60.0, stats.maxRadiusPx, 1e-9)
        assertEquals(0.7, stats.averageAlpha, 1e-9)
        assertEquals(5, stats.reflectedRings)
    }
}
