package io.legado.app.core.text.layout.dither

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 抖动内核单测：阶数钳制、矩阵唯一性与值域、量化非法 / 钳制 / 输出钳位、
 * 零强度等价无抖动、区域开关、未知区域关闭、接缝连续判定、统计对账。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class DitherKernelTest {

    /** ① order 越界钳制标 clamped：低于 1 钳到 1，高于 4 钳到 4。 */
    @Test
    fun `order out of range is clamped and marked`() {
        val low = BayerMatrix.matrix(0)
        assertTrue(low.clamped)
        assertEquals(BayerMatrix.MIN_ORDER, low.order)
        assertEquals(2, low.size)

        val high = BayerMatrix.matrix(9)
        assertTrue(high.clamped)
        assertEquals(BayerMatrix.MAX_ORDER, high.order)
        assertEquals(16, high.size)

        val inRange = BayerMatrix.matrix(2)
        assertFalse(inRange.clamped)
        assertEquals(2, inRange.order)
    }

    /** ② 矩阵元素去重后数量等于 n²。 */
    @Test
    fun `matrix holds n squared distinct elements`() {
        for (order in 1..4) {
            val m = BayerMatrix.matrix(order)
            assertFalse(m.invalid)
            assertEquals(m.size * m.size, m.distinctCount)
            assertEquals(m.size * m.size, m.domain)
        }
    }

    /** ③ 矩阵值域为 0..n²−1。 */
    @Test
    fun `matrix values stay in zero to n squared minus one`() {
        for (order in 1..4) {
            val m = BayerMatrix.matrix(order)
            val upper = m.domain - 1
            m.values.flatten().forEach { v ->
                assertTrue("${v} 应在 0..$upper", v in 0..upper)
            }
        }
    }

    /** ④ levels <2 判 invalid，原样回退通道值。 */
    @Test
    fun `levels below two are invalid and fall back`() {
        val result = Quantize.quantize(128, levels = 1, matrixValue = 4, strength = 1.0)
        assertTrue(result.invalid)
        assertEquals(128, result.channel)
        assertEquals(0.0, result.ditherAmount, 1e-9)
    }

    /** ⑤ matrixValue 越界钳制标 clamped。 */
    @Test
    fun `matrix value out of range is clamped and marked`() {
        val low = Quantize.quantize(128, levels = 4, matrixValue = -7, strength = 0.5)
        assertTrue(low.clamped)
        assertTrue(low.channel in 0..255)

        val high = Quantize.quantize(128, levels = 4, matrixValue = 999, strength = 0.5)
        assertTrue(high.clamped)
        assertTrue(high.channel in 0..255)
    }

    /** ⑥ strength 越界钳制标 clamped。 */
    @Test
    fun `strength out of range is clamped and marked`() {
        val low = Quantize.quantize(128, levels = 4, matrixValue = 4, strength = -0.3)
        assertTrue(low.clamped)
        assertEquals(0.0, low.strength, 1e-9)

        val high = Quantize.quantize(128, levels = 4, matrixValue = 4, strength = 1.8)
        assertTrue(high.clamped)
        assertEquals(1.0, high.strength, 1e-9)
    }

    /** ⑦ 输出钳在 0..255。 */
    @Test
    fun `output channel is clamped to zero to 255`() {
        val below = Quantize.quantize(-50, levels = 4, matrixValue = 0, strength = 1.0)
        assertTrue(below.channel in 0..255)
        assertEquals(0, below.channel)

        val above = Quantize.quantize(300, levels = 4, matrixValue = 255, strength = 1.0)
        assertTrue(above.channel in 0..255)
        assertEquals(255, above.channel)
    }

    /** ⑧ strength 为 0 时量化结果等于未抖动量化，且与矩阵阈值无关。 */
    @Test
    fun `zero strength equals undithered quantization`() {
        val levels = 8
        val channel = 150
        val step = 255.0 / (levels - 1)
        val undithered = Math.round(channel / 255.0 * (levels - 1)).toInt().coerceIn(0, levels - 1)
        val expected = Math.round(undithered * step).coerceIn(0, 255).toInt()

        val a = Quantize.quantize(channel, levels, matrixValue = 0, strength = 0.0)
        val b = Quantize.quantize(channel, levels, matrixValue = 255, strength = 0.0)
        assertFalse(a.invalid)
        assertFalse(a.clamped)
        assertEquals(expected, a.channel)
        assertEquals(expected, b.channel)
    }

    /** ⑨ 正文区域关闭抖动，渐变区域开启。 */
    @Test
    fun `body text is off and gradient is on`() {
        val body = DitherGate.gate(Region.BODY_TEXT, ContentKind.TEXT)
        assertFalse(body.enabled)
        assertEquals(GateStatus.OFF, body.status)

        val gradient = DitherGate.gate(Region.GRADIENT, ContentKind.GRADIENT)
        assertTrue(gradient.enabled)
        assertEquals(GateStatus.ON, gradient.status)

        val image = DitherGate.gate(Region.IMAGE, ContentKind.IMAGE)
        assertTrue(image.enabled)
        assertEquals(GateStatus.ON, image.status)
    }

    /** ⑩ 未知区域默认关闭并标 unknown。 */
    @Test
    fun `unknown region defaults off and marked unknown`() {
        val unknown = DitherGate.gate(Region.UNKNOWN, ContentKind.UNKNOWN)
        assertFalse(unknown.enabled)
        assertEquals(GateStatus.UNKNOWN, unknown.status)
    }

    /** ⑪ seam 校验对连续矩阵给 seamless；边界跳变矩阵判 seam 并给最大跳变。 */
    @Test
    fun `continuous matrix is seamless and broken seam reports max jump`() {
        val continuous = listOf(
            listOf(1, 1, 1),
            listOf(2, 2, 2),
            listOf(1, 1, 1),
        )
        val ok = SeamCheck.seam(continuous)
        assertEquals(SeamStatus.SEAMLESS, ok.status)
        assertEquals(0, ok.maxJump)

        val broken = listOf(
            listOf(0, 2),
            listOf(9, 3),
        )
        val bad = SeamCheck.seam(broken)
        assertEquals(SeamStatus.SEAM, bad.status)
        assertTrue(bad.maxJump > 0)
        assertEquals(bad.maxJump, maxOf(bad.horizontalJump, bad.verticalJump))
    }

    /** 补充 统计与输入一致：五类标记、阶数、色阶、平均抖动量、开启区域逐项对账。 */
    @Test
    fun `stats match recorded inputs`() {
        val stats = DitherStats()
        stats.recordMatrix(BayerMatrix.matrix(0)) // clamped
        stats.recordQuantize(Quantize.quantize(128, levels = 1, matrixValue = 4, strength = 1.0)) // invalid
        stats.recordQuantize(Quantize.quantize(128, levels = 4, matrixValue = 999, strength = 0.5)) // clamped
        stats.recordGate(DitherGate.gate(Region.UNKNOWN, ContentKind.UNKNOWN)) // unknown
        stats.recordGate(DitherGate.gate(Region.GRADIENT, ContentKind.GRADIENT)) // enabled
        stats.recordSeam(SeamCheck.seam(listOf(listOf(1, 1), listOf(1, 1)))) // seamless

        val snap = stats.snapshot()
        assertEquals(1, snap.invalidCount)
        assertEquals(2, snap.clampedCount)
        assertEquals(1, snap.unknownCount)
        assertEquals(0, snap.seamCount)
        assertEquals(1, snap.seamlessCount)
        assertEquals(BayerMatrix.MIN_ORDER, snap.lastMatrixOrder)
        assertEquals(4, snap.lastLevels)
        assertEquals(1, snap.enabledRegionCount)
        assertNotNull(snap.avgDitherAmount)
    }

    /** 补充 空统计全零，阶数 / 色阶 / 均值为空。 */
    @Test
    fun `empty stats are all zero with no order levels or average`() {
        val snap = DitherStats.Empty
        assertEquals(0, snap.invalidCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.unknownCount)
        assertEquals(0, snap.seamCount)
        assertEquals(0, snap.seamlessCount)
        assertEquals(0, snap.enabledRegionCount)
        assertNull(snap.lastMatrixOrder)
        assertNull(snap.lastLevels)
        assertNull(snap.avgDitherAmount)
    }
}
