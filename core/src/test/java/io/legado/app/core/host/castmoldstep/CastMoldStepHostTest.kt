package io.legado.app.core.host.castmoldstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 范铸分阶宿主测试：覆盖五阶内部区间、四档边界归属、非法入参与统计分布。
 */
class CastMoldStepHostTest {

    @Test
    fun `薄壁归入制范阶`() {
        val m = CastMoldStepHost.classify(1.0)
        assertTrue(m.isClassified)
        assertEquals(CastMoldStepHost.STEP_MOLDING, m.stepId)
        assertEquals("制范", m.stepName)
    }

    @Test
    fun `中薄壁归入熔铁阶`() {
        val m = CastMoldStepHost.classify(3.0)
        assertEquals(CastMoldStepHost.STEP_SMELTING, m.stepId)
    }

    @Test
    fun `中等壁厚归入浇铸阶`() {
        val m = CastMoldStepHost.classify(7.0)
        assertEquals(CastMoldStepHost.STEP_CASTING, m.stepId)
    }

    @Test
    fun `厚壁归入清砂阶`() {
        val m = CastMoldStepHost.classify(12.0)
        assertEquals(CastMoldStepHost.STEP_CLEANING, m.stepId)
    }

    @Test
    fun `最厚壁归入开刃磨口阶`() {
        val m = CastMoldStepHost.classify(18.0)
        assertEquals(CastMoldStepHost.STEP_GRINDING, m.stepId)
    }

    @Test
    fun `边界二点零归入高阶熔铁`() {
        val m = CastMoldStepHost.classify(CastMoldStepHost.BOUNDARY_1)
        assertEquals(CastMoldStepHost.STEP_SMELTING, m.stepId)
    }

    @Test
    fun `边界五点零归入高阶浇铸`() {
        val m = CastMoldStepHost.classify(CastMoldStepHost.BOUNDARY_2)
        assertEquals(CastMoldStepHost.STEP_CASTING, m.stepId)
    }

    @Test
    fun `边界十点零归入高阶清砂`() {
        val m = CastMoldStepHost.classify(CastMoldStepHost.BOUNDARY_3)
        assertEquals(CastMoldStepHost.STEP_CLEANING, m.stepId)
    }

    @Test
    fun `边界十五点零归入高阶磨口`() {
        val m = CastMoldStepHost.classify(CastMoldStepHost.BOUNDARY_4)
        assertEquals(CastMoldStepHost.STEP_GRINDING, m.stepId)
    }

    @Test
    fun `零壁厚归入制范阶且不算非法`() {
        val m = CastMoldStepHost.classify(0.0)
        assertEquals(CastMoldStepHost.CODE_OK, m.errorCode)
        assertEquals(CastMoldStepHost.STEP_MOLDING, m.stepId)
    }

    @Test
    fun `负壁厚判非法`() {
        val m = CastMoldStepHost.classify(-1.0)
        assertEquals(CastMoldStepHost.CODE_NEGATIVE, m.errorCode)
        assertFalse(m.isClassified)
    }

    @Test
    fun `NaN 壁厚判非有限`() {
        val m = CastMoldStepHost.classify(Double.NaN)
        assertEquals(CastMoldStepHost.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `无穷大壁厚判非有限`() {
        val m = CastMoldStepHost.classify(Double.POSITIVE_INFINITY)
        assertEquals(CastMoldStepHost.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `超上限壁厚判越界`() {
        val m = CastMoldStepHost.classify(CastMoldStepHost.MAX_THICKNESS + 1.0)
        assertEquals(CastMoldStepHost.CODE_OUT_OF_RANGE, m.errorCode)
    }

    @Test
    fun `同一壁厚两次落阶结果一致`() {
        val first = CastMoldStepHost.classify(7.0)
        val second = CastMoldStepHost.classify(7.0)
        assertEquals(first, second)
    }

    @Test
    fun `统计分布按工序次序计数`() {
        val items = listOf(
            CastMoldStepHost.classify(1.0),
            CastMoldStepHost.classify(3.0),
            CastMoldStepHost.classify(3.0),
            CastMoldStepHost.classify(7.0),
            CastMoldStepHost.classify(-1.0)
        )
        val stats = CastMoldStepStatsBuilder.build(items)
        assertEquals(5, stats.totalCount)
        assertEquals(4, stats.classifiedCount)
        assertEquals(1, stats.unclassifiedCount)
        assertEquals(1, CastMoldStepStatsBuilder.countOf(stats, CastMoldStepHost.STEP_MOLDING))
        assertEquals(2, CastMoldStepStatsBuilder.countOf(stats, CastMoldStepHost.STEP_SMELTING))
        assertEquals(1, CastMoldStepStatsBuilder.countOf(stats, CastMoldStepHost.STEP_CASTING))
    }

    @Test
    fun `空条目统计返回零值不抛异常`() {
        val stats = CastMoldStepStatsBuilder.build(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0.0, stats.averageThickness, 1e-9)
        assertEquals(0.0, stats.classifyRatio, 1e-9)
    }

    @Test
    fun `阶次名对照可查未入阶返回空串`() {
        assertEquals("浇铸", CastMoldStepHost.stepNameOf(CastMoldStepHost.STEP_CASTING))
        assertEquals("", CastMoldStepHost.stepNameOf(0))
    }
}
