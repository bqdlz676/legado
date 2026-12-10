package io.legado.app.core.host.beacontowerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * beacontowerform 单元测试。
 * 覆盖：正常测算、边界（0/1/极大/NaN）、非法入参、幂等、空态、统计口径。
 */
class BeacontowerFormHostTest {

    private fun input(height: Double, fuel: Double, weather: Double) =
        BeaconFormInput(height = height, fuel = fuel, weather = weather)

    @Test
    fun `正常输入返回成功码与三项测算值`() {
        val r = BeaconFormHost.evaluate(input(10.0, 20.0, 0.8))
        assertEquals(BeaconFormCode.OK, r.status)
        assertTrue(r.viewDistanceKm > 0.0)
        assertTrue(r.burnMinutes > 0.0)
        assertTrue(r.plumeHeightM > 0.0)
    }

    @Test
    fun `视距随墩台高度平方根增长`() {
        val low = BeaconFormHost.viewDistance(10.0, 1.0)
        val high = BeaconFormHost.viewDistance(40.0, 1.0)
        assertTrue(high > low)
    }

    @Test
    fun `燃烧时长与燃料量成正比`() {
        val a = BeaconFormHost.burnMinutes(10.0, 1.0)
        val b = BeaconFormHost.burnMinutes(20.0, 1.0)
        assertEquals(b, a * 2.0, 1e-9)
    }

    @Test
    fun `烟柱高度受封顶约束`() {
        val capped = BeaconFormHost.plumeHeight(1_000_000.0, 1.0)
        assertTrue(capped <= 120.0)
    }

    @Test
    fun `负高度返回高度非法码`() {
        val r = BeaconFormHost.evaluate(input(-1.0, 10.0, 0.5))
        assertEquals(BeaconFormCode.BAD_HEIGHT, r.status)
    }

    @Test
    fun `负燃料返回燃料非法码`() {
        val r = BeaconFormHost.evaluate(input(10.0, -2.0, 0.5))
        assertEquals(BeaconFormCode.BAD_FUEL, r.status)
    }

    @Test
    fun `天气系数低于零返回越界码`() {
        val r = BeaconFormHost.evaluate(input(10.0, 10.0, -0.1))
        assertEquals(BeaconFormCode.BAD_WEATHER, r.status)
    }

    @Test
    fun `天气系数高于一返回越界码`() {
        val r = BeaconFormHost.evaluate(input(10.0, 10.0, 1.5))
        assertEquals(BeaconFormCode.BAD_WEATHER, r.status)
    }

    @Test
    fun `高度为 NaN 返回 NaN 错误码`() {
        val r = BeaconFormHost.evaluate(input(Double.NaN, 10.0, 0.5))
        assertEquals(BeaconFormCode.HAS_NAN, r.status)
    }

    @Test
    fun `天气为 NaN 返回 NaN 错误码`() {
        val r = BeaconFormHost.evaluate(input(10.0, 10.0, Double.NaN))
        assertEquals(BeaconFormCode.HAS_NAN, r.status)
    }

    @Test
    fun `零燃料燃烧时长与烟柱归零但视距仍在`() {
        val r = BeaconFormHost.evaluate(input(10.0, 0.0, 0.8))
        assertEquals(BeaconFormCode.OK, r.status)
        assertEquals(0.0, r.burnMinutes, 1e-9)
        assertEquals(0.0, r.plumeHeightM, 1e-9)
        assertTrue(r.viewDistanceKm > 0.0)
    }

    @Test
    fun `同一输入重复测算结果一致（幂等）`() {
        val once = BeaconFormHost.evaluate(input(12.0, 18.0, 0.7))
        val twice = BeaconFormHost.evaluate(input(12.0, 18.0, 0.7))
        assertEquals(once, twice)
    }

    @Test
    fun `晴天视距大于同高度烟尘天`() {
        val sunny = BeaconFormHost.viewDistance(10.0, 1.0)
        val foggy = BeaconFormHost.viewDistance(10.0, 0.0)
        assertTrue(sunny > foggy)
    }

    @Test
    fun `汇总区分成功与失败条数`() {
        val results = listOf(
            BeaconFormHost.evaluate(input(10.0, 10.0, 0.8)),
            BeaconFormHost.evaluate(input(-1.0, 10.0, 0.8)),
            BeaconFormHost.evaluate(input(10.0, -1.0, 0.8))
        )
        val summary = BeaconFormStats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(1, summary.success)
        assertEquals(2, summary.failed)
    }

    @Test
    fun `成功率按成功条数折算`() {
        val results = listOf(
            BeaconFormHost.evaluate(input(10.0, 10.0, 0.8)),
            BeaconFormHost.evaluate(input(10.0, 10.0, 0.8)),
            BeaconFormHost.evaluate(input(10.0, -1.0, 0.8))
        )
        assertEquals(2.0 / 3.0, BeaconFormStats.successRate(results), 1e-9)
    }

    @Test
    fun `失败条目保留可读原因且字段非空`() {
        val r = BeaconFormHost.evaluate(input(10.0, -1.0, 0.8))
        assertTrue(r.message.isNotEmpty())
        assertTrue(r.viewDistanceKm.isFinite())
        assertTrue(r.burnMinutes.isFinite())
        assertTrue(r.plumeHeightM.isFinite())
    }

