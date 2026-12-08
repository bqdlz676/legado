package io.legado.app.core.host.fireroaststep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 火候分阶测试。
 * 覆盖五阶区间、四档边界的低阶归属、边界外侧落阶、非法温度、阶推进、幂等与汇总。
 */
class FireroaststepHostTest {

    private val host = FireroaststepHost()
    private val stats = FireroaststepStats()

    @Test
    fun `低温归摊青阶`() {
        val r = host.resolve(20.0)
        assertEquals(FireroaststepConst.OK, r.errorCode)
        assertEquals(FireroaststepStage.SPREAD.code, r.stageCode)
    }

    @Test
    fun `杀青区间温度归杀青阶`() {
        val r = host.resolve(50.0)
        assertEquals(FireroaststepStage.FIX.code, r.stageCode)
    }

    @Test
    fun `初焙区间温度归初焙阶`() {
        val r = host.resolve(100.0)
        assertEquals(FireroaststepStage.FIRST_ROAST.code, r.stageCode)
    }

    @Test
    fun `复焙区间温度归复焙阶`() {
        val r = host.resolve(140.0)
        assertEquals(FireroaststepStage.SECOND_ROAST.code, r.stageCode)
    }

    @Test
    fun `高温归足干阶`() {
        val r = host.resolve(180.0)
        assertEquals(FireroaststepStage.DRY.code, r.stageCode)
    }

    @Test
    fun `边界三十归低阶摊青`() {
        val r = host.resolve(FireroaststepConst.BOUNDARY_SPREAD_FIX)
        assertEquals(FireroaststepStage.SPREAD.code, r.stageCode)
    }

    @Test
    fun `边界八十归低阶杀青`() {
        val r = host.resolve(FireroaststepConst.BOUNDARY_FIX_FIRST)
        assertEquals(FireroaststepStage.FIX.code, r.stageCode)
    }

    @Test
    fun `边界一百二归低阶初焙`() {
        val r = host.resolve(FireroaststepConst.BOUNDARY_FIRST_SECOND)
        assertEquals(FireroaststepStage.FIRST_ROAST.code, r.stageCode)
    }

    @Test
    fun `边界一百五归低阶复焙`() {
        val r = host.resolve(FireroaststepConst.BOUNDARY_SECOND_DRY)
        assertEquals(FireroaststepStage.SECOND_ROAST.code, r.stageCode)
    }

    @Test
    fun `刚过三十落杀青阶`() {
        val r = host.resolve(30.01)
        assertEquals(FireroaststepStage.FIX.code, r.stageCode)
    }

    @Test
    fun `温度为 NaN 判非有限且阶码占位`() {
        val r = host.resolve(Double.NaN)
        assertEquals(FireroaststepConst.ERR_NOT_FINITE, r.errorCode)
        assertEquals(FireroaststepConst.STAGE_INVALID, r.stageCode)
    }

    @Test
    fun `低于绝对零度判越界`() {
        val r = host.resolve(-300.0)
        assertEquals(FireroaststepConst.ERR_TEMP_OUT, r.errorCode)
    }

    @Test
    fun `阶序推进逐级升高足干封顶`() {
        assertEquals(1, host.advance(0))
        assertEquals(4, host.advance(3))
        assertEquals(4, host.advance(4))
        assertEquals(FireroaststepConst.STAGE_INVALID, host.advance(-1))
    }

    @Test
    fun `边界温度识别为边界命中`() {
        assertTrue(host.isBoundary(80.0))
        assertFalse(host.isBoundary(50.0))
        assertFalse(host.isBoundary(Double.NaN))
    }

    @Test
    fun `同一温度两次落阶一致幂等`() {
        val first = host.resolve(95.0)
        val second = host.resolve(95.0)
        assertEquals(first.stageCode, second.stageCode)
        assertEquals(first.matchedBoundary, second.matchedBoundary, 1e-12)
    }

    // 手算：冷段 ≤COLD_LIMIT_C(80)，80.0 压线入冷段、80.01 出冷段；
    // 热段 >HOT_LIMIT_C(120)，120.0 压线不入热段、120.01 入热段。
    @Test
    fun `冷热段边界压线归属与邻外第一值`() {
        val atCold = host.resolve(80.0)
        assertTrue(host.isColdStage(atCold))
        assertFalse(host.isHotStage(atCold))
        assertFalse(host.isColdStage(host.resolve(80.01)))

        val atHot = host.resolve(120.0)
        assertFalse(host.isHotStage(atHot))
        assertFalse(host.isColdStage(atHot))
        assertTrue(host.isHotStage(host.resolve(120.01)))
    }

    // 手算：阶界归低阶，邻外第一值升入高阶：80.01>80 落初焙(2)，120.01>120 落复焙(3)，150.01>150 落足干(4)。
    @Test
    fun `三道阶界邻外第一值升入高阶`() {
        assertEquals(FireroaststepStage.FIRST_ROAST.code, host.resolve(80.01).stageCode)
        assertEquals(FireroaststepStage.SECOND_ROAST.code, host.resolve(120.01).stageCode)
        assertEquals(FireroaststepStage.DRY.code, host.resolve(150.01).stageCode)
    }

    @Test
    fun `区间判定温度落在阶带内外`() {
        assertTrue(host.isInBand(FireroaststepStage.FIX.code, 50.0))
        assertFalse(host.isInBand(FireroaststepStage.FIX.code, 90.0))
    }

    // 手算：预校验为 `< TEMP_MIN_C(-273.15)` 才越界，等于物理下限不越界；
    // 该温度 ≤30℃，归摊青阶，errorCode 为 OK。
    @Test
    fun `温度恰等于绝对零度下限判合法归摊青`() {
        val r = host.resolve(FireroaststepConst.TEMP_MIN_C)
        assertEquals(FireroaststepConst.OK, r.errorCode)
        assertEquals(FireroaststepStage.SPREAD.code, r.stageCode)
    }

