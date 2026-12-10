package io.legado.app.core.host.readingbibliotheca

import io.legado.app.core.host.readingbibliotheca.ReadingbibliothecaEvent
import io.legado.app.core.host.readingbibliotheca.ReadingbibliothecaHost
import io.legado.app.core.host.readingbibliotheca.ReadingbibliothecaMark
import io.legado.app.core.host.readingbibliotheca.ReadingbibliothecaStage
import io.legado.app.core.host.readingbibliotheca.ReadingbibliothecaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读书库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbibliothecaHostTest {

    @Test
    fun `fresh host starts empty with zero efficiency and no disorder`() {
        val h = ReadingbibliothecaHost()
        assertEquals(ReadingbibliothecaStage.Empty, h.stage)
        assertEquals(0f, h.state.efficiency, 1e-4f)
        assertFalse(h.state.disordered)
    }

    @Test
    fun `set run seeds condition and leaves host non empty`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        assertTrue(h.stage != ReadingbibliothecaStage.Empty)
        assertEquals(150, h.state.spec.shelfRunM)
    }

    @Test
    fun `full run and moderate volumes land ready without disorder`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(300))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        // 300/300×0.5 + 10000/20000×0.5 = 0.5 + 0.25 = 0.75；册数 10000 不大于 15000，不混乱。
        assertEquals(0.75f, h.state.efficiency, 1e-4f)
        assertFalse(h.state.disordered)
        assertEquals(ReadingbibliothecaStage.Ready, h.stage)
    }

    @Test
    fun `efficiency blends run and volume parts`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        // 150/300×0.5 + 10000/20000×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.efficiency, 1e-4f)
    }

    @Test
    fun `run below ten clamps to ten and counts clamped`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(5))
        assertEquals(10, h.state.spec.shelfRunM)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbibliothecaMark.CLAMPED, h.lastMark)
        assertEquals(ReadingbibliothecaStage.Degraded, h.stage)
    }

    @Test
    fun `run above three hundred clamps to three hundred`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(400))
        assertEquals(300, h.state.spec.shelfRunM)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `volumes below one hundred clamps to one hundred`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(50))
        assertEquals(100, h.state.spec.catalogVolumeCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbibliothecaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `volumes above twenty thousand clamps to twenty thousand`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(30000))
        assertEquals(20000, h.state.spec.catalogVolumeCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `overloaded volumes are flagged disordered`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(16000))
        // 册数 16000 > 15000，判混乱。
        assertTrue(h.state.disordered)
        assertEquals(1, h.stats.disorderedCount)
        assertEquals(ReadingbibliothecaMark.DISORDERED, h.lastMark)
        assertEquals(ReadingbibliothecaStage.Degraded, h.stage)
    }

    @Test
    fun `volumes exactly fifteen thousand do not disorder`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(15000))
        // 册数 15000 不满足严格大于 15000，不判混乱。
        assertFalse(h.state.disordered)
        assertEquals(0, h.stats.disorderedCount)
    }

    @Test
    fun `repeating same run and volumes is idempotent`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingbibliothecaMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.efficiency, 1e-4f)
    }

    @Test
    fun `volumes before run is rejected and stays empty`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        assertEquals(ReadingbibliothecaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbibliothecaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        h.dispatch(ReadingbibliothecaEvent.Reset)
        assertEquals(ReadingbibliothecaStage.Empty, h.stage)
        assertEquals(0f, h.state.efficiency, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(400))
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        assertEquals(ReadingbibliothecaStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(400))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(16000))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(16000))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["disorderedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingbibliothecaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `volumes at upper bound still disordered`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(20000))
        assertTrue(h.state.disordered)
        assertEquals(1, h.stats.disorderedCount)
    }

    @Test
    fun `volumes at lower bound do not disorder`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(100))
        assertFalse(h.state.disordered)
        assertEquals(0, h.stats.disorderedCount)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(150))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(10000))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `minimal run and volumes compute low efficiency`() {
        val h = ReadingbibliothecaHost()
        h.dispatch(ReadingbibliothecaEvent.SetRun(10))
        h.dispatch(ReadingbibliothecaEvent.SetVolumes(100))
        assertEquals(0.0192f, h.state.efficiency, 1e-3f)
        assertFalse(h.state.disordered)
    }
}
