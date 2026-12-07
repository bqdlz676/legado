package io.legado.app.core.host.barfitstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 穿条分阶宿主测试：覆盖五档正常落阶、边界归属、非法入参、幂等、空态。 */
class BarfitstepHostTest {

    private val host = BarfitstepHost()

    @Test
    fun `疏条距落入削条档`() {
        val r = host.classify(25.0)
        assertTrue(r.valid)
        assertEquals(BarfitstepStage.CUT.code, r.stageCode)
    }

    @Test
    fun `偏疏条距落入钻孔档`() {
        val r = host.classify(15.0)
        assertTrue(r.valid)
        assertEquals(BarfitstepStage.DRILL.code, r.stageCode)
    }

    @Test
    fun `中等条距落入穿条档`() {
        val r = host.classify(10.0)
        assertTrue(r.valid)
        assertEquals(BarfitstepStage.THREAD.code, r.stageCode)
    }

    @Test
    fun `偏密条距落入装圈档`() {
        val r = host.classify(5.0)
        assertTrue(r.valid)
        assertEquals(BarfitstepStage.RING.code, r.stageCode)
    }

    @Test
    fun `最密条距落入装配件档`() {
        val r = host.classify(2.0)
        assertTrue(r.valid)
        assertEquals(BarfitstepStage.ACCESSORY.code, r.stageCode)
    }

    @Test
    fun `边界二十归低阶削条`() {
        val r = host.classify(BOUNDARY_DRILL_CUT)
        assertEquals(BarfitstepStage.CUT.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界十二归低阶钻孔`() {
        val r = host.classify(BOUNDARY_THREAD_DRILL)
        assertEquals(BarfitstepStage.DRILL.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界七归低阶穿条`() {
        val r = host.classify(BOUNDARY_RING_THREAD)
        assertEquals(BarfitstepStage.THREAD.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `边界四归低阶装圈`() {
        val r = host.classify(BOUNDARY_ACCESSORY_RING)
        assertEquals(BarfitstepStage.RING.code, r.stageCode)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `非边界件不标记临界`() {
        val r = host.classify(10.0)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `条距为 NaN 返回 NaN 错误码`() {
        val r = host.classify(Double.NaN)
        assertFalse(r.valid)
        assertEquals(STEP_ERR_NAN, r.errorCode)
    }

    @Test
    fun `条距为负返回负值错误码`() {
        val r = host.classify(-3.0)
        assertFalse(r.valid)
        assertEquals(STEP_ERR_NEG, r.errorCode)
    }

    @Test
    fun `条距为零返回零值错误码`() {
        val r = host.classify(0.0)
        assertFalse(r.valid)
        assertEquals(STEP_ERR_ZERO, r.errorCode)
    }

    @Test
    fun `条距高于上限返回区间错误码`() {
        val r = host.classify(80.0)
        assertFalse(r.valid)
        assertEquals(STEP_ERR_RANGE, r.errorCode)
    }

    @Test
    fun `条距低于下限返回区间错误码`() {
        val r = host.classify(0.5)
        assertFalse(r.valid)
        assertEquals(STEP_ERR_RANGE, r.errorCode)
    }

    @Test
    fun `同一条距两次落阶一致幂等`() {
        assertEquals(host.classify(10.0), host.classify(10.0))
    }

    @Test
    fun `空批次汇总全零不抛异常`() {
        val s = BarfitstepStats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.validCount)
        assertEquals(0, s.boundaryHitCount)
        assertEquals(0.0, BarfitstepStats.boundaryRate(s), 1e-9)
    }

    @Test
    fun `汇总按阶位计数并统计临界件`() {
        val list = listOf(
            host.classify(25.0),
            host.classify(10.0),
            host.classify(10.0),
            host.classify(12.0),
            host.classify(-1.0)
        )
        val s = BarfitstepStats.summarize(list)
        assertEquals(5, s.total)
        assertEquals(4, s.validCount)
        assertEquals(1, BarfitstepStats.countOfStage(s, BarfitstepStage.CUT.code))
        assertEquals(2, BarfitstepStats.countOfStage(s, BarfitstepStage.THREAD.code))
        assertEquals(1, s.boundaryHitCount)
    }

    @Test
    fun `按阶位筛选结果`() {
        val list = listOf(host.classify(10.0), host.classify(5.0))
        assertEquals(1, BarfitstepStats.listOfStage(list, BarfitstepStage.RING.code).size)
    }

    @Test
    fun `描述文案有效含工序名`() {
        assertTrue(host.describe(host.classify(10.0)).contains("穿条"))
    }
}
