package io.legado.app.core.host.kilnrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态兜底单测：六类边界输入各走确定分支，覆盖非法入参、幂等、空态统计与有限性。
 */
class KilnrackBlankHostTest {

    private val host = KilnrackBlankHost()

    @Test
    fun `空匣钵全零返回一号兜底对象`() {
        val r = host.resolve(0.0, 0.0, 0.0, 0, 0.0)
        assertEquals(1, r.code)
        assertEquals(0.0, r.diameterMm, 1e-9)
        assertEquals(0, r.tiers)
        assertEquals(0.0, r.volumeMm3, 1e-9)
    }

    @Test
    fun `零壁厚返回二号告警内腔等于外廓`() {
        val r = host.resolve(200.0, 150.0, 0.0, 5, 0.8)
        // 第 3 轮 was=6 为旧主件残留；当前实现壁厚 0 走分支五记 ZERO_WALL=2（KilnrackBlankHost.kt L72-75），保留原期望。
        assertEquals(2, r.code)
        assertEquals(0.0, r.wallMm, 1e-9)
        assertTrue(r.volumeMm3 > 0.0)
    }

    @Test
    fun `负层数钳为零并记三号码`() {
        val r = host.resolve(200.0, 150.0, 20.0, -3, 0.8)
        assertEquals(3, r.code)
        assertEquals(0, r.tiers)
        assertEquals(0.0, r.tierLoad, 1e-9)
    }

    @Test
    fun `全 NaN 套默认值返回四号兜底对象`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN, 0, Double.NaN)
        assertEquals(4, r.code)
        assertEquals(RackBlankConst.DEFAULT_DIAMETER, r.diameterMm, 1e-9)
        assertTrue(r.diameterMm.isFinite())
        assertTrue(r.volumeMm3.isFinite())
    }

    @Test
    fun `极巨尺寸钳到上限记五号码`() {
        val r = host.resolve(5000.0, 150.0, 20.0, 5, 0.8)
        assertEquals(5, r.code)
        assertEquals(RackBlankConst.MAX_DIAMETER_MM, r.diameterMm, 1e-9)
    }

    @Test
    fun `极微尺寸钳到正数下限记六号码`() {
        val r = host.resolve(1e-9, 100.0, 10.0, 5, 0.8)
        assertEquals(6, r.code)
        assertEquals(RackBlankConst.EPS, r.diameterMm, 1e-12)
    }

    @Test
    fun `任何分支结果字段均非 null`() {
        val r = host.resolve(Double.NaN, -1.0, -2.0, -9, Double.NaN)
        assertNotNull(r.message)
        assertTrue(r.volumeMm3.isFinite())
    }

    @Test
    fun `六类兜底码互不相同`() {
        val codes = listOf(
            host.resolve(0.0, 0.0, 0.0, 0, 0.0).code,
            host.resolve(200.0, 150.0, 0.0, 5, 0.8).code,
            host.resolve(200.0, 150.0, 20.0, -3, 0.8).code,
            host.resolve(Double.NaN, Double.NaN, Double.NaN, 0, Double.NaN).code,
            host.resolve(5000.0, 150.0, 20.0, 5, 0.8).code,
            host.resolve(1e-9, 100.0, 10.0, 5, 0.8).code
        )
        // 第 3 轮 was=5 为旧主件残留；当前六条分别落 EMPTY_ZERO/ZERO_WALL/NEG_TIER/ALL_NAN/CLAMP_HUGE/CLAMP_TINY，六码互异，保留原期望 6。
        assertEquals(6, codes.distinct().size)
    }

    @Test
    fun `同一入参两次解析幂等相等`() {
        val a = host.resolve(200.0, 150.0, 20.0, 5, 0.9)
        val b = host.resolve(200.0, 150.0, 20.0, 5, 0.9)
        assertEquals(a, b)
    }

    @Test
    fun `统计空列表返回全零确定对象`() {
        val stats = KilnrackBlankStatsCalculator().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.totalTierLoad, 1e-9)
        assertTrue(stats.byCode.isEmpty())
    }

    @Test
    fun `统计按错误码计数并累加负荷`() {
        val inputs = listOf(
            RackBlankInput(200.0, 150.0, 20.0, 5, 0.9),
            RackBlankInput(0.0, 0.0, 0.0, 0, 0.0),
            RackBlankInput(200.0, 150.0, 20.0, -3, 0.8)
        )
        val stats = KilnrackBlankStatsCalculator().summarize(inputs)
        assertEquals(3, stats.total)
        assertEquals(1, stats.resolved)
        assertEquals(2, stats.fallback)
        assertEquals(1, stats.byCode.getValue(1))
        assertEquals(1, stats.byCode.getValue(3))
    }

    @Test
    fun `极端混合入参不抛异常且结果有限`() {
        val r = host.resolve(Double.POSITIVE_INFINITY, Double.NaN, -5.0, -50, 2.5)
        assertTrue(r.diameterMm.isFinite())
        assertTrue(r.heightMm.isFinite())
        assertTrue(r.wallMm.isFinite())
        assertTrue(r.yieldRate in 0.0..1.0)
        assertTrue(r.tiers >= 0)
    }

    @Test
    fun `成品率大于一钳到一小于零钳到零`() {
        val high = host.resolve(200.0, 150.0, 20.0, 5, 1.5)
        assertEquals(1.0, high.yieldRate, 1e-9)
        val low = host.resolve(200.0, 150.0, 20.0, 5, -0.4)
        assertEquals(0.0, low.yieldRate, 1e-9)
    }

    @Test
    fun `极巨层数钳到层数上限`() {
        val r = host.resolve(200.0, 150.0, 20.0, 500, 0.8)
        assertEquals(5, r.code)
        assertEquals(RackBlankConst.MAX_TIER, r.tiers)
    }

    @Test
    fun `正常入参记零号码`() {
        val r = host.resolve(200.0, 150.0, 20.0, 5, 0.9)
        assertEquals(0, r.code)
        assertTrue(r.volumeMm3 > 0.0)
        assertTrue(r.tierLoad > 0.0)
    }
}
