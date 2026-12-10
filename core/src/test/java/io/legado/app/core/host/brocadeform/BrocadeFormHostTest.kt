package io.legado.app.core.host.brocadeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * brocadeform 单测：覆盖正常折算、零值/负值/NaN/越界、方幅缺省、幂等与空批次统计。
 */
class BrocadeFormHostTest {

    private val host = BrocadeFormHost()
    private val stats = BrocadeFormStats()

    @Test
    fun `正常折算面积等于门幅乘匹长`() {
        val outcome = host.compute(widthCm = 50.0, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(FormCode.OK, outcome.code)
        assertEquals(5000.0, outcome.model.areaCm2, 1e-9)
    }

    @Test
    fun `总投纬数等于纬密乘匹长`() {
        val outcome = host.compute(widthCm = 50.0, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(FormCode.OK, outcome.code)
        assertEquals(2000.0, outcome.model.totalWefts, 1e-9)
    }

    @Test
    fun `需经线总长等于经线数乘匹长`() {
        val outcome = host.compute(widthCm = 50.0, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(FormCode.OK, outcome.code)
        assertEquals(100000.0, outcome.model.warpLengthCm, 1e-9)
    }

    @Test
    fun `缺省匹长按方幅取门幅`() {
        val outcome = host.compute(widthCm = 40.0, density = 10.0, warpEnds = 800L)
        assertEquals(FormCode.OK, outcome.code)
        assertEquals(40.0, outcome.model.lengthCm, 1e-9)
        assertEquals(1600.0, outcome.model.areaCm2, 1e-9)
    }

    @Test
    fun `显式匹长覆盖方幅缺省`() {
        val outcome = host.compute(widthCm = 40.0, density = 10.0, warpEnds = 800L, lengthCm = 25.0)
        assertEquals(FormCode.OK, outcome.code)
        assertEquals(25.0, outcome.model.lengthCm, 1e-9)
        assertEquals(1000.0, outcome.model.areaCm2, 1e-9)
    }

    @Test
    fun `门幅为零返回零幅错误码不抛异常`() {
        val outcome = host.compute(widthCm = 0.0, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(FormCode.ERR_ZERO_WIDTH, outcome.code)
        assertTrue(outcome.model.areaCm2 == 0.0)
    }

    @Test
    fun `纬密为零返回零纬密错误码`() {
        val outcome = host.compute(widthCm = 50.0, density = 0.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(FormCode.ERR_ZERO_DENSITY, outcome.code)
    }

    @Test
    fun `负经线数返回负数错误码`() {
        val outcome = host.compute(widthCm = 50.0, density = 20.0, warpEnds = -1L, lengthCm = 100.0)
        assertEquals(FormCode.ERR_NEGATIVE, outcome.code)
    }

    @Test
    fun `门幅为 NaN 返回脏值错误码`() {
        val outcome = host.compute(widthCm = Double.NaN, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(FormCode.ERR_NAN, outcome.code)
    }

    @Test
    fun `超上限返回溢出错误码`() {
        val outcome = host.compute(widthCm = 5000.0, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(FormCode.ERR_OVERFLOW, outcome.code)
    }

    @Test
    fun `反推经密等于经线数除门幅`() {
        val outcome = host.compute(widthCm = 50.0, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(20.0, outcome.model.warpDensity, 1e-9)
    }

    @Test
    fun `零幅分支安全空态不触发除零`() {
        val outcome = host.compute(widthCm = 0.0, density = 20.0, warpEnds = 1000L, lengthCm = 100.0)
        assertEquals(0.0, outcome.model.warpDensity, 1e-9)
        assertTrue(outcome.model.weftsPerArea() == 0.0)
    }

    @Test
    fun `同一入参两次折算结果一致幂等`() {
        val first = host.compute(widthCm = 33.0, density = 12.0, warpEnds = 666L, lengthCm = 44.0)
        val second = host.compute(widthCm = 33.0, density = 12.0, warpEnds = 666L, lengthCm = 44.0)
        assertEquals(first.model, second.model)
        assertEquals(first.code, second.code)
    }

    @Test
    fun `空批次统计返回零值外壳`() {
        val empty = stats.summarize(emptyList())
        assertEquals(0, empty.count)
        assertEquals(0.0, empty.totalArea, 1e-9)
        assertEquals(0.0, empty.avgWefts, 1e-9)
    }

    @Test
    fun `批次统计面积与投纬求和正确`() {
        val a = host.compute(20.0, 10.0, 400L, 50.0).model
        val b = host.compute(30.0, 20.0, 900L, 60.0).model
        val summary = stats.summarize(listOf(a, b))
        assertEquals(2, summary.count)
        assertEquals(1000.0 + 1800.0, summary.totalArea, 1e-9)
        assertEquals(500.0 + 1200.0, summary.totalWefts, 1e-9)
    }

    @Test
    fun `按新匹长复算面积随匹长线性缩放`() {
        val base = host.compute(40.0, 10.0, 800L, lengthCm = 20.0).model
        val rescaled = host.rescaleByLength(base, 40.0)
        assertEquals(FormCode.OK, rescaled.code)
        assertEquals(1600.0, rescaled.model.areaCm2, 1e-9)
        assertEquals(400.0, rescaled.model.totalWefts, 1e-9)
    }

    @Test
    fun `zero length and negative length own codes`() {
        val zero = host.compute(50.0, 20.0, 1000L, lengthCm = 0.0)
        assertEquals(FormCode.ERR_ZERO_LENGTH, zero.code)
        val neg = host.compute(50.0, 20.0, 1000L, lengthCm = -1.0)
        assertEquals(FormCode.ERR_NEGATIVE, neg.code)
    }

    @Test
    fun `model helpers stay consistent`() {
        val m = host.compute(50.0, 20.0, 1000L, lengthCm = 100.0).model
        assertEquals(0.05, m.widthPerWarp(), 1e-9)
        assertTrue(m.weftCountConsistent())
        assertTrue(m.isValid())
        assertTrue(m.areaChi() > 0.0)
    }

    @Test
    fun `density buckets split low mid high`() {
        val low = host.compute(20.0, 5.0, 400L, 50.0).model
        val mid = host.compute(20.0, 20.0, 400L, 50.0).model
        val high = host.compute(20.0, 40.0, 400L, 50.0).model
        val summary = stats.summarize(listOf(low, mid, high))
        assertEquals(1, summary.lowDensityCount)
        assertEquals(1, summary.midDensityCount)
        assertEquals(1, summary.highDensityCount)
    }

    @Test
    fun `heaviest area and longest warp pick winners`() {
        val a = host.compute(20.0, 10.0, 400L, 50.0).model
        val b = host.compute(30.0, 20.0, 900L, 60.0).model
        assertEquals(b, stats.heaviestByArea(listOf(a, b)))
        assertEquals(b, stats.longestWarpLine(listOf(a, b)))
    }

    @Test
    fun `batch ratios and warp ends sum`() {
        val a = host.compute(20.0, 10.0, 400L, 50.0).model
        val b = host.compute(30.0, 20.0, 900L, 60.0).model
        assertEquals(1300L, stats.totalWarpEnds(listOf(a, b)))
        assertEquals(10.0, stats.densityRange(listOf(a, b)), 1e-9)
        assertEquals(1.8, stats.areaSpread(listOf(a, b)), 1e-9)
    }

    @Test
    fun `summarizeOutcomes keeps only ok models`() {
        val ok = host.compute(20.0, 10.0, 400L, 50.0)
        val bad = host.compute(0.0, 20.0, 1000L, 100.0)
        val summary = stats.summarizeOutcomes(listOf(ok, bad))
        assertEquals(1, summary.count)
    }

    @Test
    fun `rescale rejects zero new length`() {
        val base = host.compute(40.0, 10.0, 800L, lengthCm = 20.0).model
        val bad = host.rescaleByLength(base, 0.0)
        assertTrue(bad.code != FormCode.OK)
    }

    @Test
    fun `upper bound equality passes`() {
        val outcome = host.compute(
            widthCm = FORM_MAX_WIDTH_CM,
            density = 20.0,
            warpEnds = FORM_MAX_WARP_ENDS,
            lengthCm = 100.0
        )
        assertEquals(FormCode.OK, outcome.code)
        assertEquals(FORM_MAX_WARP_ENDS / FORM_MAX_WIDTH_CM, outcome.model.warpDensity, 1e-9)
    }

    @Test
    fun `infinite input rejected as dirty`() {
        val outcome = host.compute(
            widthCm = Double.POSITIVE_INFINITY,
            density = 20.0,
            warpEnds = 1000L,
            lengthCm = 100.0
        )
        assertEquals(FormCode.ERR_NAN, outcome.code)
    }

    @Test
    fun `rescale overflow and negative new length own codes`() {
        val base = host.compute(40.0, 10.0, 800L, lengthCm = 20.0).model
        val overflow = host.rescaleByLength(base, FORM_MAX_LENGTH_CM + 1.0)
        assertEquals(FormCode.ERR_OVERFLOW, overflow.code)
        val negative = host.rescaleByLength(base, -1.0)
        assertEquals(FormCode.ERR_NEGATIVE, negative.code)
    }

    @Test
    fun `helper alias and per-area density`() {
        val m = host.compute(50.0, 20.0, 1000L, lengthCm = 100.0).model
        assertEquals(m.warpDensity, m.warpEndsPerCm(), 1e-9)
        assertEquals(0.4, m.weftsPerArea(), 1e-9)
    }

    @Test
    fun `stats valid count and per-area weft ratio`() {
        val a = host.compute(20.0, 10.0, 400L, 50.0).model
        val b = host.compute(30.0, 20.0, 900L, 60.0).model
        assertEquals(2, stats.validFormCount(listOf(a, b)))
        assertEquals(1700.0 / 2800.0, stats.averageWeftsPerArea(listOf(a, b)), 1e-9)
    }

    @Test
    fun `empty batch heaviest falls back to empty model`() {
        assertEquals(FORM_EMPTY_MODEL, stats.heaviestByArea(emptyList()))
    }
}
