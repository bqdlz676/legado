package io.legado.app.core.host.inkmadder

import io.legado.app.core.host.inkmadder.InkmadderEvent
import io.legado.app.core.host.inkmadder.InkmadderHost
import io.legado.app.core.host.inkmadder.InkmadderMark
import io.legado.app.core.host.inkmadder.InkmadderStage
import io.legado.app.core.host.inkmadder.InkmadderStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 茜草墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkmadderHostTest {

    @Test
    fun `fresh host starts empty with zero purity and no darkening`() {
        val h = InkmadderHost()
        assertEquals(InkmadderStage.Empty, h.stage)
        assertEquals(0f, h.state.purity, 1e-4f)
        assertFalse(h.state.darkened)
    }

    @Test
    fun `set age seeds condition and leaves host non empty`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(5))
        assertTrue(h.stage != InkmadderStage.Empty)
        assertEquals(5, h.state.spec.rootAgeYears)
    }

    @Test
    fun `youngest root and full passes reach full purity without darkening`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(1))
        h.dispatch(InkmadderEvent.SetPasses(12))
        // (15-1)/14×0.5 + 12/12×0.5 = 0.5 + 0.5 = 1.0，1 年不判发暗。
        assertEquals(1f, h.state.purity, 1e-4f)
        assertFalse(h.state.darkened)
        assertEquals(InkmadderStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `old root is flagged darkened`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(12))
        h.dispatch(InkmadderEvent.SetPasses(6))
        // (15-12)/14×0.5 + 6/12×0.5 ≈ 0.1071 + 0.25 = 0.3571；12 > 8 判发暗。
        assertEquals(0.3571f, h.state.purity, 1e-3f)
        assertTrue(h.state.darkened)
        // SetAge、SetPasses 两次收口均按 darkened=true 各 +1（Host.kt:onSetAge:30、onSetPasses:32）→ 2
        assertEquals(2, h.stats.darkenedCount)
        assertEquals(InkmadderMark.DARKENED, h.lastMark)
        assertEquals(InkmadderStage.Degraded, h.stage)
    }

    @Test
    fun `age exactly eight does not darken`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(8))
        h.dispatch(InkmadderEvent.SetPasses(6))
        // (15-8)/14×0.5 + 6/12×0.5 = 0.25 + 0.25 = 0.5；闸门严格大于，等号不成立。
        assertEquals(0.5f, h.state.purity, 1e-3f)
        assertFalse(h.state.darkened)
    }

    @Test
    fun `age below one clamps to one and counts clamped`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(-3))
        assertEquals(1, h.state.spec.rootAgeYears)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmadderMark.CLAMPED, h.lastMark)
        assertEquals(InkmadderStage.Degraded, h.stage)
    }

    @Test
    fun `age above fifteen clamps to fifteen`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(20))
        assertEquals(15, h.state.spec.rootAgeYears)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `passes below one clamps to one`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(5))
        h.dispatch(InkmadderEvent.SetPasses(0))
        assertEquals(1, h.state.spec.extractPasses)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkmadderMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `passes above twelve clamps to twelve`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(5))
        h.dispatch(InkmadderEvent.SetPasses(20))
        assertEquals(12, h.state.spec.extractPasses)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same age and passes is idempotent`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(5))
        h.dispatch(InkmadderEvent.SetPasses(6))
        h.dispatch(InkmadderEvent.SetAge(5))
        h.dispatch(InkmadderEvent.SetPasses(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkmadderMark.IDEMPOTENT, h.lastMark)
        // (15-5)/14×0.5 + 6/12×0.5 ≈ 0.3571 + 0.25 = 0.6071。
        assertEquals(0.6071f, h.state.purity, 1e-3f)
    }

    @Test
    fun `passes before age is rejected and stays empty`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetPasses(6))
        assertEquals(InkmadderStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkmadderMark.REJECTED, h.lastMark)
    }

    @Test
    fun `oldest root drops age part to zero`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(15))
        h.dispatch(InkmadderEvent.SetPasses(12))
        // (15-15)/14×0.5 + 12/12×0.5 = 0 + 0.5 = 0.5；15 > 8 判发暗。
        assertEquals(0.5f, h.state.purity, 1e-3f)
        assertTrue(h.state.darkened)
    }

    @Test
    fun `youngest root and single pass keep low purity`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(1))
        h.dispatch(InkmadderEvent.SetPasses(1))
        // (15-1)/14×0.5 + 1/12×0.5 ≈ 0.5 + 0.0417 = 0.5417。
        assertEquals(0.5417f, h.state.purity, 1e-3f)
        assertFalse(h.state.darkened)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(1))
        h.dispatch(InkmadderEvent.SetPasses(12))
        h.dispatch(InkmadderEvent.Reset)
        assertEquals(InkmadderStage.Empty, h.stage)
        assertEquals(0f, h.state.purity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(-3))
        h.dispatch(InkmadderEvent.SetAge(1))
        assertEquals(InkmadderStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(-3))
        h.dispatch(InkmadderEvent.SetPasses(6))
        h.dispatch(InkmadderEvent.SetPasses(6))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkmadderStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `reset after degraded clears mark and reason`() {
        val h = InkmadderHost()
        h.dispatch(InkmadderEvent.SetAge(-3))
        h.dispatch(InkmadderEvent.Reset)
        assertEquals(InkmadderStage.Empty, h.stage)
        assertEquals(InkmadderMark.PLAIN, h.lastMark)
        assertEquals(null, h.reason)
    }
}
