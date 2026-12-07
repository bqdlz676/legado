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
}
