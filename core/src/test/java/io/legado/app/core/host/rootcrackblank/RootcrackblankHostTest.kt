package io.legado.app.core.host.rootcrackblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：逐场景确定对象、归类顺序、量程夹取、汇总与幂等。
 * 每条用例都断言结果非空且字段在界内，杜绝 null 与异常逃逸。
 */
class RootcrackblankHostTest {

    private val host = RootcrackblankHost()
    private val statsHost = RootcrackblankStatsHost()

    @Test
    fun `空根材返回备案基准对象`() {
        val r = host.resolve(RootcrackblankScenario.EMPTY_MATERIAL)
        assertEquals(3001, r.code)
        assertTrue(r.degraded)
        assertTrue(r.safeDiameterMm > 0.0)
        assertTrue(r.safeLengthMm > 0.0)
    }

    @Test
    fun `零根径场景径夹到下限`() {
        val r = host.resolve(RootcrackblankScenario.ZERO_DIAMETER)
        assertEquals(RootcrackblankConst.DIAMETER_MIN, r.safeDiameterMm, 1e-12)
        assertTrue(r.degraded)
    }

    @Test
    fun `负根长场景长夹到下限`() {
        val r = host.resolve(RootcrackblankScenario.NEGATIVE_LENGTH)
        assertEquals(RootcrackblankConst.LENGTH_MIN, r.safeLengthMm, 1e-12)
        assertTrue(r.degraded)
    }

    @Test
    fun `全 NaN 场景整套取备案基准`() {
        val r = host.resolve(RootcrackblankScenario.ALL_NAN)
        assertEquals(RootcrackblankConst.FALLBACK_DIAMETER, r.safeDiameterMm, 1e-12)
        assertEquals(RootcrackblankConst.FALLBACK_LENGTH, r.safeLengthMm, 1e-12)
    }

    @Test
    fun `极巨场景夹到上限`() {
        val r = host.resolve(RootcrackblankScenario.OVERSIZE)
        assertEquals(RootcrackblankConst.DIAMETER_MAX, r.safeDiameterMm, 1e-12)
        assertEquals(RootcrackblankConst.LENGTH_MAX, r.safeLengthMm, 1e-12)
    }

    @Test
    fun `极微场景夹到下限`() {
        val r = host.resolve(RootcrackblankScenario.UNDERSIZE)
        assertEquals(RootcrackblankConst.DIAMETER_MIN, r.safeDiameterMm, 1e-12)
        assertEquals(RootcrackblankConst.LENGTH_MIN, r.safeLengthMm, 1e-12)
    }

    @Test
    fun `六场景错误码互不相同`() {
        val codes = RootcrackblankScenario.values().map { it.code }
        assertEquals(6, codes.distinct().size)
    }

    @Test
    fun `六种场景全部标记为备案件`() {
        assertTrue(host.allScenarios().all { it.degraded })
    }

    @Test
    fun `全量遍历返回六条结果`() {
        assertEquals(6, host.allScenarios().size)
    }

    @Test
    fun `原始全 NaN 归类到全 NaN 场景`() {
        val r = host.resolveRaw(Double.NaN, Double.NaN, 0)
        assertEquals(RootcrackblankScenario.ALL_NAN, r.scenario)
    }

    @Test
    fun `原始零径归类到零根径场景`() {
        val r = host.resolveRaw(0.0, 60.0, 1)
        assertEquals(RootcrackblankScenario.ZERO_DIAMETER, r.scenario)
    }

    @Test
    fun `原始负长归类到负根长场景`() {
        val r = host.resolveRaw(12.0, -8.0, 1)
        assertEquals(RootcrackblankScenario.NEGATIVE_LENGTH, r.scenario)
    }

    @Test
    fun `原始极巨归类到超上限且结果在界内`() {
        val r = host.resolveRaw(900.0, 3000.0, 2)
        assertEquals(RootcrackblankScenario.OVERSIZE, r.scenario)
        assertTrue(r.safeDiameterMm <= RootcrackblankConst.DIAMETER_MAX)
        assertTrue(r.safeLengthMm <= RootcrackblankConst.LENGTH_MAX)
    }

