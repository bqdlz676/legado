package io.legado.app.core.host.readinggazophylacium

import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumEvent
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumHost
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumMark
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumStage
import io.legado.app.core.host.readinggazophylacium.ReadinggazophylaciumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藏宝室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinggazophylaciumHostTest {

    @Test
    fun `fresh host starts empty with zero safety and no breach`() {
        val h = ReadinggazophylaciumHost()
        assertEquals(ReadinggazophylaciumStage.Empty, h.stage)
        assertEquals(0f, h.state.safety, 1e-4f)
        assertFalse(h.state.breached)
    }

    @Test
    fun `set chests seeds condition and leaves host non empty`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        assertTrue(h.stage != ReadinggazophylaciumStage.Empty)
        assertEquals(48, h.state.spec.chests)
        assertFalse(h.state.breached)
    }

    @Test
    fun `full chests and sixteen checks reach full safety without breach`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(96))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(16))
        // 96/96×0.4 + 16/16×0.6 = 0.4 + 0.6 = 1.0，锁检 16 不失守。
        assertEquals(1f, h.state.safety, 1e-4f)
        assertFalse(h.state.breached)
        assertEquals(ReadinggazophylaciumStage.Ready, h.stage)
    }

    @Test
    fun `single chest and no checks yield low safety and breach`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(1))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(0))
        // 1/96×0.4 + 0/16×0.6 ≈ 0.00417；锁检 0<3 判失守。
        assertEquals(0.00417f, h.state.safety, 1e-4f)
        assertTrue(h.state.breached)
        assertEquals(1, h.stats.breachedCount)
        assertEquals(ReadinggazophylaciumMark.BREACHED, h.lastMark)
        assertEquals(ReadinggazophylaciumStage.Degraded, h.stage)
    }

    @Test
    fun `half chests and eight checks land at half safety`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(8))
        // 48/96×0.4 + 8/16×0.6 = 0.2 + 0.3 = 0.5。
        assertEquals(0.5f, h.state.safety, 1e-4f)
        assertFalse(h.state.breached)
    }

    @Test
    fun `three checks do not breach while two checks do`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(3))
        assertFalse(h.state.breached)
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(2))
        assertTrue(h.state.breached)
    }

    @Test
    fun `chests below one clamp to one and counts clamped`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(-3))
        assertEquals(1, h.state.spec.chests)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggazophylaciumMark.CLAMPED, h.lastMark)
        assertEquals(ReadinggazophylaciumStage.Degraded, h.stage)
    }

    @Test
    fun `chests above ninety six clamps to ninety six`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(100))
        assertEquals(96, h.state.spec.chests)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `checks below zero clamp to zero`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(-2))
        assertEquals(0, h.state.spec.lockChecks)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggazophylaciumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `checks above sixteen clamps to sixteen`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(20))
        assertEquals(16, h.state.spec.lockChecks)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same chests and checks is idempotent`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(8))
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(8))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinggazophylaciumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.safety, 1e-4f)
    }

    @Test
    fun `checks before chests is rejected and stays empty`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(8))
        assertEquals(ReadinggazophylaciumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggazophylaciumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(96))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(16))
        h.dispatch(ReadinggazophylaciumEvent.Reset)
        assertEquals(ReadinggazophylaciumStage.Empty, h.stage)
        assertEquals(0f, h.state.safety, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(100))
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        assertEquals(ReadinggazophylaciumStage.Degraded, h.stage)
        h.dispatch(ReadinggazophylaciumEvent.Reset)
        assertEquals(ReadinggazophylaciumStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(-3))
        h.dispatch(ReadinggazophylaciumEvent.SetChests(-3))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinggazophylaciumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柜匣 + 设锁检两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(48))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(8))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设柜匣 96、锁检未设取 0，安全度 = 96/96×0.4 + 0/16×0.6 = 0.4，不失守。
    @Test
    fun `chests only blends zero check part`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(96))
        assertEquals(0.4f, h.state.safety, 1e-4f)
        assertFalse(h.state.breached)
    }

    @Test
    fun `later chests event keeps breach count without double count`() {
        val h = ReadinggazophylaciumHost()
        h.dispatch(ReadinggazophylaciumEvent.SetChests(10))
        h.dispatch(ReadinggazophylaciumEvent.SetChecks(0))
        assertTrue(h.state.breached)
        h.dispatch(ReadinggazophylaciumEvent.SetChests(20))
        assertTrue(h.state.breached)
        assertEquals(1, h.stats.breachedCount)
    }
}
