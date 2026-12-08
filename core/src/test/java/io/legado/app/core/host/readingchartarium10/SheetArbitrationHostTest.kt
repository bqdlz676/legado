package io.legado.app.core.host.readingchartarium10

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium10 双通道仲裁状态机纯 JVM 单测。
 *
 * 判据回源 W628 §C：low [0,40]、high [0,40]，系数 250；
 * va = low*250、vb = high*250；va >= vb 通道 0 胜，否则通道 1 胜；
 * 本次胜者与上一次不同则 switchCount +1（首次不计）；scoreMilli = 胜者折算值。
 * 断言按字段全等比对，改坏即红。
 */
class SheetArbitrationHostTest {

    // 空态：胜者 -1、切换 0、得分 0，键序固定为五个 snapshot 键。
    @Test
    fun `rc10 empty state snapshot keys and zeros`() {
        val host = SheetArbitrationHost()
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
    fun `rc10 right channel wins and score takes vb`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(4, 16))
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 左通道赢：va > vb，胜者 0，scoreMilli = va。
    @Test
    fun `rc10 left channel wins and score takes va`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(30, 10))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 完全相等走通道 0：va == vb 仍判通道 0 胜。
    @Test
    fun `rc10 equal values default to channel zero`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        assertEquals(5000, host.snapshot()["valueAMilli"])
        assertEquals(5000, host.snapshot()["valueBMilli"])
    }

    // 连续两次相等不算切换：两次通道 0，switchCount 始终 0。
    @Test
    fun `rc10 consecutive equal pushes do not switch`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
    }

    // 来回切换累计 switchCount：1 → 0 → 1 → 0，累计 3 次。
    @Test
    fun `rc10 back and forth accumulates switch count`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(4, 16))
        host.dispatch(SheetArbitrationEvent.Push(30, 10))
        host.dispatch(SheetArbitrationEvent.Push(4, 16))
        host.dispatch(SheetArbitrationEvent.Push(30, 10))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(3, host.snapshot()["switchCount"])
    }

    // reset() 把 winner 与 switchCount 清空，得分一并归零。
    @Test
    fun `rc10 reset clears winner switch and score`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(4, 16))
        host.dispatch(SheetArbitrationEvent.Push(30, 10))
        host.dispatch(SheetArbitrationEvent.Reset)
        assertEquals(-1, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.state().low)
        assertEquals(0, host.state().high)
    }

    // 空态 Reset 算幂等：success 不加，idempotent +1。
    @Test
    fun `rc10 reset on empty is idempotent`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 基准序列一：(30,10)(12,28)(20,20)(5,35)，逐拍比对 va/vb/胜者/切换/得分。
    @Test
    fun `rc10 baseline sequence one step by step`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(30, 10))
        assertEquals(7500, host.snapshot()["valueAMilli"])
        assertEquals(2500, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
        host.dispatch(SheetArbitrationEvent.Push(12, 28))
        assertEquals(3000, host.snapshot()["valueAMilli"])
        assertEquals(7000, host.snapshot()["valueBMilli"])
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        assertEquals(5000, host.snapshot()["valueAMilli"])
        assertEquals(5000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(2, host.snapshot()["switchCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
        host.dispatch(SheetArbitrationEvent.Push(5, 35))
        assertEquals(1250, host.snapshot()["valueAMilli"])
        assertEquals(8750, host.snapshot()["valueBMilli"])
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(3, host.snapshot()["switchCount"])
        assertEquals(8750, host.snapshot()["scoreMilli"])
    }

    // 基准序列二：空宿主重来，(4,16)(16,16)；平局一拍由通道 1 迁移到通道 0。
    @Test
    fun `rc10 baseline sequence two fresh host`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(4, 16))
        assertEquals(1000, host.snapshot()["valueAMilli"])
        assertEquals(4000, host.snapshot()["valueBMilli"])
        assertEquals(1, host.snapshot()["winnerChannel"])
        assertEquals(0, host.snapshot()["switchCount"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
        host.dispatch(SheetArbitrationEvent.Push(16, 16))
        assertEquals(4000, host.snapshot()["valueAMilli"])
        assertEquals(4000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
        assertEquals(4000, host.snapshot()["scoreMilli"])
    }

    // 钳制上界：low 50 钳到 40，左折算 10000，lowClampCount +1。
    @Test
    fun `rc10 clamp low upper bound`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(50, 10))
        assertEquals(40, host.state().low)
        assertEquals(10000, host.snapshot()["valueAMilli"])
        assertEquals(1, host.statsSnapshot()["lowClampCount"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制上界：high 50 钳到 40，右折算 10000，highClampCount +1。
    @Test
    fun `rc10 clamp high upper bound`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(10, 50))
        assertEquals(40, host.state().high)
        assertEquals(10000, host.snapshot()["valueBMilli"])
        assertEquals(1, host.statsSnapshot()["highClampCount"])
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负入参两字段都钳回 0，左右钳制计数各 +1。
    @Test
    fun `rc10 clamp negative lower bounds`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(-6, -9))
        assertEquals(0, host.state().low)
        assertEquals(0, host.state().high)
        assertEquals(1, host.statsSnapshot()["lowClampCount"])
        assertEquals(1, host.statsSnapshot()["highClampCount"])
        assertEquals(0, host.snapshot()["valueAMilli"])
        assertEquals(0, host.snapshot()["valueBMilli"])
    }

    // 钳制后的值参与折算：50/50 钳成 40/40，两侧折算 10000 仍走通道 0。
    @Test
    fun `rc10 clamped values used in valuation`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(50, 50))
        assertEquals(40, host.state().low)
        assertEquals(40, host.state().high)
        assertEquals(10000, host.snapshot()["valueAMilli"])
        assertEquals(10000, host.snapshot()["valueBMilli"])
        assertEquals(0, host.snapshot()["winnerChannel"])
    }

    // 幂等：同一对值重复投递，第二拍状态不变且无钳制，idempotent +1、success 不加。
    @Test
    fun `rc10 repeated identical push is idempotent`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // 不变式：eventTotal == successCount + idempotentCount（本包无拒绝路径）。
    @Test
    fun `rc10 invariant event total equals breakdown`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(30, 10))
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        host.dispatch(SheetArbitrationEvent.Push(-1, 5))
        host.dispatch(SheetArbitrationEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 右通道赢后再投相等值：平局口径通道 0，胜者由 1 迁移到 0，计 1 次切换。
    @Test
    fun `rc10 equal after right win migrates to channel zero`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(4, 16))
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        assertEquals(0, host.snapshot()["winnerChannel"])
        assertEquals(1, host.snapshot()["switchCount"])
    }

    // 多事件终态：基准序列一收尾于 Model(5, 35, 通道 1, 切换 3, 得分 8750)。
    @Test
    fun `rc10 multi event final state model`() {
        val host = SheetArbitrationHost()
        host.dispatch(SheetArbitrationEvent.Push(30, 10))
        host.dispatch(SheetArbitrationEvent.Push(12, 28))
        host.dispatch(SheetArbitrationEvent.Push(20, 20))
        host.dispatch(SheetArbitrationEvent.Push(5, 35))
        assertEquals(
            SheetArbitrationModel(5, 35, 1, 3, 8750),
            host.state(),
        )
        assertTrue(host.state().switchCount == 3)
    }
}
