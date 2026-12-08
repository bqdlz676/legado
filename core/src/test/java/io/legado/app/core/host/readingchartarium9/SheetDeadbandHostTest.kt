package io.legado.app.core.host.readingchartarium9

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium9 阅读图卷死区差分状态机纯 JVM 单测。
 *
 * 判据回源 W626 §C：sheets [0,40]，死区 db=4；
 * 首采样 delta=0；|delta|<=4 残量 0，正向 out=delta-4，负向 out=delta+4；
 * scoreMilli = clamp(5000 + out*100, 0, 10000)。
 * 断言按字段全等比对，改坏即红。
 */
class SheetDeadbandHostTest {

    // 空态：基准分 5000，事件总数 0，键序与 Model 字段一致，死区宽度 4。
    @Test
    fun `rc9 empty state snapshot keys and base score`() {
        val host = SheetDeadbandHost()
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(4, host.snapshot()["deadbandWidth"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(
            listOf("sheets", "lastDelta", "deadbandOut", "deadbandWidth", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 首采样：无 prev，delta=0、残量 0、分持平 5000，建基准记 success。
    @Test
    fun `rc9 first sample delta zero residual zero`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(18))
        assertEquals(18, host.state().sheets)
        assertEquals(0, host.state().lastDelta)
        assertEquals(0, host.state().deadbandOut)
        assertEquals(5000, host.state().scoreMilli)
        assertEquals(1, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：[18,25,26,10,30] 逐次命中超算 (delta, out, scoreMilli)。
    @Test
    fun `rc9 baseline sequence one stepwise matches`() {
        val host = SheetDeadbandHost()
        val sequence = listOf(18, 25, 26, 10, 30)
        val expect = listOf(
            listOf(0, 0, 5000),
            listOf(7, 3, 5300),
            listOf(1, 0, 5000),
            listOf(-16, -12, 3800),
            listOf(20, 16, 6600),
        )
        sequence.forEachIndexed { index, value ->
            host.dispatch(SheetDeadbandEvent.Push(value))
            val snapshot = host.snapshot()
            assertEquals(expect[index][0], snapshot["lastDelta"])
            assertEquals(expect[index][1], snapshot["deadbandOut"])
            assertEquals(expect[index][2], snapshot["scoreMilli"])
        }
        assertEquals(30, host.state().sheets)
    }

    // 基准序列二：[6,4]，delta=-2 在死区内，残量被吃掉。
    @Test
    fun `rc9 baseline sequence two boundary band`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(6))
        assertEquals(0, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(SheetDeadbandEvent.Push(4))
        assertEquals(-2, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 正向越死区：10 → 30，delta=20，out=16，分 6600。
    @Test
    fun `rc9 positive beyond deadband residual`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(10))
        host.dispatch(SheetDeadbandEvent.Push(30))
        assertEquals(20, host.snapshot()["lastDelta"])
        assertEquals(16, host.snapshot()["deadbandOut"])
        assertEquals(6600, host.snapshot()["scoreMilli"])
    }

    // 负向越死区：40 → 10，delta=-30，out=-26，分 2400。
    @Test
    fun `rc9 negative beyond deadband residual`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(40))
        host.dispatch(SheetDeadbandEvent.Push(10))
        assertEquals(-30, host.snapshot()["lastDelta"])
        assertEquals(-26, host.snapshot()["deadbandOut"])
        assertEquals(2400, host.snapshot()["scoreMilli"])
    }

    // 死区内抖动：20 → 22 → 18 → 20，delta 2/-4/2 全在带内，残量全 0。
    @Test
    fun `rc9 within band jitter all eaten`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(20))
        host.dispatch(SheetDeadbandEvent.Push(22))
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(SheetDeadbandEvent.Push(18))
        assertEquals(0, host.snapshot()["deadbandOut"])
        host.dispatch(SheetDeadbandEvent.Push(20))
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 上边界：delta=4 恰等于 db，按 <= 口径吃掉。
    @Test
    fun `rc9 upper boundary delta equals band eaten`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(10))
        host.dispatch(SheetDeadbandEvent.Push(14))
        assertEquals(4, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
    }

