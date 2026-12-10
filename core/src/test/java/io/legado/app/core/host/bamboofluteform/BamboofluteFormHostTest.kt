package io.legado.app.core.host.bamboofluteform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 笛管形制包测试：覆盖正常推导、区间边界、非法入参、幂等与空态。
 * 边界值 200 / 1200 / 6 / 30 / 1 / 8 均按闭区间接受，与 Host 区间判定一致。
 */
class BamboofluteFormHostTest {

    private val host = BamboofluteFormHost()

    @Test
    fun `正常形制容积为正且按圆柱公式推算`() {
        val r = host.compute(600.0, 18.0, 4.0)
        assertTrue(r.ok)
        assertTrue(r.cavityVolumeMm3 > 0.0)
        // V = π·r²·L：r=9，L=600，与公式逐项对照。
        val expected = Math.PI * 9.0 * 9.0 * 600.0
        assertEquals(expected, r.cavityVolumeMm3, 1e-6)
    }

    @Test
    fun `正常基频落在竹笛可闻低频段内`() {
        val r = host.compute(600.0, 18.0, 4.0)
        assertTrue(r.ok)
        assertTrue(r.fundamentalFrequencyHz > 80.0)
        assertTrue(r.fundamentalFrequencyHz < 1200.0)
    }

    @Test
    fun `第一孔基准点按有效长度比例取点`() {
        val r = host.compute(600.0, 18.0, 4.0)
        val effective = 600.0 + 1.22 * 18.0
        assertEquals(effective * 0.42, r.firstHoleReferenceMm, 1e-6)
    }

    @Test
    fun `外径等于内径加两倍壁厚`() {
        val r = host.compute(600.0, 18.0, 4.0)
        assertEquals(18.0 + 2.0 * 4.0, r.outerDiameterMm, 1e-6)
    }

    @Test
    fun `管长低于下限返回长度错误码`() {
        val r = host.compute(199.9, 18.0, 4.0)
        assertFalse(r.ok)
        assertEquals(BamboofluteFormResult.ERR_LENGTH, r.errorCode)
    }

    @Test
    fun `管长高于上限返回长度错误码`() {
        val r = host.compute(1200.1, 18.0, 4.0)
        assertFalse(r.ok)
        assertEquals(BamboofluteFormResult.ERR_LENGTH, r.errorCode)
    }

    @Test
    fun `内径越界返回内径错误码`() {
        val r = host.compute(600.0, 5.9, 4.0)
        assertFalse(r.ok)
        assertEquals(BamboofluteFormResult.ERR_BORE, r.errorCode)
    }

    @Test
    fun `壁厚越界返回壁厚错误码`() {
        val r = host.compute(600.0, 18.0, 0.9)
        assertFalse(r.ok)
        assertEquals(BamboofluteFormResult.ERR_WALL, r.errorCode)
    }

    @Test
    fun `零内径作为非法入参被拒绝且不除零`() {
        val r = host.compute(600.0, 0.0, 4.0)
        assertFalse(r.ok)
        assertEquals(BamboofluteFormResult.ERR_BORE, r.errorCode)
        assertEquals(0.0, r.cavityVolumeMm3, 1e-9)
    }

    @Test
    fun `负壁厚被拒绝`() {
        val r = host.compute(600.0, 18.0, -2.0)
        assertFalse(r.ok)
        assertEquals(BamboofluteFormResult.ERR_WALL, r.errorCode)
    }

    @Test
    fun `NaN 参数归非有限值错误码且不抛异常`() {
        val r = host.compute(Double.NaN, 18.0, 4.0)
        assertFalse(r.ok)
        assertEquals(BamboofluteFormResult.ERR_NOT_FINITE, r.errorCode)
    }

    @Test
    fun `极大参数被拒绝且派生量保持零值`() {
        val r = host.compute(1.0e9, 18.0, 4.0)
        assertFalse(r.ok)
        assertEquals(0.0, r.fundamentalFrequencyHz, 1e-9)
        assertEquals(0.0, r.theoreticalLengthMm, 1e-9)
    }

    @Test
    fun `极小参数被拒绝`() {
        val r = host.compute(0.001, 0.001, 0.001)
        assertFalse(r.ok)
    }

    @Test
    fun `同一输入两次计算结果幂等一致`() {
        val a = host.compute(520.0, 16.0, 3.5)
        val b = host.compute(520.0, 16.0, 3.5)
        assertEquals(a.ok, b.ok)
        assertEquals(a.cavityVolumeMm3, b.cavityVolumeMm3, 1e-9)
        assertEquals(a.fundamentalFrequencyHz, b.fundamentalFrequencyHz, 1e-9)
        assertEquals(a.firstHoleReferenceMm, b.firstHoleReferenceMm, 1e-9)
    }

    @Test
    fun `闭区间边界值管长两端均接受`() {
        assertTrue(host.isWithinRange(BamboofluteFormInput(200.0, 6.0, 1.0)))
        assertTrue(host.isWithinRange(BamboofluteFormInput(1200.0, 30.0, 8.0)))
    }

    @Test
    fun `空列表汇总返回全零安全对象`() {
        val summary = BamboofluteFormStats().summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.passRate, 1e-9)
        assertEquals(0.0, summary.avgFrequencyHz, 1e-9)
        assertEquals(0.0, summary.minFrequencyHz, 1e-9)
        assertEquals(0.0, summary.maxFrequencyHz, 1e-9)
    }

    @Test
    fun `理论长度与有效长度同口径可对照`() {
        val r = host.compute(480.0, 15.0, 3.0)
        assertTrue(r.ok)
        val effective = 480.0 + 1.22 * 15.0
        assertEquals(effective, r.theoreticalLengthMm, 1e-6)
    }

    @Test
    fun `thin wall flags ratio below eighteen hundredths`() {
        val thin = host.compute(600.0, 18.0, 1.0)
        assertTrue(thin.ok)
        assertEquals(1.0 / 18.0, thin.wallRatio, 1e-9)
        assertTrue(host.isThinWall(thin))

        val thick = host.compute(600.0, 18.0, 4.0)
        assertFalse(host.isThinWall(thick))
    }

    @Test
    fun `frequency band splits low mid high with equal gates and unknown`() {
        assertEquals("低音区", host.frequencyBand(200.0))
        assertEquals("中音区", host.frequencyBand(260.0))
        assertEquals("高音区", host.frequencyBand(520.0))
        assertEquals("未知", host.frequencyBand(Double.NaN))
        assertEquals("未知", host.frequencyBand(0.0))
    }

    @Test
    fun `infinite parameter in either direction returns not finite code`() {
        val posInf = host.compute(Double.POSITIVE_INFINITY, 18.0, 4.0)
        assertFalse(posInf.ok)
        assertEquals(BamboofluteFormResult.ERR_NOT_FINITE, posInf.errorCode)
        val negInf = host.compute(Double.NEGATIVE_INFINITY, 18.0, 4.0)
        assertFalse(negInf.ok)
        assertEquals(BamboofluteFormResult.ERR_NOT_FINITE, negInf.errorCode)
    }
}
