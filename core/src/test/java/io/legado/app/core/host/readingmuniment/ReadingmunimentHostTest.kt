package io.legado.app.core.host.readingmuniment

import io.legado.app.core.host.readingmuniment.MunimentSpec
import io.legado.app.core.host.readingmuniment.ReadingmunimentEvent
import io.legado.app.core.host.readingmuniment.ReadingmunimentHost
import io.legado.app.core.host.readingmuniment.ReadingmunimentMark
import io.legado.app.core.host.readingmuniment.ReadingmunimentStage
import io.legado.app.core.host.readingmuniment.ReadingmunimentStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读契券库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingmunimentHostTest {

    @Test
    fun `fresh host starts empty with zero protection and no corrosion`() {
        val h = ReadingmunimentHost()
        assertEquals(ReadingmunimentStage.Empty, h.stage)
        assertEquals(0f, h.state.protection, 1e-4f)
        assertFalse(h.state.corroded)
        assertEquals(1, h.state.spec.chestCount)
        assertEquals(0, h.state.spec.securityGrade)
    }

    @Test
    fun `set chests seeds condition and lands ready`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(40))
        assertEquals(ReadingmunimentStage.Ready, h.stage)
        assertEquals(40, h.state.spec.chestCount)
    }

    @Test
    fun `grade blends into protection`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(40))
        h.dispatch(ReadingmunimentEvent.SetGrade(3))
        assertEquals(0.56f, h.state.protection, 1e-4f)
    }

    @Test
    fun `chests out of range clamp to bounds`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(0))
        assertEquals(1, h.state.spec.chestCount)
        h.dispatch(ReadingmunimentEvent.SetChests(90))
        assertEquals(80, h.state.spec.chestCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingmunimentMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `grade out of range clamps to bounds`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(40))
        h.dispatch(ReadingmunimentEvent.SetGrade(-1))
        assertEquals(0, h.state.spec.securityGrade)
        h.dispatch(ReadingmunimentEvent.SetGrade(9))
        assertEquals(5, h.state.spec.securityGrade)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low grade over many chests flags corroded and degrades`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(41))
        h.dispatch(ReadingmunimentEvent.SetGrade(1))
        assertTrue(h.state.corroded)
        assertEquals(1, h.stats.corrodedCount)
        assertEquals(ReadingmunimentMark.CORRODED, h.lastMark)
        assertEquals(ReadingmunimentStage.Degraded, h.stage)
    }

    @Test
    fun `set grade before chests is rejected and stays empty`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetGrade(3))
        assertEquals(ReadingmunimentStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingmunimentMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.securityGrade)
    }

    @Test
    fun `repeating same chests and grade is idempotent`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(40))
        h.dispatch(ReadingmunimentEvent.SetGrade(3))
        h.dispatch(ReadingmunimentEvent.SetChests(40))
        h.dispatch(ReadingmunimentEvent.SetGrade(3))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingmunimentMark.IDEMPOTENT, h.lastMark)
        assertEquals(3, h.state.spec.securityGrade)
    }

    @Test
    fun `resubmitting a clamped chest still counts clamped not idempotent`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(0))
        h.dispatch(ReadingmunimentEvent.SetChests(0))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `forty chests with grade one does not corrode`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(40))
        h.dispatch(ReadingmunimentEvent.SetGrade(1))
        assertFalse(h.state.corroded)
        assertEquals(0, h.stats.corrodedCount)
    }

    @Test
    fun `forty-one chests with grade two does not corrode`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(41))
        h.dispatch(ReadingmunimentEvent.SetGrade(2))
        assertFalse(h.state.corroded)
        assertEquals(0, h.stats.corrodedCount)
    }

    @Test
    fun `max terms reach full protection without corrosion`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(80))
        h.dispatch(ReadingmunimentEvent.SetGrade(5))
        assertEquals(1f, h.state.protection, 1e-4f)
        assertFalse(h.state.corroded)
    }

    @Test
    fun `min terms keep minimal protection`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(1))
        h.dispatch(ReadingmunimentEvent.SetGrade(0))
        assertEquals(0.005f, h.state.protection, 1e-4f)
        assertFalse(h.state.corroded)
    }

    @Test
    fun `degraded state persists until reset`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(41))
        h.dispatch(ReadingmunimentEvent.SetGrade(1))
        h.dispatch(ReadingmunimentEvent.SetChests(41))
        h.dispatch(ReadingmunimentEvent.SetGrade(2))
        assertEquals(ReadingmunimentStage.Degraded, h.stage)
        h.dispatch(ReadingmunimentEvent.Reset)
        assertEquals(ReadingmunimentStage.Empty, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(41))
        h.dispatch(ReadingmunimentEvent.SetGrade(1))
        h.dispatch(ReadingmunimentEvent.Reset)
        assertEquals(ReadingmunimentStage.Empty, h.stage)
        assertFalse(h.state.corroded)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(0))
        h.dispatch(ReadingmunimentEvent.SetChests(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingmunimentStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(MunimentSpec(1, 0), h.state.spec)
    }

    // 主路径：设契箱 + 设等级两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(40))
        h.dispatch(ReadingmunimentEvent.SetGrade(3))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满契箱 80、等级未设取 0，防护 = 80/80×0.4 + 0/5×0.6 = 0.4。
    @Test
    fun `chests only blends zero grade part`() {
        val h = ReadingmunimentHost()
        h.dispatch(ReadingmunimentEvent.SetChests(80))
        assertEquals(0.4f, h.state.protection, 1e-4f)
    }
}