    // 下边界：delta=-4 恰等于 -db，按 <= 口径吃掉。
    @Test
    fun `rc9 lower boundary delta equals negative band eaten`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(14))
        host.dispatch(SheetDeadbandEvent.Push(10))
        assertEquals(-4, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
    }

    // 钳制上界：999 钳到 40，记一次 clamp；首采样 delta 仍为 0。
    @Test
    fun `rc9 clamp upper bound raw exceeds max`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(999))
        assertEquals(40, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(0, host.snapshot()["lastDelta"])
    }

    // 钳制下界：5 → -999 钳到 0，delta=-5，out=-1，分 4900。
    @Test
    fun `rc9 clamp lower bound raw below min`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(5))
        host.dispatch(SheetDeadbandEvent.Push(-999))
        assertEquals(0, host.state().sheets)
        assertEquals(-5, host.snapshot()["lastDelta"])
        assertEquals(-1, host.snapshot()["deadbandOut"])
        assertEquals(4900, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 钳制计数逐事件累加：连续越上界、越下界各记一次。
    @Test
    fun `rc9 clamp count accumulates per event`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(999))
        host.dispatch(SheetDeadbandEvent.Push(-999))
        assertEquals(2, host.statsSnapshot()["sheetsClampCount"])
    }

    // Reset 清 prev：先走出负残量，Reset 后再 Push 重新当首采样，delta=0。
    @Test
    fun `rc9 reset clears prev first sample again`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(40))
        host.dispatch(SheetDeadbandEvent.Push(10))
        host.dispatch(SheetDeadbandEvent.Reset)
        host.dispatch(SheetDeadbandEvent.Push(25))
        assertEquals(25, host.state().sheets)
        assertEquals(0, host.state().lastDelta)
        assertEquals(0, host.state().deadbandOut)
        assertEquals(5000, host.state().scoreMilli)
    }

    // 空态 Reset 算幂等：状态与基准均不动，idempotent +1，success 不加。
    @Test
    fun `rc9 reset on empty idempotent`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 极端往返：40 → 0 残量 -36、分 1400；0 → 40 残量 36、分 8600，均在 [0,10000] 内。
    @Test
    fun `rc9 score milli stays within bounds extremes`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(40))
        host.dispatch(SheetDeadbandEvent.Push(0))
        assertEquals(-36, host.snapshot()["deadbandOut"])
        assertEquals(1400, host.snapshot()["scoreMilli"])
        host.dispatch(SheetDeadbandEvent.Push(40))
        assertEquals(36, host.snapshot()["deadbandOut"])
        assertEquals(8600, host.snapshot()["scoreMilli"])
        assertTrue(host.snapshot()["scoreMilli"]!! in 0..10000)
    }

    // 快照键序：字段、差分、残量、死区宽度、分数依次排列。
    @Test
    fun `rc9 snapshot key order`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(22))
        assertEquals(
            listOf("sheets", "lastDelta", "deadbandOut", "deadbandWidth", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 不变式：eventTotal == success + idempotent + deadbandEat。
    @Test
    fun `rc9 invariant event total equals breakdown`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(18))
        host.dispatch(SheetDeadbandEvent.Push(25))
        host.dispatch(SheetDeadbandEvent.Push(25))
        host.dispatch(SheetDeadbandEvent.Push(26))
        host.dispatch(SheetDeadbandEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["deadbandEatCount"]!!,
        )
    }

    // 同值重复 Push：delta=0，状态不变，记幂等而非越带。
    @Test
    fun `rc9 repeated identical push idempotent`() {
        val host = SheetDeadbandHost()
        host.dispatch(SheetDeadbandEvent.Push(20))
        host.dispatch(SheetDeadbandEvent.Push(20))
        assertEquals(0, host.snapshot()["lastDelta"])
        assertEquals(0, host.snapshot()["deadbandOut"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(20, host.state().sheets)
    }
}
