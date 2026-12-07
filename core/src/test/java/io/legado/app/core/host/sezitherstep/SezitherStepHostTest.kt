package io.legado.app.core.host.sezitherstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * 瑟声五阶宿主测试：覆盖五声正声、边界等值归属、非法入参、幂等、空态。
 * 等值归属口径：左闭右开，测试直接从边界表取界点比值，避免硬编码音分误差。
 */
class SezitherStepHostTest {

    private fun host() = SezitherStepHost()

    @Test
    fun `宫音比值一落宫`() {
        val result = host().classify(1.0)
        assertTrue(result.ok)
        assertEquals(SezitherStepHost.DEGREE_GONG, result.degree)
    }

    @Test
    fun `商音比值落商`() {
        val result = host().classify(9.0 / 8.0)
        assertTrue(result.ok)
        assertEquals(SezitherStepHost.DEGREE_SHANG, result.degree)
    }

    @Test
    fun `角音比值角落角`() {
        val result = host().classify(5.0 / 4.0)
        assertTrue(result.ok)
        assertEquals(SezitherStepHost.DEGREE_JIAO, result.degree)
    }

    @Test
    fun `徵音比值落徵`() {
        val result = host().classify(3.0 / 2.0)
        assertTrue(result.ok)
        assertEquals(SezitherStepHost.DEGREE_ZHI, result.degree)
    }

    @Test
    fun `羽音比值落羽`() {
        val result = host().classify(5.0 / 3.0)
        assertTrue(result.ok)
        assertEquals(SezitherStepHost.DEGREE_YU, result.degree)
    }

    @Test
    fun `比值非正返回非正错误码`() {
        val result = host().classify(0.0)
        assertTrue(!result.ok)
        assertEquals(SezitherStepHost.ERROR_RATIO_NONPOSITIVE, result.errorCode)
    }

    @Test
    fun `NaN 比值返回非有限错误码`() {
        val result = host().classify(Double.NaN)
        assertTrue(!result.ok)
        assertEquals(SezitherStepHost.ERROR_NOT_FINITE, result.errorCode)
    }

    @Test
    fun `参考音非正返回参考错误码`() {
        val result = host().classify(1.0, reference = 0.0)
        assertTrue(!result.ok)
        assertEquals(SezitherStepHost.ERROR_REF_NONPOSITIVE, result.errorCode)
    }

    @Test
    fun `边界下界等值归入本阶左闭`() {
        val shang = host().boundaryByName(SezitherStepHost.DEGREE_SHANG)!!
        val ratio = 2.0.pow(shang.lowCents / 1200.0)
        val result = host().classify(ratio)
        assertEquals(SezitherStepHost.DEGREE_SHANG, result.degree)
    }

    @Test
    fun `边界上界等值归入下一阶右开`() {
        val gong = host().boundaryByName(SezitherStepHost.DEGREE_GONG)!!
        val ratio = 2.0.pow(gong.highCents / 1200.0)
        val result = host().classify(ratio)
        assertEquals(SezitherStepHost.DEGREE_SHANG, result.degree)
    }

    @Test
    fun `同一比值两次落阶一致幂等`() {
        val first = host().classify(3.0 / 2.0)
        val second = host().classify(3.0 / 2.0)
        assertEquals(first.degree, second.degree)
        assertEquals(first.cents, second.cents, 1e-12)
    }

    @Test
    fun `空比值序列不崩`() {
        val degrees = host().sequenceDegrees(emptyList())
        assertTrue(degrees.isEmpty())
    }

    @Test
    fun `高八度与本宫同阶`() {
        val octaveUp = host().classify(2.0)
        assertEquals(SezitherStepHost.DEGREE_GONG, octaveUp.degree)
    }

    @Test
    fun `音程音分差合法返回有限值`() {
        val cents = host().intervalCents(1.0, 3.0 / 2.0)
        assertNotNull(cents)
        assertTrue(cents!! > 0.0)
    }

    @Test
    fun `音程音分差非法返回空`() {
        assertNull(host().intervalCents(-1.0, 1.0))
    }

    @Test
    fun `边界表共五阶`() {
        assertEquals(5, host().boundaries().size)
    }

    @Test
    fun `就近归阶命中目标阶`() {
        val zhi = host().boundaryByName(SezitherStepHost.DEGREE_ZHI)!!
        val center = (zhi.lowCents + zhi.highCents) / 2.0
        assertEquals(SezitherStepHost.DEGREE_ZHI, host().nearestDegree(center))
    }

    @Test
    fun `统计按阶名计数`() {
        val stats = SezitherStepStats().summarizeRatios(host(), listOf(1.0, 9.0 / 8.0, 1.0))
        assertEquals(3, stats.classified)
        assertEquals(2, stats.byDegree[SezitherStepHost.DEGREE_GONG])
    }

    @Test
    fun `纯五声判定为真`() {
        assertTrue(host().isPentatonic(listOf(1.0, 9.0 / 8.0, 5.0 / 4.0, 3.0 / 2.0, 5.0 / 3.0)))
    }

    @Test
    fun `非法比值落未定占位`() {
        val result = host().classify(-2.0)
        assertEquals(SezitherStepHost.DEGREE_INVALID, result.degree)
    }
}
