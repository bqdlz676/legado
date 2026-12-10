package io.legado.app.core.host.inkpalegreen10

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen10 双通道仲裁状态机纯 JVM 单测。
 *
 * 判据回源 W628 §B：low [0,9]、high [0,9]，折算系数按权威基准反推为 500；
 * va = low*500、vb = high*500；va >= vb 通道 0 胜，否则通道 1 胜；
 * 本次胜者与上一次不同则 switchCount +1（首次不计）；scoreMilli = 胜者折算值。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkArbitrationHostTest {

    // 空态：胜者 -1、切换 0、得分 0，键序固定为五个 snapshot 键。
    @Test
    fun `ig10 empty state snapshot keys and zeros`() {
        val host = ChalkArbitrationHost()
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
    fun `ig10 right channel wins and score takes vb`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(1, 9))
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(4500, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 左通道赢：va > vb，胜者 0，scoreMilli = va。
    @Test
    fun `ig10 left channel wins and score takes va`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(9, 1))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(4500, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 完全相等走通道 0：va == vb 仍判通道 0 胜。
    @Test
    fun `ig10 equal values default to channel zero`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(6, 6))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(3000, host.snapshot()["scoreMilli"])
        assertEquals(3000, host.snapshot()["valueAMilli"])
        assertEquals(3000, host.snapshot()["valueBMilli"])
    }

    // 连续两次相等不算切换：两次通道 0，switchCount 始终 0。
    @Test
    fun `ig10 consecutive equal pushes do not switch`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(6, 6))
        host.dispatch(ChalkArbitrationEvent.Push(6, 6))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 来回切换累计 switchCount：1 → 0 → 1 → 0，累计 3 次。
    @Test
    fun `ig10 back and forth accumulates switch count`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(1, 9))
        host.dispatch(ChalkArbitrationEvent.Push(9, 1))
        host.dispatch(ChalkArbitrationEvent.Push(1, 9))
        host.dispatch(ChalkArbitrationEvent.Push(9, 1))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(3, host.snapshot()["switchCount"])
    }

    // reset() 把 winner 与 switchCount 清空，得分一并归零。
    @Test
    fun `ig10 reset clears winner switch and score`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(1, 9))
        host.dispatch(ChalkArbitrationEvent.Push(9, 1))
        host.dispatch(ChalkArbitrationEvent.Reset)
        assertEquals(-1, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.state().low)
        assertEquals(0, host.state().high)
    }

    // 空态 Reset 算幂等：success 不加，idempotent +1。
    @Test
    fun `ig10 reset on empty is idempotent`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：(5,3)(1,9)(9,9)(2,8)，逐拍比对 va/vb/胜者/切换/得分。
    @Test
    fun `ig10 baseline sequence one step by step`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(5, 3))
        assertEquals(2500, host.snapshot()["valueAMilli"])
        assertEquals(1500, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(2500, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkArbitrationEvent.Push(1, 9))
        assertEquals(500, host.snapshot()["valueAMilli"])
        assertEquals(4500, host.snapshot()["valueBMilli"])
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
        assertEquals(4500, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkArbitrationEvent.Push(9, 9))
        assertEquals(4500, host.snapshot()["valueAMilli"])
        assertEquals(4500, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(2, host.snapshot()["switchCount"])
        assertEquals(4500, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkArbitrationEvent.Push(2, 8))
        assertEquals(1000, host.snapshot()["valueAMilli"])
        assertEquals(4000, host.snapshot()["valueBMilli"])
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(3, host.snapshot()["switchCount"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
    }

    // 基准序列二：空宿主重来，(6,6)(1,0)；左通道两拍皆胜，无切换。
    @Test
    fun `ig10 baseline sequence two fresh host`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(6, 6))
        assertEquals(3000, host.snapshot()["valueAMilli"])
        assertEquals(3000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(3000, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkArbitrationEvent.Push(1, 0))
        assertEquals(500, host.snapshot()["valueAMilli"])
        assertEquals(0, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(500, host.snapshot()["scoreMilli"])
    }

    // 钳制上界：low 12 钳到 9，左折算 4500，lowClampCount +1。
    @Test
    fun `ig10 clamp low upper bound`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(12, 3))
        assertEquals(9, host.state().low)
        assertEquals(4500, host.snapshot()["valueAMilli"])
        assertEquals(1, host.statsSnapshot()["lowClampCount"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：high 12 钳到 9，右折算 4500，highClampCount +1。
    @Test
    fun `ig10 clamp high upper bound`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(3, 12))
        assertEquals(9, host.state().high)
        assertEquals(4500, host.snapshot()["valueBMilli"])
        assertEquals(1, host.statsSnapshot()["highClampCount"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负入参两字段都钳回 0，左右钳制计数各 +1。
    @Test
    fun `ig10 clamp negative lower bounds`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(-4, -7))
        assertEquals(0, host.state().low)
        assertEquals(0, host.state().high)
        assertEquals(1, host.statsSnapshot()["lowClampCount"])
        assertEquals(1, host.statsSnapshot()["highClampCount"])
        assertEquals(0, host.snapshot()["valueAMilli"])
        assertEquals(0, host.snapshot()["valueBMilli"])
    }

    // 钳制后的值参与折算：12/12 钳成 9/9，两侧折算 4500 仍走通道 0。
    @Test
    fun `ig10 clamped values used in valuation`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(12, 12))
        assertEquals(9, host.state().low)
        assertEquals(9, host.state().high)
        assertEquals(4500, host.snapshot()["valueAMilli"])
        assertEquals(4500, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
    }

    // 幂等：同一对值重复投递，第二拍状态不变且无钳制，idempotent +1、success 不加。
    @Test
    fun `ig10 repeated identical push is idempotent`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(4, 4))
        host.dispatch(ChalkArbitrationEvent.Push(4, 4))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // 不变式：eventTotal == successCount + idempotentCount（本包无拒绝路径）。
    @Test
    fun `ig10 invariant event total equals breakdown`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(5, 3))
        host.dispatch(ChalkArbitrationEvent.Push(4, 4))
        host.dispatch(ChalkArbitrationEvent.Push(-1, 5))
        host.dispatch(ChalkArbitrationEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 右通道赢后再投相等值：平局口径通道 0，胜者由 1 迁移到 0，计 1 次切换。
    @Test
    fun `ig10 equal after right win migrates to channel zero`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(1, 9))
        host.dispatch(ChalkArbitrationEvent.Push(6, 6))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
    }

    // 多事件终态：基准序列一收尾于 Model(2, 8, 通道 1, 切换 3, 得分 4000)。
    @Test
    fun `ig10 multi event final state model`() {
        val host = ChalkArbitrationHost()
        host.dispatch(ChalkArbitrationEvent.Push(5, 3))
        host.dispatch(ChalkArbitrationEvent.Push(1, 9))
        host.dispatch(ChalkArbitrationEvent.Push(9, 9))
        host.dispatch(ChalkArbitrationEvent.Push(2, 8))
        assertEquals(
            ChalkArbitrationModel(2, 8, 1, 3, 4000),
            host.state(),
        )
        assertTrue(host.state().switchCount == 3)
    }
}
