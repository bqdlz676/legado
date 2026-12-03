package io.legado.app.core.text.layout.inkbleed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨洇扩散单测：非法规格、参数钳制、浓墨收口、淡墨分级半径、单位核、各向异性核形、
 * 几何非法兜底、边缘夹取、能量守恒回补、增益钳制与空场、统计对账。
 * 纯 JVM 夹具，不读资产、不联网，不引用兄弟包。
 */
class InkBleedTest {

    private fun spec(
        radiusPx: Double = 3.0,
        anisotropy: Double = 1.0,
        dryWeight: Double = 0.5,
        wetWeight: Double = 0.5,
    ) = BleedSpec.create(radiusPx, anisotropy, dryWeight, wetWeight)

    // ① radiusPx ≤0 判 invalid：0 与负值都非法；非法规格不扩散、原样取场、不抛。
    @Test
    fun `non positive radius judged invalid and no diffusion`() {
        assertTrue(spec(radiusPx = 0.0).invalid)
        assertTrue(spec(radiusPx = -2.0).invalid)
        assertFalse(spec(radiusPx = 3.0).invalid)

        val bad = spec(radiusPx = 0.0)
        val field = listOf(0.2, 0.5, 0.8, 0.3)
        val kernel = Kernel.kernel(bad, ink = 0.5)
        assertTrue(kernel.identity)
        val result = Convolve.convolve(field, kernel, width = 2, height = 2)
        assertFalse(result.invalid)
        assertEquals(field, result.field)
    }

    // ② anisotropy / dryWeight / wetWeight 越界钳制标 clamped；合法参数不标。
    @Test
    fun `out of range weights clamped and flagged`() {
        val aniHigh = spec(anisotropy = 5.0)
        assertTrue(aniHigh.clamped)
        assertEquals(4.0, aniHigh.anisotropy, 1e-9)

        val aniLow = spec(anisotropy = 0.2)
        assertTrue(aniLow.clamped)
        assertEquals(1.0, aniLow.anisotropy, 1e-9)

        val dryHigh = spec(dryWeight = 1.5)
        assertTrue(dryHigh.clamped)
        assertEquals(1.0, dryHigh.dryWeight, 1e-9)

        val dryLow = spec(dryWeight = -0.3)
        assertTrue(dryLow.clamped)
        assertEquals(0.0, dryLow.dryWeight, 1e-9)

        val wetHigh = spec(wetWeight = 2.0)
        assertTrue(wetHigh.clamped)
        assertEquals(1.0, wetHigh.wetWeight, 1e-9)

        val wetLow = spec(wetWeight = -1.0)
        assertTrue(wetLow.clamped)
        assertEquals(0.0, wetLow.wetWeight, 1e-9)

        val ok = spec(anisotropy = 2.0, dryWeight = 0.4, wetWeight = 0.6)
        assertFalse(ok.clamped)
    }

    // ③ 浓墨（ink ≥ dryWeight）半径压 0 标 dry；阈值边界同属浓墨。
    @Test
    fun `dense ink radius zero and flagged dry`() {
        val s = spec(dryWeight = 0.5)
        val dense = s.radiusFor(0.7)
        assertTrue(dense.dry)
        assertEquals(0.0, dense.radiusPx, 1e-9)

        val edge = s.radiusFor(0.5)
        assertTrue(edge.dry)
        assertEquals(0.0, edge.radiusPx, 1e-9)
    }

    // ④ 淡墨半径按 (1−ink) 线性放大，且不超过 radiusPx。
    @Test
    fun `light ink radius scales by one minus ink and capped`() {
        val s = spec(radiusPx = 4.0, dryWeight = 0.5)
        val fresh = s.radiusFor(0.0)
        assertFalse(fresh.dry)
        assertEquals(4.0, fresh.radiusPx, 1e-9)

        val mid = s.radiusFor(0.25)
        assertFalse(mid.dry)
        assertEquals(3.0, mid.radiusPx, 1e-9)
        assertTrue(mid.radiusPx <= 4.0 + 1e-12)

        // ink 越界钳 0..1 标 clamped；钳到 1.0 后落入浓墨分支，半径收口 0。
        val bad = s.radiusFor(1.7)
        assertTrue(bad.clamped)
        assertTrue(bad.dry)
        assertEquals(0.0, bad.radiusPx, 1e-9)
    }

    // ⑤ 半径 0 返 1×1 单位核标 identity。
    @Test
    fun `zero radius yields one by one identity kernel`() {
        val s = spec()
        val dense = Kernel.kernel(s, ink = 0.9)
        assertTrue(dense.identity)
        assertEquals(1, dense.size)
        assertEquals(1.0, dense.weights.single(), 1e-9)

        val bad = Kernel.kernel(spec(radiusPx = 0.0), ink = 0.2)
        assertTrue(bad.identity)
        assertEquals(1, bad.size)
    }

    // ⑥ 核权重和恰为 1（容差内）；各向异性使 x 向（横向）邻居权重大于同距纵向邻居。
    @Test
    fun `kernel weights sum to one and anisotropy favors x`() {
        val s = spec(radiusPx = 2.0, anisotropy = 4.0)
        val k = Kernel.kernel(s, ink = 0.2)
        assertFalse(k.identity)
        assertEquals(1.0, k.weights.sum(), 1e-6)

        val half = k.size / 2
        val horizontal = k.at(half + 1, half)
        val vertical = k.at(half, half + 1)
        assertTrue(horizontal > vertical)
    }

