package io.legado.app.core.host.rimbreakblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六种兜底宿主单测：覆盖六类输入、空态、幂等、回填安全值与汇总。 */
class RimBreakBlankHostTest {

    private val host = RimBreakBlankHost

    @Test
    fun `空箕身返回 EMPTY_BODY`() {
        val r = host.resolve(RimBreakBlankInput(Double.NaN, Double.NaN, Double.NaN, empty = true))
        assertEquals(FallbackKind.EMPTY_BODY, r.kind)
        assertEquals(BLANK_EMPTY, r.code)
    }

    @Test
    fun `零箕口宽返回 ZERO_MOUTH`() {
        val r = host.resolve(0.0, 20.0, 10.0)
        assertEquals(FallbackKind.ZERO_MOUTH, r.kind)
        assertEquals(BLANK_ZERO_MOUTH, r.code)
    }

    @Test
    fun `负帮高返回 NEG_HEIGHT`() {
        val r = host.resolve(30.0, 20.0, -3.0)
        assertEquals(FallbackKind.NEG_HEIGHT, r.kind)
        assertEquals(BLANK_NEG_HEIGHT, r.code)
    }

    @Test
    fun `参数全 NaN 返回 ALL_NAN`() {
        val r = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(FallbackKind.ALL_NAN, r.kind)
        assertEquals(BLANK_ALL_NAN, r.code)
    }

    @Test
    fun `极巨输入返回 OVERSIZE`() {
        val r = host.resolve(200.0, 20.0, 10.0)
        assertEquals(FallbackKind.OVERSIZE, r.kind)
        assertEquals(BLANK_OVERSIZE, r.code)
    }

    @Test
    fun `极微输入返回 UNDERSIZE`() {
        val r = host.resolve(5.0, 20.0, 10.0)
        assertEquals(FallbackKind.UNDERSIZE, r.kind)
        assertEquals(BLANK_UNDERSIZE, r.code)
    }

    @Test
    fun `正常输入返回 NORMAL`() {
        val r = host.resolve(30.0, 20.0, 10.0)
        assertEquals(FallbackKind.NORMAL, r.kind)
        assertEquals(BLANK_OK, r.code)
    }

    @Test
    fun `三尺寸上限闭端归正常`() {
        // 口宽 120、深 60、帮高 30 为各上限闭端，不越上限，落正常。
        val r = host.resolve(120.0, 60.0, 30.0)
        assertEquals(FallbackKind.NORMAL, r.kind)
        assertEquals(BLANK_OK, r.code)
    }

    @Test
    fun `三尺寸下限闭端归正常`() {
        // 口宽 10、深 5、帮高 2 为各下限闭端，不低于下限，落正常。
        val r = host.resolve(10.0, 5.0, 2.0)
        assertEquals(FallbackKind.NORMAL, r.kind)
        assertEquals(BLANK_OK, r.code)
    }

    @Test
    fun `紧邻口宽上界外判极巨`() {
        // 120.01 > MOUTH_MAX=120.0，越出闭区间上限，归极巨。
        val r = host.resolve(120.01, 20.0, 10.0)
        assertEquals(FallbackKind.OVERSIZE, r.kind)
    }

    @Test
    fun `紧邻口宽下界外判极微`() {
        // 9.99 < MOUTH_MIN=10.0，越出闭区间下限，归极微。
        val r = host.resolve(9.99, 20.0, 10.0)
        assertEquals(FallbackKind.UNDERSIZE, r.kind)
    }

    @Test
    fun `六个具名兜底入口结果均非空`() {
        assertNotNull(host.resolveEmpty())
        assertNotNull(host.resolveZeroMouth())
        assertNotNull(host.resolveNegativeHeight())
        assertNotNull(host.resolveAllNan())
        assertNotNull(host.resolveOversize())
        assertNotNull(host.resolveUndersize())
    }

    @Test
    fun `六类兜底逐条解析不抛异常`() {
        val inputs = listOf(
            RimBreakBlankInput(Double.NaN, Double.NaN, Double.NaN, empty = true),
            RimBreakBlankInput(0.0, 20.0, 10.0),
            RimBreakBlankInput(30.0, 20.0, -3.0),
            RimBreakBlankInput(Double.NaN, Double.NaN, Double.NaN),
            RimBreakBlankInput(200.0, 20.0, 10.0),
            RimBreakBlankInput(5.0, 20.0, 10.0)
        )
        val results = inputs.map { host.resolve(it) }
        assertEquals(6, results.size)
    }

    @Test
    fun `兜底结果三项产物置零`() {
        val r = host.resolveOversize()
        assertEquals(0.0, r.capacityLiter, 1e-9)
        assertEquals(0.0, r.stripUsageCm, 1e-9)
        assertEquals(0.0, r.tossAmplitude, 1e-9)
    }

    @Test
    fun `兜底分支 kind 与 code 均非空`() {
        val r = host.resolveAllNan()
        assertNotNull(r.kind)
        assertTrue(r.code != BLANK_OK)
    }

    @Test
    fun `重复解析幂等一致`() {
        assertEquals(host.resolve(200.0, 20.0, 10.0), host.resolve(200.0, 20.0, 10.0))
    }

    @Test
    fun `全 NaN 回填安全下限`() {
        val r = host.resolveAllNan()
        assertEquals(BlankBound.SAFE_MOUTH, r.mouthWidth, 1e-9)
        assertEquals(BlankBound.SAFE_DEPTH, r.depth, 1e-9)
        assertEquals(BlankBound.SAFE_HEIGHT, r.sideHeight, 1e-9)
    }

    @Test
    fun `极巨回填安全下限而非保留越界值`() {
        val r = host.resolveOversize()
        assertTrue(r.mouthWidth <= BlankBound.MOUTH_MAX)
        assertTrue(r.sideHeight <= BlankBound.HEIGHT_MAX)
    }

    @Test
    fun `单项 NaN 记 407 其他非法`() {
        val r = host.resolve(Double.NaN, 20.0, 10.0)
        assertEquals(BLANK_OTHER, r.code)
    }

    @Test
    fun `批次汇总统计兜底命中`() {
        val results = listOf(
            host.resolveEmpty(),
            host.resolveZeroMouth(),
            host.resolve(30.0, 20.0, 10.0)
        )
        val stats = RimBreakBlankStats.summarize(results)
        assertEquals(3, stats.total)
        assertEquals(1, stats.normalCount)
        assertEquals(2, stats.fallbackCount)
        assertTrue(stats.allResolved)
    }
}
