package io.legado.app.core.host.shelfmeniscus10

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus10 双通道仲裁状态机纯 JVM 单测。
 *
 * 判据回源 W628 §A：low [0,20]、high [0,20]，系数 500；
 * va = low*500、vb = high*500；va >= vb 通道 0 胜，否则通道 1 胜；
 * 本次胜者与上一次不同则 switchCount +1（首次不计）；scoreMilli = 胜者折算值。
 * 断言按字段全等比对，改坏即红。
 */
class SpanArbitrationHostTest {

    // 空态：胜者 -1、切换 0、得分 0，键序固定为五个 snapshot 键。
    @Test
    fun `sm10 empty state snapshot keys and zeros`() {
        val host = SpanArbitrationHost()
        val snap = host.snapshot()
        assertEquals(
            listOf("valueAMilli", "valueBMilli", "winnerChannel", "switchCount", "scoreMilli"),
            snap.keys.toList(),
        )
        assertEquals(-1, snap["winnerChannel"])
        assertEquals(0, snap["switchCount"])
        assertEquals(0, snap["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 右通道赢：va < vb，胜者 1，scoreMilli = vb，首次不计切换。
    @Test
    fun `sm10 right channel wins and score takes vb`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(2, 10))
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 左通道赢：va > vb，胜者 0，scoreMilli = va。
    @Test
    fun `sm10 left channel wins and score takes va`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(10, 2))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 完全相等走通道 0：va == vb 仍判通道 0 胜。
    @Test
    fun `sm10 equal values default to channel zero`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(6, 6))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(3000, host.snapshot()["scoreMilli"])
        assertEquals(3000, host.snapshot()["valueAMilli"])
        assertEquals(3000, host.snapshot()["valueBMilli"])
    }

    // 连续两次相等不算切换：两次通道 0，switchCount 始终 0。
    @Test
    fun `sm10 consecutive equal pushes do not switch`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(6, 6))
        host.dispatch(SpanArbitrationEvent.Push(6, 6))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 来回切换累计 switchCount：1 → 0 → 1 → 0，累计 3 次。
    @Test
    fun `sm10 back and forth accumulates switch count`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(2, 10))
        host.dispatch(SpanArbitrationEvent.Push(10, 2))
        host.dispatch(SpanArbitrationEvent.Push(2, 10))
        host.dispatch(SpanArbitrationEvent.Push(10, 2))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(3, host.snapshot()["switchCount"])
    }

    // reset() 把 winner 与 switchCount 清空，得分一并归零。
    @Test
    fun `sm10 reset clears winner switch and score`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(2, 10))
        host.dispatch(SpanArbitrationEvent.Push(10, 2))
        host.dispatch(SpanArbitrationEvent.Reset)
        assertEquals(-1, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.state().low)
        assertEquals(0, host.state().high)
    }

    // 空态 Reset 算幂等：success 不加，idempotent +1。
    @Test
    fun `sm10 reset on empty is idempotent`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：(4,10)(12,6)(8,8)(3,2)，逐拍比对 va/vb/胜者/切换/得分。
    @Test
    fun `sm10 baseline sequence one step by step`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(4, 10))
        assertEquals(2000, host.snapshot()["valueAMilli"])
        assertEquals(5000, host.snapshot()["valueBMilli"])
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        host.dispatch(SpanArbitrationEvent.Push(12, 6))
        assertEquals(6000, host.snapshot()["valueAMilli"])
        assertEquals(3000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
        host.dispatch(SpanArbitrationEvent.Push(8, 8))
        assertEquals(4000, host.snapshot()["valueAMilli"])
        assertEquals(4000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
        host.dispatch(SpanArbitrationEvent.Push(3, 2))
        assertEquals(1500, host.snapshot()["valueAMilli"])
        assertEquals(1000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
        assertEquals(1500, host.snapshot()["scoreMilli"])
    }

    // 基准序列二：空宿主重来，(2,7)(7,7)；相等一拍由通道 1 迁移到通道 0。
    @Test
    fun `sm10 baseline sequence two fresh host`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(2, 7))
        assertEquals(1000, host.snapshot()["valueAMilli"])
        assertEquals(3500, host.snapshot()["valueBMilli"])
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(3500, host.snapshot()["scoreMilli"])
        host.dispatch(SpanArbitrationEvent.Push(7, 7))
        assertEquals(3500, host.snapshot()["valueAMilli"])
        assertEquals(3500, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
        assertEquals(3500, host.snapshot()["scoreMilli"])
    }

    // 钳制上界：low 30 钳到 20，左折算 10000，lowClampCount +1。
    @Test
    fun `sm10 clamp low upper bound`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(30, 4))
        assertEquals(20, host.state().low)
        assertEquals(10000, host.snapshot()["valueAMilli"])
        assertEquals(1, host.statsSnapshot()["lowClampCount"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：high 30 钳到 20，右折算 10000，highClampCount +1。
    @Test
    fun `sm10 clamp high upper bound`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(4, 30))
        assertEquals(20, host.state().high)
        assertEquals(10000, host.snapshot()["valueBMilli"])
        assertEquals(1, host.statsSnapshot()["highClampCount"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负入参两字段都钳回 0，左右钳制计数各 +1。
    @Test
    fun `sm10 clamp negative lower bounds`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(-5, -8))
        assertEquals(0, host.state().low)
        assertEquals(0, host.state().high)
        assertEquals(1, host.statsSnapshot()["lowClampCount"])
        assertEquals(1, host.statsSnapshot()["highClampCount"])
        assertEquals(0, host.snapshot()["valueAMilli"])
        assertEquals(0, host.snapshot()["valueBMilli"])
    }

    // 钳制后的值参与折算：25/25 钳成 20/20，两侧折算 10000 仍走通道 0。
    @Test
    fun `sm10 clamped values used in valuation`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(25, 25))
        assertEquals(20, host.state().low)
        assertEquals(20, host.state().high)
        assertEquals(10000, host.snapshot()["valueAMilli"])
        assertEquals(10000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
    }

    // 幂等：同一对值重复投递，第二拍状态不变且无钳制，idempotent +1、success 不加。
    @Test
    fun `sm10 repeated identical push is idempotent`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(4, 4))
        host.dispatch(SpanArbitrationEvent.Push(4, 4))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // 不变式：eventTotal == successCount + idempotentCount（本包无拒绝路径）。
    @Test
    fun `sm10 invariant event total equals breakdown`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(4, 10))
        host.dispatch(SpanArbitrationEvent.Push(4, 4))
        host.dispatch(SpanArbitrationEvent.Push(-1, 5))
        host.dispatch(SpanArbitrationEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 右通道赢后再投相等值：平局口径通道 0，胜者由 1 迁移到 0，计 1 次切换。
    @Test
    fun `sm10 equal after right win migrates to channel zero`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(2, 10))
        host.dispatch(SpanArbitrationEvent.Push(7, 7))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
    }

    // 多事件终态：基准序列一收尾于 Model(3, 2, 通道 0, 切换 1, 得分 1500)。
    @Test
    fun `sm10 multi event final state model`() {
        val host = SpanArbitrationHost()
        host.dispatch(SpanArbitrationEvent.Push(4, 10))
        host.dispatch(SpanArbitrationEvent.Push(12, 6))
        host.dispatch(SpanArbitrationEvent.Push(8, 8))
        host.dispatch(SpanArbitrationEvent.Push(3, 2))
        assertEquals(
            SpanArbitrationModel(3, 2, 0, 1, 1500),
            host.state(),
        )
        assertTrue(host.state().switchCount == 1)
    }
}
