package io.legado.app.core.host.splitedgeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 兜底包测试：六种输入各返确定对象、回补夹补、正常态、幂等、批量统计与空态。
class SplitedgeblankHostTest {

    private val host = SplitedgeblankHost()

    @Test
    fun `空扇面返空标签并回补`() {
        val model = host.emptyFan()
        assertEquals(TAG_EMPTY, model.tag)
        assertTrue(model.isRecovered())
        assertTrue(model.safeDiameter > 0.0)
    }

    @Test
    fun `零扇面径回补下限径`() {
        val model = host.zeroDiameter()
        assertEquals(TAG_ZERO, model.tag)
        assertTrue(model.safeDiameter >= BLANK_DIAMETER_MIN)
    }

    @Test
    fun `负柄长夹回零位`() {
        val model = host.negativeHandle()
        assertEquals(TAG_NEG_HANDLE, model.tag)
        assertTrue(model.safeHandle >= BLANK_HANDLE_MIN)
    }

    @Test
    fun `全 NaN 按默认形制回补`() {
        val model = host.allNaN()
        assertEquals(TAG_ALL_NAN, model.tag)
        assertEquals(FALLBACK_DIAMETER, model.safeDiameter, 1e-9)
    }

    @Test
    fun `极巨夹回上限`() {
        val model = host.huge()
        assertEquals(TAG_HUGE, model.tag)
        assertTrue(model.safeDiameter <= BLANK_DIAMETER_MAX)
    }

    @Test
    fun `极微抬回下限`() {
        val model = host.tiny()
        assertEquals(TAG_TINY, model.tag)
        assertTrue(model.safeDiameter >= BLANK_DIAMETER_MIN)
    }

    @Test
    fun `正常参数不回补`() {
        val model = host.guard(20.0, 10.0, 12)
        assertEquals(TAG_NORMAL, model.tag)
        assertFalse(model.isRecovered())
    }

    @Test
    fun `回补说明文字非空`() {
        val model = host.guard(0.0, 10.0, 12)
        assertTrue(model.reason.isNotEmpty())
    }

    @Test
    fun `径为零判零扇面`() {
        val model = host.guard(0.0, 10.0, 12)
        assertEquals(TAG_ZERO, model.tag)
    }

    @Test
    fun `柄长为负判负柄长`() {
        val model = host.guard(20.0, -2.0, 10)
        assertEquals(TAG_NEG_HANDLE, model.tag)
    }

    @Test
    fun `径超上限判极巨`() {
        val model = host.guard(90.0, 10.0, 10)
        assertEquals(TAG_HUGE, model.tag)
    }

    @Test
    fun `径低于下限判极微`() {
        val model = host.guard(0.5, 10.0, 10)
        assertEquals(TAG_TINY, model.tag)
    }

    @Test
    fun `双 NaN 加负骨数判全 NaN`() {
        val model = host.guard(Double.NaN, Double.NaN, -1)
        assertEquals(TAG_ALL_NAN, model.tag)
    }

    @Test
    fun `重复兜底幂等一致`() {
        val first = host.guard(0.0, -3.0, 40)
        val second = host.guard(0.0, -3.0, 40)
        assertEquals(first.fingerprint(), second.fingerprint())
    }

    @Test
    fun `回补骨数不低于下限`() {
        val model = host.guard(20.0, 10.0, 0)
        assertTrue(model.safeRibs >= BLANK_RIBS_MIN)
    }

    @Test
    fun `回补骨数不超上限`() {
        val model = host.guard(20.0, 10.0, 40)
        assertTrue(model.safeRibs <= BLANK_RIBS_MAX)
    }

    @Test
    fun `批量统计六种标签计数`() {
        val items = host.guardBatch(
            listOf(
                Triple(Double.NaN, Double.NaN, EMPTY_RIB_MARKER),
                Triple(0.0, 10.0, 12),
                Triple(20.0, -2.0, 12),
                Triple(Double.NaN, Double.NaN, -1),
                Triple(90.0, 10.0, 12),
                Triple(0.5, 10.0, 12)
            )
        )
        val stats = SplitedgeblankStatsCollector().tally(items)
        assertEquals(6, stats.total)
        assertEquals(1, stats.emptyCount)
        assertEquals(1, stats.zeroCount)
        assertEquals(1, stats.negHandleCount)
        assertEquals(1, stats.nanCount)
        assertEquals(1, stats.hugeCount)
        assertEquals(1, stats.tinyCount)
    }

    @Test
    fun `空批量统计回落零`() {
        val stats = SplitedgeblankStatsCollector().tally(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, SplitedgeblankStatsCollector().recoveryRate(stats), 1e-9)
    }

    @Test
    fun `回补条数等于兜底标签数`() {
        val items = listOf(host.emptyFan(), host.zeroDiameter(), host.guard(20.0, 10.0, 12))
        val stats = SplitedgeblankStatsCollector().tally(items)
        assertEquals(2, stats.recovered)
        assertEquals(1, stats.normal)
    }

    @Test
    fun `极巨柄长夹回上限`() {
        val model = host.guard(20.0, 72.0, 12)
        assertEquals(TAG_HUGE, model.tag)
        assertTrue(model.safeHandle <= BLANK_HANDLE_MAX)
    }
}