    @Test
    fun `空批汇总返回零值不抛异常`() {
        val summary = BeaconFormStats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, summary.meanViewKm, 1e-9)
        assertEquals(0.0, BeaconFormStats.successRate(emptyList()), 1e-9)
    }

    @Test
    fun `detail 分解因子与视距等级落值`() {
        val detail = BeaconFormHost.detail(input(10.0, 20.0, 0.8))
        assertEquals(BeaconFormCode.OK, detail.result.status)
        assertTrue(detail.breakdown.geometricKm > 0.0)
        assertTrue(detail.breakdown.weatherFactor > 0.0)
        assertEquals("远烽", detail.grade)
    }

    @Test
    fun `validate 合法通过越界列问题`() {
        assertTrue(BeaconFormHost.validate(input(10.0, 10.0, 0.8)).valid)
        val bad = BeaconFormHost.validate(input(-1.0, 10.0, 0.8))
        assertFalse(bad.valid)
        assertEquals(1, bad.issues.size)
    }

    @Test
    fun `fuelSalvageTimes 向下取整非正归零`() {
        assertEquals(4, BeaconFormHost.fuelSalvageTimes(20.0))
        assertEquals(0, BeaconFormHost.fuelSalvageTimes(0.0))
        assertEquals(0, BeaconFormHost.fuelSalvageTimes(-2.0))
    }

    @Test
    fun `台高规格判定与夜色加成`() {
        assertTrue(BeaconFormHost.isQualifiedHeight(10.0))
        assertFalse(BeaconFormHost.isQualifiedHeight(0.5))
        assertFalse(BeaconFormHost.isQualifiedHeight(Double.NaN))
        val view = BeaconFormHost.viewDistance(10.0, 1.0)
        assertEquals(view * 1.15, BeaconFormHost.nightBonus(view), 1e-9)
    }

    @Test
    fun `gradeOf 三档落档边界`() {
        assertEquals(ViewGrade.FAR, BeaconFormHost.gradeOf(10.0))
        assertEquals(ViewGrade.MID, BeaconFormHost.gradeOf(5.0))
        assertEquals(ViewGrade.NEAR, BeaconFormHost.gradeOf(2.0))
    }

    @Test
    fun `plumeVolume 锥积零燃料归零`() {
        val result = BeaconFormHost.evaluate(input(10.0, 20.0, 0.8))
        val volume = BeaconFormHost.plumeVolume(20.0, result.plumeHeightM)
        assertEquals(20.0 * result.plumeHeightM / 3.0, volume, 1e-9)
        assertEquals(0.0, BeaconFormHost.plumeVolume(0.0, 10.0), 1e-9)
    }

    @Test
    fun `汇总均值中位数跨度档位与失败率`() {
        val results = listOf(
            BeaconFormHost.evaluate(input(10.0, 10.0, 0.8)),
            BeaconFormHost.evaluate(input(10.0, 10.0, 0.8)),
            BeaconFormHost.evaluate(input(-1.0, 10.0, 0.8)),
        )
        val summary = BeaconFormStats.summarize(results)
        assertEquals(2, summary.success)
        assertEquals(BeaconFormStats.averageView(results), summary.meanViewKm, 1e-9)
        assertEquals(BeaconFormStats.longestView(results), summary.longestViewKm, 1e-9)
        assertEquals(BeaconFormStats.totalBurn(results), summary.totalBurnMinutes, 1e-9)
        assertEquals(BeaconFormStats.averagePlume(results), summary.meanPlumeM, 1e-9)
        assertEquals(BeaconFormStats.medianView(results), summary.meanViewKm, 1e-9)
        // 契约补码线虚构成员：longestView 是 BeaconFormStats 计算器方法（接 results 参数），并非 Summary 成员；已把接收方从 summary 改回 Stats，未新增主源成员。
        assertEquals(BeaconFormStats.shortestView(results), BeaconFormStats.longestView(results), 1e-9)
        assertEquals(0.0, BeaconFormStats.viewSpread(results), 1e-9)
        assertEquals(1.0 / 3.0, BeaconFormStats.errorRate(results), 1e-9)
        assertEquals(1, BeaconFormStats.countByCode(results, BeaconFormCode.BAD_HEIGHT))
        val grades = BeaconFormStats.viewGradeCounts(results)
        assertEquals(1, grades.size)
        assertEquals(BeaconFormStats.meanBurn(results), summary.totalBurnMinutes / 2, 1e-9)
    }

    @Test
    fun `weather boundary zero and one pass`() {
        assertEquals(BeaconFormCode.OK, BeaconFormHost.evaluate(input(10.0, 10.0, 0.0)).status)
        assertEquals(BeaconFormCode.OK, BeaconFormHost.evaluate(input(10.0, 10.0, 1.0)).status)
    }

    @Test
    fun `grade boundaries three thresholds`() {
        assertEquals(ViewGrade.MID, BeaconFormHost.gradeOf(3.0))
        assertEquals(ViewGrade.FAR, BeaconFormHost.gradeOf(8.0))
        assertEquals(ViewGrade.EXTREME, BeaconFormHost.gradeOf(15.0))
    }

    @Test
    fun `plume drift capped at thirty meters`() {
        assertTrue(BeaconFormHost.plumeDrift(1_000_000.0, 0.0) <= 30.0)
    }

    @Test
    fun `stats failure reasons max plume and dominant grade`() {
        val results = listOf(
            BeaconFormHost.evaluate(input(10.0, 10.0, 0.8)),
            BeaconFormHost.evaluate(input(-1.0, 10.0, 0.8)),
        )
        assertTrue(BeaconFormStats.failureReasons(results).isNotEmpty())
        assertTrue(BeaconFormStats.maxPlume(results) > 0.0)
        assertTrue(BeaconFormStats.dominantGrade(results).isNotBlank())
    }
}
