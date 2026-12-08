package io.legado.app.core.host.readingvestiarium2

import io.legado.app.core.host.readingvestiarium2.Readingvestiarium2Event
import io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Host
import io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Mark
import io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Stage
import io.legado.app.core.host.readingvestiarium2.ReadingVestiarium2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 衣帽间状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingVestiarium2HostTest {

    @Test
    fun `fresh host starts empty with zero wardrobe and not cluttered`() {
        val h = ReadingVestiarium2Host()
        assertEquals(ReadingVestiarium2Stage.Empty, h.stage)
        assertEquals(0f, h.state.wardrobe, 1e-6f)
        assertFalse(h.state.cluttered)
    }

    @Test
    fun `set pegs lands ready with configured pegs`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        assertEquals(ReadingVestiarium2Stage.Ready, h.stage)
        assertEquals(12, h.state.spec.pegs)
    }

    @Test
    fun `twenty four pegs and full bench computes full wardrobe`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(24))
        h.dispatch(Readingvestiarium2Event.SetBench(2200))
        assertEquals(1f, h.state.wardrobe, 1e-6f)
        assertEquals(ReadingVestiarium2Stage.Ready, h.stage)
    }

    @Test
    fun `four pegs and low bench computes baseline wardrobe`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(4))
        h.dispatch(Readingvestiarium2Event.SetBench(400))
        assertEquals(0.175f, h.state.wardrobe, 1e-3f)
    }

    @Test
    fun `mid values compute halfway wardrobe`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(1100))
        assertEquals(0.5f, h.state.wardrobe, 1e-3f)
    }

    @Test
    fun `pegs below four and above twenty four both clamp`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(2))
        assertEquals(4, h.state.spec.pegs)
        h.dispatch(Readingvestiarium2Event.SetPegs(30))
        assertEquals(24, h.state.spec.pegs)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingVestiarium2Stage.Degraded, h.stage)
    }

    @Test
    fun `bench below four hundred and above twenty two hundred both clamp`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(200))
        assertEquals(400, h.state.spec.benchMm)
        h.dispatch(Readingvestiarium2Event.SetBench(2600))
        assertEquals(2200, h.state.spec.benchMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `bench six hundred marks cluttered and counts`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(600))
        assertTrue(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
        assertEquals(ReadingVestiarium2Stage.Degraded, h.stage)
        assertEquals(ReadingVestiarium2Mark.CLUTTERED, h.lastMark)
    }

    @Test
    fun `bench seven hundred stays not cluttered`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(700))
        assertFalse(h.state.cluttered)
        assertEquals(0, h.stats.clutteredCount)
    }

    @Test
    fun `repeated same pegs is idempotent and state unchanged`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        val before = h.state.wardrobe
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingVestiarium2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.wardrobe, 1e-6f)
        assertEquals(12, h.state.spec.pegs)
    }

    @Test
    fun `repeated same bench is idempotent`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(1100))
        h.dispatch(Readingvestiarium2Event.SetBench(1100))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(1100, h.state.spec.benchMm)
    }

    @Test
    fun `bench before pegs is rejected and stays empty`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetBench(1100))
        assertEquals(ReadingVestiarium2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(ReadingVestiarium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `second rejected event still counts rejection without success`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetBench(600))
        h.dispatch(Readingvestiarium2Event.SetBench(700))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
        assertEquals(0, h.state.spec.benchMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(2))
        h.dispatch(Readingvestiarium2Event.SetBench(2600))
        h.dispatch(Readingvestiarium2Event.Reset)
        assertEquals(ReadingVestiarium2Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.pegs)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingVestiarium2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `pegs only leaves wardrobe zero and cluttered false under guard`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(24))
        assertEquals(ReadingVestiarium2Stage.Ready, h.stage)
        assertEquals(0f, h.state.wardrobe, 1e-6f)
        assertFalse(h.state.cluttered)
    }

    @Test
    fun `bench below lower bound clamps to four hundred and still counts cluttered`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(24))
        h.dispatch(Readingvestiarium2Event.SetBench(200))
        assertEquals(400, h.state.spec.benchMm)
        assertTrue(h.state.cluttered)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.clutteredCount)
    }

    @Test
    fun `moving bench off threshold clears snapshot flag`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(600))
        assertTrue(h.state.cluttered)
        h.dispatch(Readingvestiarium2Event.SetBench(700))
        assertFalse(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
    }

    // 主路径：成对合规输入各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted pair`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(1100))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：挂钩满档 24、长凳下限 400，收纳感 = 24/24×0.45 + 400/2200×0.55 = 0.55；400 < 700 判拥挤。
    @Test
    fun `full pegs and low bench compute partial wardrobe and clutter`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(24))
        h.dispatch(Readingvestiarium2Event.SetBench(400))
        assertEquals(0.55f, h.state.wardrobe, 1e-3f)
        assertTrue(h.state.cluttered)
    }

    @Test
    fun `repeated pegs event does not re-count cluttered`() {
        val h = ReadingVestiarium2Host()
        h.dispatch(Readingvestiarium2Event.SetPegs(12))
        h.dispatch(Readingvestiarium2Event.SetBench(600))
        assertTrue(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
        h.dispatch(Readingvestiarium2Event.SetPegs(16))
        assertTrue(h.state.cluttered)
        assertEquals(1, h.stats.clutteredCount)
    }
}
