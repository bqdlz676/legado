package io.legado.app.core.host.sealfaceblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 印面兜底测试：六种坏输入各归确定类别、修复默认值、合规直通、优先级与幂等齐套。
 * 口径：任何输入都不允许返回 null 或抛异常。
 */
class SealfaceBlankHostTest {

    private val host = SealfaceBlankHost()

    @Test
    fun `边长为零归空印面`() {
        val fallback = host.repair(BlankInput(0.0, 8.0, 4))
        assertEquals(BlankKind.EMPTY_FACE, fallback.kind)
        assertFalseValid(fallback)
    }

    @Test
    fun `台高为零归零印台高`() {
        val fallback = host.repair(BlankInput(20.0, 0.0, 4))
        assertEquals(BlankKind.ZERO_PLINTH, fallback.kind)
        assertFalseValid(fallback)
    }

    @Test
    fun `字数为负归负字数`() {
        val fallback = host.repair(BlankInput(20.0, 8.0, -2))
        assertEquals(BlankKind.NEGATIVE_CHARS, fallback.kind)
        assertFalseValid(fallback)
    }

    @Test
    fun `边长台高双 NaN 归参数全 NaN`() {
        val fallback = host.repair(BlankInput(Double.NaN, Double.NaN, 4))
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
        assertFalseValid(fallback)
    }

    @Test
    fun `边长超上限归极巨`() {
        val fallback = host.repair(BlankInput(200.0, 8.0, 4))
        assertEquals(BlankKind.OVERSIZE, fallback.kind)
        assertFalseValid(fallback)
    }

    @Test
    fun `边长低于下限归极微`() {
        val fallback = host.repair(BlankInput(2.0, 8.0, 4))
        assertEquals(BlankKind.UNDERSIZE, fallback.kind)
        assertFalseValid(fallback)
    }

    @Test
    fun `兜底结论对象恒不为空`() {
        val fallback = host.repair(BlankInput(Double.NaN, -1.0, -9))
        assertNotNull(fallback)
        assertNotNull(fallback.reason)
        assertTrue(fallback.reason.isNotEmpty())
    }

    @Test
    fun `全 NaN 修复回默认闲章尺度`() {
        val fallback = host.repair(BlankInput(Double.NaN, Double.NaN, 4))
        assertEquals(BLANK_DEFAULT_SIDE_MM, fallback.repairedSideMm, 0.0001)
        assertEquals(BLANK_DEFAULT_PLINTH_MM, fallback.repairedPlinthMm, 0.0001)
        assertEquals(BLANK_DEFAULT_CHARS, fallback.repairedChars)
    }

    @Test
    fun `兜底修复字数恒不少于一字`() {
        val fallback = host.repair(BlankInput(0.0, 0.0, -12))
        assertTrue(fallback.repairedChars >= 1)
    }

    @Test
    fun `合规参数原样直通并标有效`() {
        val fallback = host.repair(BlankInput(20.0, 8.0, 4))
        assertEquals(BlankKind.NONE, fallback.kind)
        assertTrue(fallback.valid)
        assertEquals(20.0, fallback.repairedSideMm, 0.0001)
    }

    @Test
    fun `同一输入重复兜底幂等一致`() {
        val input = BlankInput(0.0, 8.0, -2)
        val first = host.repair(input)
        val second = host.repair(input)
        assertEquals(first.kind, second.kind)
        assertEquals(first.repairedSideMm, second.repairedSideMm, 0.0001)
        assertEquals(first.repairedChars, second.repairedChars)
    }

    @Test
    fun `优先级负字数先于空印面`() {
        val fallback = host.repair(BlankInput(0.0, 8.0, -1))
        assertEquals(BlankKind.NEGATIVE_CHARS, fallback.kind)
    }

    @Test
    fun `单边长 NaN 归空印面`() {
        val fallback = host.repair(BlankInput(Double.NaN, 8.0, 4))
        assertEquals(BlankKind.EMPTY_FACE, fallback.kind)
    }

    @Test
    fun `台高超上限归极巨`() {
        val fallback = host.repair(BlankInput(20.0, 80.0, 4))
        assertEquals(BlankKind.OVERSIZE, fallback.kind)
    }

    @Test
    fun `台高低于下限归极微`() {
        val fallback = host.repair(BlankInput(20.0, 1.0, 4))
        assertEquals(BlankKind.UNDERSIZE, fallback.kind)
    }

    @Test
    fun `空统计计数与哨兵修复尺度符合约定`() {
        val stats = SealfaceBlankStats.Empty
        assertEquals(0, stats.totalRepair)
        assertEquals(0, stats.fallbackCount)
        assertTrue(stats.lastRepairedSideMm.isNaN())
        assertEquals(0.0, stats.fallbackRate(), 0.0001)
    }

    @Test
    fun `统计件累计兜底直通与六类分流`() {
        val bad = host.repair(BlankInput(0.0, 8.0, 4))
        val ok = host.repair(BlankInput(20.0, 8.0, 4))
        var stats = SealfaceBlankStats.Empty
        stats = SealfaceBlankStats.record(stats, bad)
        stats = SealfaceBlankStats.record(stats, ok)
        assertEquals(2, stats.totalRepair)
        assertEquals(1, stats.fallbackCount)
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.emptyFaceCount)
        assertEquals(BlankKind.NONE, stats.lastKind)
    }

    /** 辅助断言：兜底类别必须标无效，避免测试里重复写同类判断。 */
    private fun assertFalseValid(fallback: BlankFallback) {
        assertTrue(!fallback.valid)
    }

    // 主路径：无输入迂回返回全 NaN 类别，修复回默认闲章尺度。
    @Test
    fun `default fallback carries all nan and default scale`() {
        val fallback = host.defaultFallback()
        assertEquals(BlankKind.ALL_NAN, fallback.kind)
        assertEquals(BLANK_DEFAULT_SIDE_MM, fallback.repairedSideMm, 0.0001)
        assertEquals(BLANK_DEFAULT_PLINTH_MM, fallback.repairedPlinthMm, 0.0001)
        assertEquals(BLANK_DEFAULT_CHARS, fallback.repairedChars)
    }

    // 边界：合规直通原值恰等于默认尺度，复核判定记真。
    @Test
    fun `直通原值等于默认尺度判为修回默认`() {
        val fallback = host.repair(BlankInput(20.0, 8.0, 4))
        assertTrue(host.repairedToDefault(fallback))
    }
}
