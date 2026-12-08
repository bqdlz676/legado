package io.legado.app.core.host.inkblossom

import io.legado.app.core.host.inkblossom.InkblossomEvent
import io.legado.app.core.host.inkblossom.InkblossomHost
import io.legado.app.core.host.inkblossom.InkblossomMark
import io.legado.app.core.host.inkblossom.InkblossomStage
import io.legado.app.core.host.inkblossom.InkblossomStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨花状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkblossomHostTest {

    @Test
    fun `fresh host starts empty with zero bloom and not smeared`() {
        val h = InkblossomHost()
        assertEquals(InkblossomStage.Empty, h.stage)
        assertEquals(0f, h.state.bloom, 1e-4f)
        assertFalse(h.state.smeared)
    }

    @Test
    fun `set petals seeds condition and lands ready`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(20))
        assertEquals(InkblossomStage.Ready, h.stage)
        assertEquals(1f, h.state.bloom, 1e-4f)
        assertFalse(h.state.smeared)
    }

    @Test
    fun `petals below three clamps to three and counts clamped`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(1))
        assertEquals(3, h.state.spec.petalCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblossomMark.CLAMPED, h.lastMark)
        assertEquals(InkblossomStage.Degraded, h.stage)
    }

    @Test
    fun `petals above twenty clamps to twenty`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(28))
        assertEquals(20, h.state.spec.petalCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `bleed above one clamps to one`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(1.5f))
        assertEquals(1f, h.state.spec.inkBleed, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative bleed clamps to zero and counts clamped`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(-0.4f))
        assertEquals(0f, h.state.spec.inkBleed, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkblossomMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `few petals on heavy bleed keeps low bloom`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(3))
        h.dispatch(InkblossomEvent.SetBleed(1f))
        assertFalse(h.state.smeared)
        assertEquals(0.075f, h.state.bloom, 1e-3f)
    }

    @Test
    fun `bleed above eighty five percent smears and counts smeared`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(0.86f))
        assertTrue(h.state.smeared)
        assertEquals(1, h.stats.smearedCount)
        assertEquals(InkblossomMark.SMEARED, h.lastMark)
        assertEquals(InkblossomStage.Degraded, h.stage)
    }

    @Test
    fun `bleed exactly eighty five percent does not smear`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        // 0.85 恰等于阈值，严格大于才漶漫。
        h.dispatch(InkblossomEvent.SetBleed(0.85f))
        assertFalse(h.state.smeared)
    }

    @Test
    fun `bleed below eighty five percent does not smear`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(0.84f))
        assertFalse(h.state.smeared)
    }

    @Test
    fun `repeating same petals and bleed is idempotent`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(0.5f))
        h.dispatch(InkblossomEvent.SetBleed(0.5f))
        h.dispatch(InkblossomEvent.SetPetals(12))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkblossomMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `set bleed before petals is rejected and stays empty`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetBleed(0.5f))
        assertEquals(InkblossomStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblossomMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite bleed enters failed and later events are rejected`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(Float.POSITIVE_INFINITY))
        assertEquals(InkblossomStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkblossomEvent.SetPetals(15))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkblossomMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(0.5f))
        h.dispatch(InkblossomEvent.Reset)
        assertEquals(InkblossomStage.Empty, h.stage)
        assertEquals(0f, h.state.bloom, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(28))
        h.dispatch(InkblossomEvent.SetPetals(28))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkblossomStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names bleed field`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(Float.NaN))
        assertTrue(h.reason!!.contains("墨晕"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkblossomHost()
        h.dispatch(InkblossomEvent.SetPetals(12))
        h.dispatch(InkblossomEvent.SetBleed(Float.POSITIVE_INFINITY))
        h.dispatch(InkblossomEvent.Reset)
        assertEquals(InkblossomStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkblossomMark.PLAIN, h.lastMark)
    }
}