    // ⑦ 场长与宽高不匹配（或宽高 ≤0）判 invalid，原样返原场不抛。
    @Test
    fun `field size mismatch judged invalid and returned as-is`() {
        val field = listOf(0.1, 0.2, 0.3, 0.4, 0.5, 0.6)
        val k = Kernel.kernel(spec(), ink = 0.2)

        val mismatch = Convolve.convolve(field, k, width = 3, height = 3)
        assertTrue(mismatch.invalid)
        assertEquals(field, mismatch.field)

        val zeroW = Convolve.convolve(field, k, width = 0, height = 2)
        assertTrue(zeroW.invalid)
        assertEquals(field, zeroW.field)

        val zeroH = Convolve.convolve(field, k, width = 3, height = 0)
        assertTrue(zeroH.invalid)
        assertEquals(field, zeroH.field)
    }

    // ⑧ 边缘夹取不向内塌陷：同一场走夹取时，边缘值不低于补零参考卷积的边缘值。
    @Test
    fun `edge clamping does not collapse inward`() {
        val w = 4
        val h = 4
        // 外圈 0.8、内芯 0.2：补零会把外圈向外拉低，夹取则复制外圈值。
        val field = List(w * h) { i ->
            val x = i % w
            val y = i / w
            if (x == 0 || x == w - 1 || y == 0 || y == h - 1) 0.8 else 0.2
        }
        val k = Kernel.kernel(spec(anisotropy = 1.0), ink = 0.2)

        val clamped = Convolve.convolve(field, k, w, h)
        assertFalse(clamped.invalid)
        assertTrue(clamped.clampedEdge)

        val zeroPadded = zeroPadConvolve(field, k, w, h)
        val border = listOf(0, w - 1, w, 2 * w - 1, 3 * w, w * h - 1)
        for (i in border) {
            assertTrue(
                "边缘下标 $i 夹取值 ${clamped.field[i]} 不应低于补零值 ${zeroPadded[i]}",
                clamped.field[i] >= zeroPadded[i] - 1e-9,
            )
        }
    }

    // ⑨ 扩散后总能量与输入一致（容差内）；权重和不足的核超差标 leak 并按比例回补一次。
    @Test
    fun `energy conserved and leak backfills once`() {
        val field = List(9) { 1.0 }
        val balanced = Kernel.kernel(spec(), ink = 0.2)
        val ok = Convolve.convolve(field, balanced, 3, 3)
        assertFalse(ok.leak)
        assertEquals(field.sum(), ok.field.sum(), 1e-6 * field.size)

        // 手工构造和为 0.5 的欠权核：首轮能量漏一半，回补后总量回到输入。
        val weakWeights = List(9) { 0.5 / 9.0 }
        val weak = Kernel2D(size = 3, weights = weakWeights, identity = false, denorm = false)
        val leaked = Convolve.convolve(field, weak, 3, 3)
        assertTrue(leaked.leak)
        assertEquals(field.sum(), leaked.field.sum(), 1e-6 * field.size)
        leaked.field.forEach { assertTrue(it in 0.0..1.0) }
    }

    // ⑩ 增益输出全在 0..1；全 0 场标 empty 原样返回。
    @Test
    fun `gain output clamped and all zero field flagged empty`() {
        val mixed = listOf(0.0, 0.3, 0.5, 0.8, 1.0, 1.2, Double.NaN)
        val g = InkGain.gain(mixed, spec())
        assertFalse(g.empty)
        g.field.forEach { assertTrue(it in 0.0..1.0) }

        val zeros = listOf(0.0, 0.0, 0.0, 0.0)
        val empty = InkGain.gain(zeros, spec())
        assertTrue(empty.empty)
        assertEquals(zeros, empty.field)
    }

    // ⑪ 统计与输入逐项对账：尺寸、八类计数、均值、能量进出、最大单点变化。
    @Test
    fun `stats match input fields and marks`() {
        val before = listOf(0.2, 0.4, 0.6, 0.8)
        val after = listOf(0.25, 0.35, 0.55, 0.75)
        val marks = BleedMarks(
            invalid = 1,
            clamped = 2,
            dry = 3,
            identity = 1,
            denorm = 1,
            clampedEdge = 2,
            leak = 1,
            empty = 1,
        )
        val stats = BleedStats.of(before, after, width = 2, height = 2, marks = marks)

        assertEquals(2, stats.width)
        assertEquals(2, stats.height)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.clampedCount)
        assertEquals(3, stats.dryCount)
        assertEquals(1, stats.identityCount)
        assertEquals(1, stats.denormCount)
        assertEquals(2, stats.clampedEdgeCount)
        assertEquals(1, stats.leakCount)
        assertEquals(1, stats.emptyCount)
        assertEquals(0.5, stats.averageInkBefore, 1e-9)
        assertEquals(0.475, stats.averageInkAfter, 1e-9)
        assertEquals(2.0, stats.energyIn, 1e-9)
        assertEquals(1.9, stats.energyOut, 1e-9)
        assertEquals(0.05, stats.maxPointChange, 1e-9)
    }

    /** 补零参考卷积：越界采样按 0 计，仅作 ⑧ 与夹取路径对照，不进生产件。 */
    private fun zeroPadConvolve(field: List<Double>, kernel: Kernel2D, w: Int, h: Int): List<Double> {
        val side = kernel.size
        val half = side / 2
        return List(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            var acc = 0.0
            for (ky in 0 until side) {
                for (kx in 0 until side) {
                    val sx = x + kx - half
                    val sy = y + ky - half
                    val v = if (sx in 0 until w && sy in 0 until h) field[sy * w + sx] else 0.0
                    acc += kernel.weights[ky * side + kx] * v
                }
            }
            acc.coerceIn(0.0, 1.0)
        }
    }
}
