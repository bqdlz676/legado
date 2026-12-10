package io.legado.app.core.host.cauldronform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 釜身形制宿主测试：覆盖正常推算、边界尺寸、非法入参、幂等与统计分流。
 * 断言均走容差比较，浮点公式不做严格相等。
 */
class CauldronFormHostTest {

    @Test
    fun `有效形制返回零错误码且派生量为正`() {
        val m = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertEquals(CauldronFormHost.CODE_OK, m.errorCode)
        assertTrue(m.isValid)
        assertTrue(m.cavityVolume > 0.0)
        assertTrue(m.bottomArea > 0.0)
        assertTrue(m.ironWaterVolume > 0.0)
    }

    @Test
    fun `腔容积按圆台公式推算`() {
        val m = CauldronFormHost.form(100.0, 120.0, 80.0)
        val expected = PI * 80.0 / 12.0 * (100.0 * 100.0 + 100.0 * 120.0 + 120.0 * 120.0)
        assertEquals(expected, m.cavityVolume, 1e-3)
    }

    @Test
    fun `受热底面积按腹径圆推算`() {
        val m = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertEquals(PI * 60.0 * 60.0, m.bottomArea, 1e-3)
    }

    @Test
    fun `需铁水体积为腔容积乘浇注余量`() {
        val m = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertEquals(m.cavityVolume * 1.08, m.ironWaterVolume, 1e-6)
    }

    @Test
    fun `零口径判非正号`() {
        val m = CauldronFormHost.form(0.0, 120.0, 80.0)
        assertEquals(CauldronFormHost.CODE_NON_POSITIVE, m.errorCode)
        assertFalse(m.isValid)
    }

    @Test
    fun `零腹径判非正号`() {
        val m = CauldronFormHost.form(100.0, 0.0, 80.0)
        assertEquals(CauldronFormHost.CODE_NON_POSITIVE, m.errorCode)
    }

    @Test
    fun `零腹深判非正号`() {
        val m = CauldronFormHost.form(100.0, 120.0, 0.0)
        assertEquals(CauldronFormHost.CODE_NON_POSITIVE, m.errorCode)
    }

    @Test
    fun `负腹深判非正号且派生量落零`() {
        val m = CauldronFormHost.form(100.0, 120.0, -80.0)
        assertEquals(CauldronFormHost.CODE_NON_POSITIVE, m.errorCode)
        assertEquals(0.0, m.cavityVolume, 1e-9)
        assertEquals(0.0, m.bottomArea, 1e-9)
    }

