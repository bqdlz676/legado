package io.legado.app.core.host.potfigureform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 俑体形制主管测试：覆盖正常推算、边界、非法入参、幂等与空态统计。
 * 口径与 Host 一一对应：错误码不抛异常，非法输入返回确定结果对象。
 */
class PotfigureFormHostTest {

    private val host = PotfigureFormHost()

    @Test
    fun `正常输入返回成功码且耗泥量为正`() {
        val result = host.measure(24.0, 8.0, 6.0)
        assertEquals(PotfigureCode.OK, result.errorCode)
        assertTrue(result.clayConsumptionKg > 0.0)
    }

    @Test
    fun `分段模数落在一到五之间`() {
        val result = host.measure(60.0, 10.0, 10.0)
        assertTrue(result.segmentModulus in 1..5)
    }

    @Test
    fun `收缩率为正且收缩高度小于原高`() {
        val result = host.measure(30.0, 9.0, 8.0)
        assertTrue(result.shrinkageRatio > 0.0)
        assertTrue(result.shrinkHeightCm < 30.0)
    }

    @Test
    fun `俑高低于下限返回高度错误码`() {
        val result = host.measure(2.0, 8.0, 5.0)
        assertEquals(PotfigureCode.ERR_HEIGHT, result.errorCode)
    }

    @Test
    fun `俑高高于上限返回高度错误码`() {
        val result = host.measure(240.0, 8.0, 5.0)
        assertEquals(PotfigureCode.ERR_HEIGHT, result.errorCode)
    }

    @Test
    fun `肩宽越界返回肩宽错误码`() {
        val result = host.measure(24.0, 200.0, 5.0)
        assertEquals(PotfigureCode.ERR_SHOULDER, result.errorCode)
    }

    @Test
    fun `零肩宽返回肩宽错误码`() {
        val result = host.measure(24.0, 0.0, 5.0)
        assertEquals(PotfigureCode.ERR_SHOULDER, result.errorCode)
    }

    @Test
    fun `负泥料量返回泥料错误码`() {
        val result = host.measure(24.0, 8.0, -3.0)
        assertEquals(PotfigureCode.ERR_CLAY, result.errorCode)
    }

    @Test
    fun `泥料低于下限返回泥料错误码`() {
        val result = host.measure(24.0, 8.0, 0.02)
        assertEquals(PotfigureCode.ERR_CLAY, result.errorCode)
    }

    @Test
    fun `高度为 NaN 返回非有限错误码`() {
        val result = host.measure(Double.NaN, 8.0, 5.0)
        assertEquals(PotfigureCode.ERR_NON_FINITE, result.errorCode)
    }

    @Test
    fun `肩宽为无穷返回非有限错误码`() {
        val result = host.measure(24.0, Double.POSITIVE_INFINITY, 5.0)
        assertEquals(PotfigureCode.ERR_NON_FINITE, result.errorCode)
    }

    @Test
    fun `备料充足标记为真`() {
        val result = host.measure(20.0, 7.0, 30.0)
        assertTrue(result.sufficient)
    }

    @Test
    fun `备料不足标记为假`() {
        val result = host.measure(40.0, 12.0, 0.5)
        assertFalse(result.sufficient)
    }

    @Test
    fun `同一输入两次结果一致具备幂等性`() {
        val first = host.measure(26.0, 9.0, 9.0)
        val second = host.measure(26.0, 9.0, 9.0)
        assertEquals(first.errorCode, second.errorCode)
        assertEquals(first.clayConsumptionKg, second.clayConsumptionKg, 1e-9)
        assertEquals(first.segmentModulus, second.segmentModulus)
    }

    @Test
    fun `身高落在档位边界归属上一档`() {
        val small = host.measure(15.0, 7.0, 6.0)
        val medium = host.measure(30.0, 7.0, 6.0)
        assertEquals(1, small.segmentModulus)
        assertEquals(2, medium.segmentModulus)
    }

    @Test
    fun `空批统计返回零值不抛异常`() {
        val stats = PotfigureFormStats()
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.avgConsumptionKg, 1e-9)
    }

    @Test
    fun `volume gap and demand band`() {
        val ok = host.measure(24.0, 8.0, 6.0)
        assertEquals(952.32, ok.volumeProxyCm3, 1e-6)
        assertEquals(0.0, ok.clayGapKg, 1e-9)
        assertEquals(DemandBand.MEDIUM, host.demandBand(ok))

        val lack = host.measure(40.0, 12.0, 0.5)
        assertTrue(lack.clayGapKg > 0.0)
        assertEquals(DemandBand.HEAVY, host.demandBand(lack))
    }

    @Test
    fun `describe batch tiers`() {
        val ok = host.measure(24.0, 8.0, 6.0)
        assertTrue(host.describe(ok).contains("体积代理"))

        val batch = host.measureAll(
            listOf(
                PotfigureFormInput(24.0, 8.0, 6.0),
                PotfigureFormInput(40.0, 12.0, 0.5)
            )
        )
        assertEquals(2, batch.size)

        assertEquals(1, host.measure(15.0, 7.0, 6.0).segmentModulus)
        assertEquals(2, host.measure(30.0, 7.0, 6.0).segmentModulus)
        assertEquals(3, host.measure(50.0, 7.0, 6.0).segmentModulus)
        assertEquals(4, host.measure(80.0, 7.0, 6.0).segmentModulus)
        assertEquals(5, host.measure(200.0, 7.0, 6.0).segmentModulus)
    }
}
