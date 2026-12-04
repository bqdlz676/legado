package io.legado.app.core.render.glow2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高斯核 / 卷积单测。
 * 三线齐备：正常（归一、对称、长度对齐）、边界（半径 0、空源、全零源、单边元素）、
 * 非法（半径超上限、sigma=0 / 负 / 极小）。单测只写不跑，留云端 CI 执行。
 */
class Glow2Test {

    // —— 核 Kernel2 ——

    /** 正常：权重归一化，和为 1，长度 2r+1。 */
    @Test
    fun `normal kernel weights sum to one`() {
        val k = Kernel2.kernel(radius = 2, sigma = 1.0)
        assertEquals(5, k.weights.size)
        assertFalse(k.capped)
        assertFalse(k.degenerate)
        assertEquals(1.0, k.weights.sum(), 1e-9)
    }

    /** 边界：半径 0 时核长 1，权重为 1.0。 */
    @Test
    fun `zero radius yields unit weight`() {
        val k = Kernel2.kernel(radius = 0, sigma = 1.0)
        assertEquals(1, k.weights.size)
        assertEquals(1.0, k.weights[0], 1e-9)
    }

    /** 非法：半径超上限 64，截顶到 64 并标 capped。 */
    @Test
    fun `radius over cap is capped at 64`() {
        val k = Kernel2.kernel(radius = 100, sigma = 1.0)
        assertTrue(k.capped)
        assertEquals(64, k.radius)
        assertEquals(129, k.weights.size)
    }

    /** 非法：sigma=0 回退 1.0，不除零。 */
    @Test
    fun `zero sigma falls back to one`() {
        val k = Kernel2.kernel(radius = 2, sigma = 0.0)
        assertFalse(k.degenerate)
        assertEquals(1.0, k.weights.sum(), 1e-9)
    }

    /** 非法：sigma 为负同样回退 1.0。 */
    @Test
    fun `negative sigma falls back to one`() {
        val k = Kernel2.kernel(radius = 2, sigma = -3.0)
        assertFalse(k.degenerate)
        assertEquals(1.0, k.weights.sum(), 1e-9)
    }

    /** 正常：高斯核关于中心对称。 */
    @Test
    fun `kernel weights are symmetric`() {
        val k = Kernel2.kernel(radius = 3, sigma = 1.5)
        val n = k.weights.size
        for (i in 0 until n) {
            assertEquals(k.weights[i], k.weights[n - 1 - i], 1e-12)
        }
    }

    // —— 卷积 Spread2 ——

    /** 正常：输出长度与源数组一致。 */
    @Test
    fun `spread output length matches source`() {
        val k = Kernel2.kernel(radius = 2, sigma = 1.0)
        val r = Spread2().spread(doubleArrayOf(1.0, 2.0, 3.0, 4.0), k)
        assertEquals(4, r.values.size)
    }

    /** 边界：单边元素源边缘钳位取最近样本，不越界、不抛异常。 */
    @Test
    fun `spread clamps edges without out of bounds`() {
        val k = Kernel2.kernel(radius = 3, sigma = 1.0)
        val r = Spread2().spread(doubleArrayOf(3.0), k)
        assertEquals(1, r.values.size)
        assertEquals(3.0, r.values[0], 1e-9)
    }

    /** 边界：空源返空结果，能量保比记 1.0。 */
    @Test
    fun `spread empty source returns empty ratio one`() {
        val k = Kernel2.kernel(radius = 2, sigma = 1.0)
        val r = Spread2().spread(DoubleArray(0), k)
        assertTrue(r.values.isEmpty())
        assertEquals(1.0, r.energyRatio, 1e-9)
    }

    /** 边界：全零源能量为 0，保比记 1.0，不把 0/0 算成 NaN。 */
    @Test
    fun `spread all zero source ratio one no divide zero`() {
        val k = Kernel2.kernel(radius = 2, sigma = 1.0)
        val r = Spread2().spread(doubleArrayOf(0.0, 0.0, 0.0), k)
        assertEquals(1.0, r.energyRatio, 1e-9)
        r.values.forEach { assertFalse(it.isNaN()) }
    }

    /** 正常：平坦源卷积后能量保比为有限正数。 */
    @Test
    fun `spread ratio finite for flat source`() {
        val k = Kernel2.kernel(radius = 2, sigma = 1.0)
        val r = Spread2().spread(doubleArrayOf(1.0, 1.0, 1.0, 1.0, 1.0), k)
        assertTrue(r.energyRatio > 0.0)
        assertFalse(r.energyRatio.isNaN())
        assertFalse(r.energyRatio.isInfinite())
    }

    /** 正常：截顶半径的卷积计入画像 cappedRadius。 */
    @Test
    fun `capped radius recorded in glow stats`() {
        val recorder = GlowStats2Recorder()
        val k = Kernel2.kernel(radius = 100, sigma = 1.0)
        Spread2(recorder).spread(doubleArrayOf(1.0, 2.0, 3.0), k)
        val s = recorder.snapshot()
        assertEquals(1L, s.convolutions)
        assertEquals(1L, s.cappedRadius)
    }

    /** 正常：平均能量保比为各次卷积保比均值。 */
    @Test
    fun `average energy ratio snapshot`() {
        val recorder = GlowStats2Recorder()
        recorder.record(capped = false, degenerate = false, energyRatio = 0.8)
        recorder.record(capped = false, degenerate = false, energyRatio = 1.2)
        assertEquals(1.0, recorder.snapshot().averageEnergyRatio, 1e-9)
    }

    /** 边界：空快照四项归零。 */
    @Test
    fun `glow stats empty zeroed`() {
        val s = GlowStats2.Empty
        assertEquals(0L, s.convolutions)
        assertEquals(0L, s.cappedRadius)
        assertEquals(0L, s.degenerates)
        assertEquals(0.0, s.averageEnergyRatio, 1e-9)
    }

    /** 非法：sigma 极小时核权重仍为有限值，不下溢成 NaN/Inf。 */
    @Test
    fun `tiny sigma keeps finite weights`() {
        val k = Kernel2.kernel(radius = 2, sigma = 1e-9)
        k.weights.forEach {
            assertFalse(it.isNaN())
            assertFalse(it.isInfinite())
        }
    }
}