    @Test
    fun `三参数全 NaN 判非有限`() {
        val m = CauldronFormHost.form(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(CauldronFormHost.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `无穷大入参判非有限`() {
        val m = CauldronFormHost.form(Double.POSITIVE_INFINITY, 120.0, 80.0)
        assertEquals(CauldronFormHost.CODE_NON_FINITE, m.errorCode)
    }

    @Test
    fun `超上限尺寸判越界`() {
        val m = CauldronFormHost.form(200000.0, 120.0, 80.0)
        assertEquals(CauldronFormHost.CODE_OUT_OF_RANGE, m.errorCode)
    }

    @Test
    fun `低于下限尺寸判越界`() {
        val m = CauldronFormHost.form(0.5, 120.0, 80.0)
        assertEquals(CauldronFormHost.CODE_OUT_OF_RANGE, m.errorCode)
    }

    @Test
    fun `恰在下限尺寸视为有效`() {
        val m = CauldronFormHost.form(CauldronFormHost.MIN_DIM, CauldronFormHost.MIN_DIM, CauldronFormHost.MIN_DIM)
        assertEquals(CauldronFormHost.CODE_OK, m.errorCode)
    }

    @Test
    fun `同一入参两次推算结果一致`() {
        val first = CauldronFormHost.form(100.0, 120.0, 80.0)
        val second = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertEquals(first, second)
    }

    @Test
    fun `口径腹径比与深腹比按有效形制计算`() {
        val m = CauldronFormHost.form(100.0, 120.0, 60.0)
        assertEquals(100.0 / 120.0, m.mouthToBellyRatio, 1e-9)
        assertEquals(60.0 / 120.0, m.depthToBellyRatio, 1e-9)
    }

    @Test
    fun `统计分流有效与越界条目`() {
        val items = listOf(
            CauldronFormHost.form(100.0, 120.0, 80.0),
            CauldronFormHost.form(0.0, 120.0, 80.0),
            CauldronFormHost.form(90.0, 110.0, 70.0)
        )
        val stats = CauldronFormStatsBuilder.build(items)
        assertEquals(3, stats.totalCount)
        assertEquals(2, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertNotNull(stats.largest)
        assertNotNull(stats.smallest)
    }

    @Test
    fun `空料单统计返回零值不抛异常`() {
        val stats = CauldronFormStatsBuilder.build(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0.0, stats.averageCavityVolume, 1e-9)
        assertEquals(0.0, stats.validRatio, 1e-9)
    }

    @Test
    fun `mouth tag narrow and invalid empty`() {
        val m = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertEquals("敛口", CauldronFormHost.mouthTag(m))
        val bad = CauldronFormHost.form(0.0, 120.0, 80.0)
        assertEquals("", CauldronFormHost.mouthTag(bad))
    }

    @Test
    fun `belly tag deep and shallow`() {
        val deep = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertEquals("深腹", CauldronFormHost.bellyTag(deep))
        val shallow = CauldronFormHost.form(100.0, 120.0, 30.0)
        assertEquals("浅腹", CauldronFormHost.bellyTag(shallow))
    }

    @Test
    fun `iron weight and liter conversion fall back zero`() {
        val m = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertTrue(CauldronFormHost.ironWeightFor(m.cavityVolume) > 0.0)
        assertEquals(0.0, CauldronFormHost.ironWeightFor(-1.0), 1e-12)
        assertEquals(m.cavityVolume / 1_000_000.0, CauldronFormHost.literOf(m.cavityVolume), 1e-12)
        assertEquals(0.0, CauldronFormHost.literOf(0.0), 1e-12)
    }

    @Test
    fun `filter valid and batch totals`() {
        val items = listOf(
            CauldronFormHost.form(100.0, 120.0, 80.0),
            CauldronFormHost.form(0.0, 120.0, 80.0),
        )
        assertEquals(1, CauldronFormHost.filterValid(items).size)
        assertTrue(CauldronFormHost.totalCavity(items) > 0.0)
        assertTrue(CauldronFormHost.totalIronWater(items) > 0.0)
    }

    @Test
    fun `form batch preserves order and keeps invalid`() {
        val batch = CauldronFormHost.formBatch(listOf(
            Triple(100.0, 120.0, 80.0),
            Triple(0.0, 120.0, 80.0),
        ))
        assertEquals(2, batch.size)
        assertEquals(CauldronFormHost.CODE_NON_POSITIVE, batch[1].errorCode)
    }

    @Test
    fun `stats tag and error tallies`() {
        val items = listOf(
            CauldronFormHost.form(100.0, 120.0, 80.0),
            CauldronFormHost.form(0.0, 120.0, 80.0),
        )
        assertEquals(1, CauldronFormStatsBuilder.countByError(items)[CauldronFormHost.CODE_NON_POSITIVE])
        assertEquals(1, CauldronFormStatsBuilder.countByMouthTag(items)["敛口"])
        assertEquals(1, CauldronFormStatsBuilder.countByBellyTag(items)["深腹"])
        assertEquals(1, CauldronFormStatsBuilder.countDeepBelly(items))
        assertEquals(1, CauldronFormStatsBuilder.countNarrowMouth(items))
        assertTrue(CauldronFormStatsBuilder.averageLiter(items) > 0.0)
        assertTrue(CauldronFormStatsBuilder.averageSideWall(items) > 0.0)
    }

    @Test
    fun `upper dimension equality stays valid`() {
        val m = CauldronFormHost.form(
            CauldronFormHost.MAX_DIM, CauldronFormHost.MAX_DIM, CauldronFormHost.MAX_DIM
        )
        assertEquals(CauldronFormHost.CODE_OK, m.errorCode)
    }

    @Test
    fun `mouth tags wide and straight`() {
        val wide = CauldronFormHost.form(130.0, 120.0, 80.0)
        assertEquals("侈口", CauldronFormHost.mouthTag(wide))
        val straight = CauldronFormHost.form(120.0, 120.0, 80.0)
        assertEquals("直口", CauldronFormHost.mouthTag(straight))
    }

    @Test
    fun `model surface area and iron weight read back`() {
        val m = CauldronFormHost.form(100.0, 120.0, 80.0)
        assertEquals(m.bottomArea + m.sideWallArea, m.totalSurfaceArea, 1e-3)
        assertEquals(m.ironWaterVolume * CauldronFormHost.IRON_DENSITY_KG_PER_MM3, m.ironWeightKg, 1e-12)
    }

    @Test
    fun `stats extremes and iron water total`() {
        val items = listOf(
            CauldronFormHost.form(100.0, 120.0, 80.0),
            CauldronFormHost.form(90.0, 110.0, 70.0),
        )
        val stats = CauldronFormStatsBuilder.build(items)
        assertNotNull(stats.largest)
        assertNotNull(stats.smallest)
        assertTrue(CauldronFormHost.totalIronWater(items) > 0.0)
    }
}
