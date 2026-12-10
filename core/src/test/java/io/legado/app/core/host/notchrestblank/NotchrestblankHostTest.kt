package io.legado.app.core.host.notchrestblank

import io.legado.app.core.host.notchrestblank.NotchrestblankCalc
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卧凹托·六种兜底测试：覆盖六种形态识别、显式兜底器、确定对象、安全尺度、幂等与汇总。
 */
class NotchrestblankHostTest {

    private val host = NotchrestblankHost()

    /** 空峰形：峰数为 0，返空峰形兜底。 */
    @Test
    fun `零峰数识别为空峰形`() {
        val result = host.resolve(300.0, 60.0, 0)
        assertEquals(NotchrestblankCode.EMPTY_SHAPE, result.code)
    }

    /** 零峰高：峰高恰为 0，返零峰高兜底。 */
    @Test
    fun `零峰高识别为零峰高兜底`() {
        val result = host.resolve(300.0, 0.0, 5)
        assertEquals(NotchrestblankCode.ZERO_HEIGHT, result.code)
    }

    /** 负架长：长度为负，返负架长兜底。 */
    @Test
    fun `负架长识别为负架长兜底`() {
        val result = host.resolve(-10.0, 60.0, 5)
        assertEquals(NotchrestblankCode.NEG_LENGTH, result.code)
    }

    /** 参数全 NaN：架长峰高均 NaN，返全 NaN 兜底。 */
    @Test
    fun `全 NaN 识别为全 NaN 兜底`() {
        val result = host.resolve(Double.NaN, Double.NaN, 5)
        assertEquals(NotchrestblankCode.ALL_NAN, result.code)
    }

    /** 极巨：架长超上限，返极巨兜底。 */
    @Test
    fun `超上限识别为极巨兜底`() {
        val result = host.resolve(3000.0, 60.0, 5)
        assertEquals(NotchrestblankCode.HUGE, result.code)
    }

    /** 极微：架长低于下限，返极微兜底。 */
    @Test
    fun `低于下限识别为极微兜底`() {
        val result = host.resolve(5.0, 60.0, 5)
        assertEquals(NotchrestblankCode.TINY, result.code)
    }

    /** 正常入参：返成功码并回显原值。 */
    @Test
    fun `正常入参回显原值`() {
        val result = host.resolve(300.0, 60.0, 5)
        assertEquals(NotchrestblankCode.OK, result.code)
        assertEquals(300.0, result.safeLength, 1e-9)
        assertEquals(60.0, result.safeHeight, 1e-9)
        assertEquals(5, result.safeCount)
    }

    /** 兜底对象非空：六种形态结果全部可取值。 */
    @Test
    fun `兜底结果不为空`() {
        assertNotNull(host.emptyShape())
        assertNotNull(host.zeroHeight())
        assertNotNull(host.negativeLength())
        assertNotNull(host.allNaN())
        assertNotNull(host.huge())
        assertNotNull(host.tiny())
    }

    /** 安全尺度在工艺上下限内：兜底值不能仍是非法尺寸。 */
    @Test
    fun `兜底安全值落在尺度内`() {
        val list = listOf(
            host.emptyShape(),
            host.zeroHeight(),
            host.negativeLength(),
            host.allNaN(),
            host.huge(),
            host.tiny(),
        )
        list.forEach {
            assertTrue(it.safeLength in NotchrestblankLimit.MIN_LENGTH..NotchrestblankLimit.MAX_LENGTH)
            assertTrue(it.safeHeight in NotchrestblankLimit.MIN_HEIGHT..NotchrestblankLimit.MAX_HEIGHT)
            assertTrue(it.safeCount in 1..NotchrestblankLimit.MAX_COUNT)
        }
    }

    /** 显式兜底一：空峰形补默认五峰。 */
    @Test
    fun `显式空峰形兜底补五峰`() {
        val result = host.emptyShape()
        assertEquals(NotchrestblankCode.EMPTY_SHAPE, result.code)
        assertEquals(NotchrestblankLimit.SAFE_COUNT, result.safeCount)
    }

    /** 显式兜底二：零峰高补默认峰高。 */
    @Test
    fun `显式零峰高兜底补峰高`() {
        val result = host.zeroHeight()
        assertEquals(NotchrestblankCode.ZERO_HEIGHT, result.code)
        assertEquals(NotchrestblankLimit.SAFE_HEIGHT, result.safeHeight, 1e-9)
    }

