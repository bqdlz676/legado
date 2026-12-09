package io.legado.app.core.host.readtimer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读计时 Host 测试：逐类核对暂停/切后台/超时上限/负数时长四类边界，覆盖空态、极端值与确定性。
 * 为什么每个用例先断言状态类型再断言值：状态归类错了，时长口径再对也算漂移。
 */
class ReadTimerHostTest {

    private val host = ReadTimerHost()
    private val stats = ReadTimerStats()
    private val nowMs = 1_700_000_000_000L

    /** 正常阅读中：净时长在区间内、无暂停无后台，原值透传。 */
    @Test
    fun `正常阅读中透传`() {
        val result = host.evaluate(5_000L, 0L, 0L, nowMs)
        assertTrue(result is TimerResult.Running)
        assertEquals(5_000L, (result as TimerResult.Running).netMs)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 暂停边界：存在暂停时长，归 Paused，净时长不计暂停。 */
    @Test
    fun `暂停中兜底`() {
        val result = host.evaluate(4_000L, 1_200L, 0L, nowMs)
        assertTrue(result is TimerResult.Paused)
        assertEquals(4_000L, (result as TimerResult.Paused).netMs)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 切后台边界：后台离开超阈值，归 Backgrounded，给出续读出口。 */
    @Test
    fun `切后台兜底`() {
        val result = host.evaluate(3_000L, 0L, 60_000L, nowMs)
        assertTrue(result is TimerResult.Backgrounded)
        assertEquals(3_000L, (result as TimerResult.Backgrounded).netMs)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 后台未超阈值：仍按暂停口径处理，不判后台离开。 */
    @Test
    fun `后台短时离开按暂停`() {
        val result = host.evaluate(3_000L, 0L, 10_000L, nowMs)
        assertTrue(result is TimerResult.Paused)
    }

    /** 超时上限边界：净阅读超上限，归 OverLimit，截断到上限。 */
    @Test
    fun `超时上限截断`() {
        val result = host.evaluate(ReadTimerBounds.MAX_SESSION_MS + 1L, 0L, 0L, nowMs)
        assertTrue(result is TimerResult.OverLimit)
        assertEquals(ReadTimerBounds.MAX_SESSION_MS, (result as TimerResult.OverLimit).cappedMs)
        assertTrue(result.reason.isNotEmpty())
    }

    /** 负数时长边界：任一三段为负，归 Invalid，不产生净时长。 */
    @Test
    fun `负数时长兜底`() {
        val result = host.evaluate(-1L, 0L, 0L, nowMs)
        assertTrue(result is TimerResult.Invalid)
        assertEquals(0L, host.netMsOf(result))
        assertTrue(result.reason.isNotEmpty())
    }

    /** 空输入：空区间列表汇总为零时长阅读中，不抛异常。 */
    @Test
    fun `空区间汇总`() {
        val result = host.accumulate(emptyList(), nowMs)
        assertTrue(result is TimerResult.Running)
        assertEquals(0L, host.netMsOf(result))
    }

    /** 极端数值：超大正值走上限截断，负无穷式负值走非法，均不崩。 */
    @Test
    fun `极端入参不抛异常`() {
        val huge = host.evaluate(Long.MAX_VALUE, 0L, 0L, nowMs)
        assertTrue(huge is TimerResult.OverLimit)
        val negPause = host.evaluate(1_000L, -9_999L, -1L, nowMs)
        assertTrue(negPause is TimerResult.Invalid)
        val zero = host.evaluate(0L, 0L, 0L, nowMs)
        assertTrue(zero is TimerResult.Running)
    }

    /** 确定性：同一入参两次判定结果相等。 */
    @Test
    fun `重复判定结果一致`() {
        val first = host.evaluate(5_000L, 1_000L, 20_000L, nowMs)
        val second = host.evaluate(5_000L, 1_000L, 20_000L, nowMs)
        assertEquals(first, second)
    }

    /** 批次统计：状态计数与净时长合计口径正确。 */
    @Test
    fun `批次汇总统计`() {
        val results = listOf(
            host.evaluate(5_000L, 0L, 0L, nowMs),
            host.evaluate(4_000L, 1_000L, 0L, nowMs),
            host.evaluate(-1L, 0L, 0L, nowMs),
        )
        val summary = stats.summarize(results)
        assertEquals(3, summary.total)
        assertEquals(1, summary.running)
        assertEquals(1, summary.paused)
        assertEquals(1, summary.invalid)
        assertEquals(9_000L, summary.totalNetMs)
    }

    /** 空批次统计：零值兜底，不除零。 */
    @Test
    fun `空批次统计`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0.0, stats.runningRate(emptyList()), 1e-9)
        assertFalse(stats.hasAnyInvalid(emptyList()))
    }
}