    @Test
    fun `原始极微归类到低于下限`() {
        val r = host.resolveRaw(2.0, 5.0, 0)
        assertEquals(RootcrackblankScenario.UNDERSIZE, r.scenario)
        assertTrue(r.safeDiameterMm >= RootcrackblankConst.DIAMETER_MIN)
    }

    @Test
    fun `合法参数不触发兜底标记为未降级`() {
        val r = host.resolveRaw(20.0, 100.0, 3)
        assertFalse(r.degraded)
        assertEquals(20.0, r.safeDiameterMm, 1e-12)
    }

    // 量程端点直通：判定式 `< MIN` / `> MAX` 排他（Host:89,96），恰等于下限/上限不触发兜底，
    // 原值回写；手算：5.0/10.0 不小于下界，500.0/2000.0 不大于上界，degraded 为假。
    @Test
    fun `量程端点参数直通未降级`() {
        val lo = host.resolveRaw(RootcrackblankConst.DIAMETER_MIN, RootcrackblankConst.LENGTH_MIN, 2)
        assertFalse(lo.degraded)
        assertEquals(RootcrackblankConst.DIAMETER_MIN, lo.safeDiameterMm, 1e-12)
        assertEquals(RootcrackblankConst.LENGTH_MIN, lo.safeLengthMm, 1e-12)
        val hi = host.resolveRaw(RootcrackblankConst.DIAMETER_MAX, RootcrackblankConst.LENGTH_MAX, 2)
        assertFalse(hi.degraded)
        assertEquals(RootcrackblankConst.DIAMETER_MAX, hi.safeDiameterMm, 1e-12)
        assertEquals(RootcrackblankConst.LENGTH_MAX, hi.safeLengthMm, 1e-12)
    }

    // 紧邻界外第一值：径/长贴边低于下限归 UNDERSIZE，贴边高于上限归 OVERSIZE。
    @Test
    fun `贴边界外第一值归极微与极巨`() {
        val under = host.resolveRaw(RootcrackblankConst.DIAMETER_MIN - 1e-9, RootcrackblankConst.LENGTH_MIN - 1e-9, 1)
        assertEquals(RootcrackblankScenario.UNDERSIZE, under.scenario)
        val over = host.resolveRaw(RootcrackblankConst.DIAMETER_MAX + 1e-9, RootcrackblankConst.LENGTH_MAX + 1e-9, 1)
        assertEquals(RootcrackblankScenario.OVERSIZE, over.scenario)
    }

    @Test
    fun `同一场景两次兜底结果一致幂等`() {
        val first = host.resolve(RootcrackblankScenario.OVERSIZE)
        val second = host.resolve(RootcrackblankScenario.OVERSIZE)
        assertEquals(first.safeDiameterMm, second.safeDiameterMm, 1e-12)
        assertEquals(first.safeLengthMm, second.safeLengthMm, 1e-12)
    }

    @Test
    fun `空批次汇总返回零结构`() {
        val s = statsHost.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0.0, s.degradedRatio, 1e-12)
        assertTrue(s.allWithinBounds)
    }

    @Test
    fun `汇总统计备案件占比与场景计数`() {
        val results = host.allScenarios()
        val s = statsHost.summarize(results)
        assertEquals(6, s.total)
        assertEquals(6, s.degradedCount)
        assertEquals(1.0, s.degradedRatio, 1e-12)
        assertEquals(6, s.byScenario.size)
    }

    @Test
    fun `负节瘤数归零不抛异常`() {
        val r = host.resolveRaw(20.0, 100.0, -4)
        assertEquals(0, r.safeKnotCount)
    }

    @Test
    fun `按场景标签取件`() {
        val results = host.allScenarios()
        val oversize = statsHost.byLabel(results, "极巨超上限")
        assertEquals(1, oversize.size)
    }
}