    /** 显式兜底三：负架长补默认架长。 */
    @Test
    fun `显式负架长兜底补架长`() {
        val result = host.negativeLength()
        assertEquals(NotchrestblankCode.NEG_LENGTH, result.code)
        assertEquals(NotchrestblankLimit.SAFE_LENGTH, result.safeLength, 1e-9)
    }

    /** 显式兜底四：全 NaN 整组回默认尺度。 */
    @Test
    fun `显式全 NaN 兜底回默认尺度`() {
        val result = host.allNaN()
        assertEquals(NotchrestblankCode.ALL_NAN, result.code)
    }

    /** 显式兜底五：极巨压回默认尺度。 */
    @Test
    fun `显式极巨兜底压回默认尺度`() {
        val result = host.huge()
        assertEquals(NotchrestblankCode.HUGE, result.code)
    }

    /** 显式兜底六：极微补到默认尺度。 */
    @Test
    fun `显式极微兜底补到默认尺度`() {
        val result = host.tiny()
        assertEquals(NotchrestblankCode.TINY, result.code)
    }

    /** 幂等：同一入参连解两次，码与安全值一致。 */
    @Test
    fun `同一入参复解结果一致`() {
        assertTrue(host.isIdempotent(-1.0, 60.0, 5))
    }

    /** 单项 NaN：按脏值走全 NaN 兜底，不漏判。 */
    @Test
    fun `单项 NaN 走全 NaN 兜底`() {
        val result = host.resolve(Double.NaN, 60.0, 5)
        assertEquals(NotchrestblankCode.ALL_NAN, result.code)
    }

    /** 负峰数：按空峰形兜底。 */
    @Test
    fun `负峰数按空峰形兜底`() {
        val result = host.resolve(300.0, 60.0, -2)
        assertEquals(NotchrestblankCode.EMPTY_SHAPE, result.code)
    }

    /** 汇总：按状态码分组计数。 */
    @Test
    fun `汇总按码分组计数`() {
        val stats = NotchrestblankStats()
        stats.record(host.resolve(-1.0, 60.0, 5))
        stats.record(host.resolve(300.0, 60.0, 5))
        val report = stats.summarize()
        assertEquals(2, report.total)
        assertEquals(1, report.normalCount)
        assertEquals(1, report.byCode[NotchrestblankCode.NEG_LENGTH])
    }

    /** 兜底命中率：触发兜底条数占比。 */
    @Test
    fun `汇总兜底命中率正确`() {
        val stats = NotchrestblankStats()
        stats.record(host.resolve(-1.0, 60.0, 5))
        stats.record(host.resolve(300.0, 60.0, 5))
        assertEquals(0.5, stats.fallbackRate(), 1e-9)
    }

    @Test
    fun `count over max and height bounds classify`() {
        assertEquals(NotchrestblankCode.HUGE, host.resolve(300.0, 60.0, 40).code)
        assertEquals(NotchrestblankCode.HUGE, host.resolve(300.0, 400.0, 5).code)
        assertEquals(NotchrestblankCode.TINY, host.resolve(300.0, 5.0, 5).code)
    }

    @Test
    fun `distinct fallback codes and empty report`() {
        val results = listOf(host.resolve(-1.0, 60.0, 5), host.resolve(300.0, 60.0, 5), host.resolve(300.0, 60.0, 5))
        assertEquals(1, host.distinctFallbackCodes(results).size)
        val empty = NotchrestblankStats().summarize()
        assertEquals(0, empty.total)
        assertEquals(0.0, empty.normalRate, 1e-9)
        assertEquals(0.0, NotchrestblankStats().fallbackRate(), 1e-9)
    }

    @Test
    fun `count of code and has code`() {
        val stats = NotchrestblankStats()
        stats.record(host.resolve(-1.0, 60.0, 5))
        assertEquals(1, stats.countOfCode(NotchrestblankCode.NEG_LENGTH))
        assertTrue(stats.hasCode(NotchrestblankCode.NEG_LENGTH))
        assertFalse(stats.hasCode(NotchrestblankCode.TINY))
    }

    @Test
    fun `resolve all preserves length and code table`() {
        val items = listOf(Triple(300.0, 60.0, 5), Triple(5.0, 60.0, 5))
        assertEquals(2, host.resolveAll(items).size)
        assertEquals(6, NotchrestblankCalc.fallbackCodeCount())
        assertEquals("未分类兜底", NotchrestblankCalc.labelOf(999))
        assertTrue(host.isSafeResult(host.resolve(300.0, 60.0, 5)))
    }
}
