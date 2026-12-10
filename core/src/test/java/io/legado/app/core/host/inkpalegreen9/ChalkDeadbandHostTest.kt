package io.legado.app.core.host.inkpalegreen9

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen9 淡墨青灰死区差分状态机纯 JVM 单测。
 *
 * 判据回源 W626 §B：chalk [0,10]，死区 db=2；
 * 首采样 delta=0；|delta|<=2 残量 0，正向 out=delta-2，负向 out=delta+2；
 * scoreMilli = clamp(5000 + out*100, 0, 10000)。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkDeadbandHostTest {

    // 空态：基准分 5000，事件总数 0，键序与 Model 字段一致，死区宽度 2。
    @Test
    fun `cp9 empty state snapshot keys and base score`() {
        val host = ChalkDeadbandHost()
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["deadbandWidth"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(
            listOf("chalk", "lastDelta", "deadbandOut", "deadbandWidth", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 首采样：无 prev，delta=0、残量 0、分持平 5000，建基准记 success。
    @Test
    fun `cp9 first sample delta zero residual zero`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(5))
        assertEquals(5, host.state().chalk)
        assertEquals(0, host.state().lastDelta)
        assertEquals(0, host.state().deadbandOut)
        assertEquals(5000, host.state().scoreMilli)
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：[5,9,10,2,7] 逐次命中超算 (delta, out, scoreMilli)。
    @Test
    fun `cp9 baseline sequence one stepwise matches`() {
        val host = ChalkDeadbandHost()
        val sequence = listOf(5, 9, 10, 2, 7)
        val expect = listOf(
            listOf(0, 0, 5000),
            listOf(4, 2, 5200),
            listOf(1, 0, 5000),
            listOf(-8, -6, 4400),
            listOf(5, 3, 5300),
        )
        sequence.forEachIndexed { index, value ->
            host.dispatch(ChalkDeadbandEvent.Push(value))
            val snapshot = host.snapshot()
            assertEquals(expect[index][0], snapshot["lastDelta"])
            assertEquals(expect[index][1], snapshot["deadbandOut"])
            assertEquals(expect[index][2], snapshot["scoreMilli"])
        }
        assertEquals(7, host.state().chalk)
    }

    // 基准序列二：[9,7]，delta=-2 恰等于死区负边界，残量被吃掉。
    @Test
    fun `cp9 baseline sequence two boundary band`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(9))
        assertEquals(0, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(ChalkDeadbandEvent.Push(7))
        assertEquals(-2, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 正向越死区：5 → 9，delta=4，out=2，分 5200。
    @Test
    fun `cp9 positive beyond deadband residual`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(5))
        host.dispatch(ChalkDeadbandEvent.Push(9))
        assertEquals(4, host.snapshot()["lastDelta"])
        assertEquals(2, host.snapshot()["deadbandOut"])
        assertEquals(5200, host.snapshot()["scoreMilli"])
    }

    // 负向越死区：9 → 2，delta=-7，out=-5，分 4500。
    @Test
    fun `cp9 negative beyond deadband residual`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(9))
        host.dispatch(ChalkDeadbandEvent.Push(2))
        assertEquals(-7, host.snapshot()["lastDelta"])
        assertEquals(-5, host.snapshot()["deadbandOut"])
        assertEquals(4500, host.snapshot()["scoreMilli"])
    }

    // 死区内抖动：5 → 6 → 4 → 5，delta 1/-2/1 全在带内，残量全 0。
    @Test
    fun `cp9 within band jitter all eaten`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(5))
        host.dispatch(ChalkDeadbandEvent.Push(6))
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(ChalkDeadbandEvent.Push(4))
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(ChalkDeadbandEvent.Push(5))
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 上边界：delta=2 恰等于 db，按 <= 口径吃掉。
    @Test
    fun `cp9 upper boundary delta equals band eaten`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(3))
        host.dispatch(ChalkDeadbandEvent.Push(5))
        assertEquals(2, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
    }

    // 下边界：delta=-2 恰等于 -db，按 <= 口径吃掉。
    @Test
    fun `cp9 lower boundary delta equals negative band eaten`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(5))
        host.dispatch(ChalkDeadbandEvent.Push(3))
        assertEquals(-2, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
    }

    // 钳制上界：999 钳到 10，记一次 clamp；首采样 delta 仍为 0。
    @Test
    fun `cp9 clamp upper bound raw exceeds max`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(999))
        assertEquals(10, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(0, host.snapshot()["lastDelta"])
    }

    // 钳制下界：5 → -999 钳到 0，delta=-5，out=-3，分 4700。
    @Test
    fun `cp9 clamp lower bound raw below min`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(5))
        host.dispatch(ChalkDeadbandEvent.Push(-999))
        assertEquals(0, host.state().chalk)
        assertEquals(-5, host.snapshot()["lastDelta"])
        assertEquals(-3, host.snapshot()["deadbandOut"])
        assertEquals(4700, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 钳制计数逐事件累加：连续越上界、越下界各记一次。
    @Test
    fun `cp9 clamp count accumulates per event`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(999))
        host.dispatch(ChalkDeadbandEvent.Push(-999))
        assertEquals(2, host.statsSnapshot()["chalkClampCount"])
    }

    // Reset 清 prev：先走出负残量，Reset 后再 Push 重新当首采样，delta=0。
    @Test
    fun `cp9 reset clears prev first sample again`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(9))
        host.dispatch(ChalkDeadbandEvent.Push(2))
        host.dispatch(ChalkDeadbandEvent.Reset)
        host.dispatch(ChalkDeadbandEvent.Push(7))
        assertEquals(7, host.state().chalk)
        assertEquals(0, host.state().lastDelta)
        assertEquals(0, host.state().deadbandOut)
        assertEquals(5000, host.state().scoreMilli)
    }

    // 空态 Reset 算幂等：状态与基准均不动，idempotent +1，success 不加。
    @Test
    fun `cp9 reset on empty idempotent`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 极端往返：9 → 0 残量 -7、分 4300；0 → 9 残量 7、分 5700，均在 [0,10000] 内。
    @Test
    fun `cp9 score milli stays within bounds extremes`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(9))
        host.dispatch(ChalkDeadbandEvent.Push(0))
        assertEquals(-7, host.snapshot()["deadbandOut"])
        assertEquals(4300, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkDeadbandEvent.Push(9))
        assertEquals(7, host.snapshot()["deadbandOut"])
        assertEquals(5700, host.snapshot()["scoreMilli"])
        assertTrue(host.snapshot()["scoreMilli"]!! in 0..10000)
    }

    // 快照键序：字段、差分、残量、死区宽度、分数依次排列。
    @Test
    fun `cp9 snapshot key order`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(6))
        assertEquals(
            listOf("chalk", "lastDelta", "deadbandOut", "deadbandWidth", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 不变式：eventTotal == success + idempotent + deadbandEat。
    @Test
    fun `cp9 invariant event total equals breakdown`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(5))
        host.dispatch(ChalkDeadbandEvent.Push(9))
        host.dispatch(ChalkDeadbandEvent.Push(9))
        host.dispatch(ChalkDeadbandEvent.Push(10))
        host.dispatch(ChalkDeadbandEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["deadbandEatCount"]!!,
        )
    }

    // 同值重复 Push：delta=0，状态不变，记幂等而非越带。
    @Test
    fun `cp9 repeated identical push idempotent`() {
        val host = ChalkDeadbandHost()
        host.dispatch(ChalkDeadbandEvent.Push(7))
        host.dispatch(ChalkDeadbandEvent.Push(7))
        assertEquals(0, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(7, host.state().chalk)
    }
}
