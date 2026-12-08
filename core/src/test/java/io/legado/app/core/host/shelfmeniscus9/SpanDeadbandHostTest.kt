package io.legado.app.core.host.shelfmeniscus9

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus9 液面跨距死区差分状态机纯 JVM 单测。
 *
 * 判据回源 W626 §A：span [0,20]，死区 db=3；
 * 首采样 delta=0；|delta|<=3 残量 0，正向 out=delta-3，负向 out=delta+3；
 * scoreMilli = clamp(5000 + out*100, 0, 10000)。
 * 断言按字段全等比对，改坏即红。
 */
class SpanDeadbandHostTest {

    // 空态：基准分 5000，事件总数 0，键序与 Model 字段一致，死区宽度 3。
    @Test
    fun `sm9 empty state snapshot keys and base score`() {
        val host = SpanDeadbandHost()
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(3, host.snapshot()["deadbandWidth"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(
            listOf("span", "lastDelta", "deadbandOut", "deadbandWidth", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 首采样：无 prev，delta=0、残量 0、分持平 5000，建基准记 success。
    @Test
    fun `sm9 first sample delta zero residual zero`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(4))
        assertEquals(4, host.state().span)
        assertEquals(0, host.state().lastDelta)
        assertEquals(0, host.state().deadbandOut)
        assertEquals(5000, host.state().scoreMilli)
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：[4,8,9,3,12,10] 逐次命中超算 (v, delta, out, scoreMilli)。
    @Test
    fun `sm9 baseline sequence one stepwise matches`() {
        val host = SpanDeadbandHost()
        val sequence = listOf(4, 8, 9, 3, 12, 10)
        val expect = listOf(
            listOf(0, 0, 5000),
            listOf(4, 1, 5100),
            listOf(1, 0, 5000),
            listOf(-6, -3, 4700),
            listOf(9, 6, 5600),
            listOf(-2, 0, 5000),
        )
        sequence.forEachIndexed { index, value ->
            host.dispatch(SpanDeadbandEvent.Push(value))
            val snapshot = host.snapshot()
            assertEquals(expect[index][0], snapshot["lastDelta"])
            assertEquals(expect[index][1], snapshot["deadbandOut"])
            assertEquals(expect[index][2], snapshot["scoreMilli"])
        }
        assertEquals(10, host.state().span)
    }

    // 基准序列二：[2,5]，delta=3 恰等于死区边界，残量被吃掉。
    @Test
    fun `sm9 baseline sequence two boundary band`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(2))
        assertEquals(0, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        host.dispatch(SpanDeadbandEvent.Push(5))
        assertEquals(3, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 正向越死区：8 → 12，delta=4，out=1，分 5100。
    @Test
    fun `sm9 positive beyond deadband residual`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(8))
        host.dispatch(SpanDeadbandEvent.Push(12))
        assertEquals(4, host.snapshot()["lastDelta"])
        assertEquals(1, host.snapshot()["deadbandOut"])
        assertEquals(5100, host.snapshot()["scoreMilli"])
    }

    // 负向越死区：12 → 3，delta=-9，out=-6，分 4400。
    @Test
    fun `sm9 negative beyond deadband residual`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(12))
        host.dispatch(SpanDeadbandEvent.Push(3))
        assertEquals(-9, host.snapshot()["lastDelta"])
        assertEquals(-6, host.snapshot()["deadbandOut"])
        assertEquals(4400, host.snapshot()["scoreMilli"])
    }

    // 死区内抖动：10 → 11 → 9 → 10，delta 1/-2/1 全在带内，残量全 0。
    @Test
    fun `sm9 within band jitter all eaten`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(10))
        host.dispatch(SpanDeadbandEvent.Push(11))
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(SpanDeadbandEvent.Push(9))
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(SpanDeadbandEvent.Push(10))
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 上边界：delta=3 恰等于 db，按 <= 口径吃掉。
    @Test
    fun `sm9 upper boundary delta equals band eaten`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(4))
        host.dispatch(SpanDeadbandEvent.Push(7))
        assertEquals(3, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
    }

    // 下边界：delta=-3 恰等于 -db，按 <= 口径吃掉。
    @Test
    fun `sm9 lower boundary delta equals negative band eaten`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(7))
        host.dispatch(SpanDeadbandEvent.Push(4))
        assertEquals(-3, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
    }

    // 钳制上界：999 钳到 20，记一次 clamp；首采样 delta 仍为 0。
    @Test
    fun `sm9 clamp upper bound raw exceeds max`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(999))
        assertEquals(20, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(0, host.snapshot()["lastDelta"])
    }

    // 钳制下界：5 → -999 钳到 0，delta=-5，out=-2，分 4800。
    @Test
    fun `sm9 clamp lower bound raw below min`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(5))
        host.dispatch(SpanDeadbandEvent.Push(-999))
        assertEquals(0, host.state().span)
        assertEquals(-5, host.snapshot()["lastDelta"])
        assertEquals(-2, host.snapshot()["deadbandOut"])
        assertEquals(4800, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 钳制计数逐事件累加：连续越上界、越下界各记一次。
    @Test
    fun `sm9 clamp count accumulates per event`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(999))
        host.dispatch(SpanDeadbandEvent.Push(-999))
        assertEquals(2, host.statsSnapshot()["spanClampCount"])
    }

    // Reset 清 prev：先走出负残量，Reset 后再 Push 重新当首采样，delta=0。
    @Test
    fun `sm9 reset clears prev first sample again`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(12))
        host.dispatch(SpanDeadbandEvent.Push(3))
        host.dispatch(SpanDeadbandEvent.Reset)
        host.dispatch(SpanDeadbandEvent.Push(8))
        assertEquals(8, host.state().span)
        assertEquals(0, host.state().lastDelta)
        assertEquals(0, host.state().deadbandOut)
        assertEquals(5000, host.state().scoreMilli)
    }

    // 空态 Reset 算幂等：状态与基准均不动，idempotent +1，success 不加。
    @Test
    fun `sm9 reset on empty idempotent`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 极端往返：20 → 0 残量 -17、分 3300；0 → 20 残量 17、分 6700，均在 [0,10000] 内。
    @Test
    fun `sm9 score milli stays within bounds extremes`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(20))
        host.dispatch(SpanDeadbandEvent.Push(0))
        assertEquals(-17, host.snapshot()["deadbandOut"])
        assertEquals(3300, host.snapshot()["scoreMilli"])
        host.dispatch(SpanDeadbandEvent.Push(20))
        assertEquals(17, host.snapshot()["deadbandOut"])
        assertEquals(6700, host.snapshot()["scoreMilli"])
        assertTrue(host.snapshot()["scoreMilli"]!! in 0..10000)
    }

    // 快照键序：字段、差分、残量、死区宽度、分数依次排列。
    @Test
    fun `sm9 snapshot key order`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(9))
        assertEquals(
            listOf("span", "lastDelta", "deadbandOut", "deadbandWidth", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 不变式：eventTotal == success + idempotent + deadbandEat。
    @Test
    fun `sm9 invariant event total equals breakdown`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(4))
        host.dispatch(SpanDeadbandEvent.Push(8))
        host.dispatch(SpanDeadbandEvent.Push(8))
        host.dispatch(SpanDeadbandEvent.Push(9))
        host.dispatch(SpanDeadbandEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["deadbandEatCount"]!!,
        )
    }

    // 同值重复 Push：delta=0，状态不变，记幂等而非越带。
    @Test
    fun `sm9 repeated identical push idempotent`() {
        val host = SpanDeadbandHost()
        host.dispatch(SpanDeadbandEvent.Push(8))
        host.dispatch(SpanDeadbandEvent.Push(8))
        assertEquals(0, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(8, host.state().span)
    }
}