    // 手算：杀青阶带为 (30, 80]，上沿 80 含边界、下沿 30 不含；
    // 80.0 落在带内，30.0 属摊青阶不落在杀青带。
    @Test
    fun `阶带上沿含边界下沿不含`() {
        assertTrue(host.isInBand(FireroaststepStage.FIX.code, FireroaststepConst.BOUNDARY_FIX_FIRST))
        assertFalse(host.isInBand(FireroaststepStage.FIX.code, FireroaststepConst.BOUNDARY_SPREAD_FIX))
    }

    @Test
    fun `工序连续覆盖判定`() {
        val results = listOf(host.resolve(20.0), host.resolve(50.0), host.resolve(100.0))
        assertTrue(stats.sequenceContinuous(results))
    }

    @Test
    fun `批次汇总按阶计数并统计边界命中`() {
        val results = listOf(
            host.resolve(20.0),
            host.resolve(80.0),
            host.resolve(100.0),
            host.resolve(150.0)
        )
        val summary = stats.summarize(results)
        assertEquals(4, summary.total)
        assertEquals(1, stats.countOfStage(results, FireroaststepStage.FIRST_ROAST.code))
        assertEquals(2, summary.boundaryHitCount)
    }

    @Test
    fun `时长标签阶序描述收尾线冷热段温差阶带出口`() {
        assertEquals(120, host.durationFor(FireroaststepStage.SPREAD.code))
        assertEquals(8, host.durationFor(FireroaststepStage.FIX.code))
        assertEquals(25, host.durationFor(FireroaststepStage.FIRST_ROAST.code))
        assertEquals(20, host.durationFor(FireroaststepStage.SECOND_ROAST.code))
        assertEquals(15, host.durationFor(FireroaststepStage.DRY.code))
        assertEquals(0, host.durationFor(-1))
        assertEquals("杀青", host.stageLabelOf(FireroaststepStage.FIX.code))
        assertEquals("", host.stageLabelOf(-1))
        assertEquals(listOf(0, 1, 2, 3, 4), host.orderedStageCodes())

        val fix = host.resolve(50.0)
        assertTrue(host.describe(fix).contains("杀青"))
        assertTrue(host.describe(fix).contains("50.0"))
        assertFalse(host.isFinishedLine(fix))
        assertTrue(host.isFinishedLine(host.resolve(80.0)))
        val nan = host.resolve(Double.NaN)
        assertFalse(host.isFinishedLine(nan))

        assertTrue(host.isColdStage(host.resolve(50.0)))
        assertFalse(host.isColdStage(host.resolve(180.0)))
        assertTrue(host.isHotStage(host.resolve(180.0)))
        assertFalse(host.isHotStage(host.resolve(50.0)))
        assertFalse(host.isColdStage(nan))
        assertFalse(host.isHotStage(nan))

        assertEquals(10.0, host.gapToNextOf(host.resolve(20.0)), 1e-12)
        assertEquals(0.0, host.gapToNextOf(nan), 1e-12)
        assertEquals(30.0 to 80.0, host.bandOf(FireroaststepStage.FIX.code))
        assertEquals(0.0 to 0.0, host.bandOf(-1))
    }

    @Test
    fun `汇总占比均温时长覆盖阶序断档空批与失败占比`() {
        val results = listOf(
            host.resolve(20.0),
            host.resolve(80.0),
            host.resolve(100.0),
            host.resolve(150.0)
        )
        assertEquals(20.0, stats.avgTempOfStage(results, 0), 1e-9)
        assertEquals(150.0, stats.avgTempOfStage(results, 3), 1e-9)
        assertEquals(0.0, stats.avgTempOfStage(results, 4), 1e-9)
        assertEquals(173, stats.totalMinutes(results))
        assertEquals(0.5, stats.coldRatio(results), 1e-9)
        assertEquals(0.25, stats.hotRatio(results), 1e-9)
        assertEquals(7.5, stats.avgGapToNext(results), 1e-9)
        assertEquals(87.5, stats.avgTemperature(results), 1e-9)
        assertEquals(listOf(0, 1, 2, 3), stats.coveredStageCodes(results))
        assertTrue(stats.sequenceContinuous(results))
        assertEquals(
            listOf(0 to 1, 1 to 1, 2 to 1, 3 to 1, 4 to 0),
            stats.stageCountOrdered(results)
        )
        assertEquals(4, stats.validCount(results))
        assertEquals(0.0, stats.errorRatio(results), 1e-9)

        val gap = listOf(host.resolve(20.0), host.resolve(100.0))
        assertEquals(listOf(0, 2), stats.coveredStageCodes(gap))
        assertFalse(stats.sequenceContinuous(gap))

        val mixed = results + host.resolve(Double.NaN)
        assertEquals(5, stats.summarize(mixed).total)
        assertEquals(1, stats.summarize(mixed).errorCount)
        assertEquals(0.2, stats.errorRatio(mixed), 1e-9)
        assertEquals(4, stats.validCount(mixed))

        val empty = emptyList<FireroaststepResult>()
        assertEquals(0, stats.validCount(empty))
        assertEquals(0.0, stats.errorRatio(empty), 1e-9)
        assertEquals(0.0, stats.avgTemperature(empty), 1e-9)
        assertEquals(0.0, stats.coldRatio(empty), 1e-9)
        assertEquals(0.0, stats.hotRatio(empty), 1e-9)
        assertEquals(0.0, stats.avgGapToNext(empty), 1e-9)
        assertTrue(stats.coveredStageCodes(empty).isEmpty())
        assertFalse(stats.sequenceContinuous(empty))
    }
}
