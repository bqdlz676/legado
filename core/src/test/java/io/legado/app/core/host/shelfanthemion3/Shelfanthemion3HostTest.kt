package io.legado.app.core.host.shelfanthemion3

import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Event
import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Host
import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Mark
import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Stage
import io.legado.app.core.host.shelfanthemion3.Shelfanthemion3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 花叶饰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Shelfanthemion3HostTest {

    @Test
    fun `fresh host starts empty with zero flourish and not stiff`() {
        val h = Shelfanthemion3Host()
        assertEquals(Shelfanthemion3Stage.Empty, h.stage)
        assertEquals(0f, h.state.flourish, 1e-6f)
        assertFalse(h.state.stiff)
    }

    @Test
    fun `set petals lands ready with configured petals`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        assertEquals(Shelfanthemion3Stage.Ready, h.stage)
        assertEquals(8, h.state.spec.petals)
    }

    @Test
    fun `sixteen petals and full curl computes full flourish`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(16))
        h.dispatch(Shelfanthemion3Event.SetCurl(80))
        assertEquals(1f, h.state.flourish, 1e-3f)
        assertEquals(Shelfanthemion3Stage.Ready, h.stage)
    }

    @Test
    fun `two petals and least curl computes low flourish`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(2))
        h.dispatch(Shelfanthemion3Event.SetCurl(5))
        assertEquals(0.1f, h.state.flourish, 1e-3f)
    }

    @Test
    fun `eight petals and mid curl computes half flourish`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        h.dispatch(Shelfanthemion3Event.SetCurl(40))
        assertEquals(0.5f, h.state.flourish, 1e-3f)
    }

    @Test
    fun `petals below two and above sixteen both clamp`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(1))
        assertEquals(2, h.state.spec.petals)
        h.dispatch(Shelfanthemion3Event.SetPetals(20))
        assertEquals(16, h.state.spec.petals)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfanthemion3Stage.Degraded, h.stage)
    }

    @Test
    fun `curl below five and above eighty both clamp`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        h.dispatch(Shelfanthemion3Event.SetCurl(0))
        assertEquals(5, h.state.spec.curlMm)
        h.dispatch(Shelfanthemion3Event.SetCurl(90))
        assertEquals(80, h.state.spec.curlMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `tight curl marks stiff and counts`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        h.dispatch(Shelfanthemion3Event.SetCurl(10))
        assertTrue(h.state.stiff)
        assertEquals(1, h.stats.stiffCount)
        assertEquals(Shelfanthemion3Stage.Degraded, h.stage)
        assertEquals(Shelfanthemion3Mark.STIFF, h.lastMark)
    }

    @Test
    fun `curl at fifteen stays not stiff`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        h.dispatch(Shelfanthemion3Event.SetCurl(15))
        assertFalse(h.state.stiff)
        assertEquals(0, h.stats.stiffCount)
    }

    @Test
    fun `repeated same petals is idempotent and state unchanged`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        val before = h.state.flourish
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfanthemion3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.flourish, 1e-6f)
        assertEquals(8, h.state.spec.petals)
    }

    @Test
    fun `repeated same curl is idempotent`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(8))
        h.dispatch(Shelfanthemion3Event.SetCurl(40))
        h.dispatch(Shelfanthemion3Event.SetCurl(40))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(40, h.state.spec.curlMm)
    }

    @Test
    fun `curl before petals is rejected in empty`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetCurl(40))
        assertEquals(Shelfanthemion3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfanthemion3Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(1))
        h.dispatch(Shelfanthemion3Event.SetCurl(90))
        h.dispatch(Shelfanthemion3Event.Reset)
        assertEquals(Shelfanthemion3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.petals)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = Shelfanthemion3Host()
        h.dispatch(Shelfanthemion3Event.SetPetals(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = Shelfanthemion3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
