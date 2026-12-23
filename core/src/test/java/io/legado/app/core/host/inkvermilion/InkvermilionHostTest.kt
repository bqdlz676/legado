package io.legado.app.core.host.inkvermilion

import io.legado.app.core.host.inkvermilion.InkvermilionEvent
import io.legado.app.core.host.inkvermilion.InkvermilionHost
import io.legado.app.core.host.inkvermilion.InkvermilionMark
import io.legado.app.core.host.inkvermilion.InkvermilionStage
import io.legado.app.core.host.inkvermilion.InkvermilionStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朱砂墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkvermilionHostTest {

    private fun host(): InkvermilionHost = InkvermilionHost()

    @Test
    fun `grain below minimum clamped to five`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(1f))
        assertEquals(5f, h.state.spec.grainMicron, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkvermilionMark.CLAMPED, h.lastMark)
        assertEquals(InkvermilionStage.Degraded, h.stage)
    }

    @Test
    fun `grain above maximum clamped to sixty`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(90f))
        assertEquals(60f, h.state.spec.grainMicron, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum before grain rejected`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetAlum(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkvermilionMark.REJECTED, h.lastMark)
        assertEquals(InkvermilionStage.Empty, h.stage)
    }

    @Test
    fun `alum below minimum clamped to zero`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(-0.2f))
        assertEquals(0f, h.state.spec.alumRatio, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum above maximum clamped to one`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(1.4f))
        assertEquals(1f, h.state.spec.alumRatio, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `saturation reaches one at ideal grain and full alum`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(1f))
        assertEquals(1f, h.state.saturation, 0f)
    }

    @Test
    fun `saturation ideal grain with no alum equals sixty percent`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(0f))
        assertEquals(0.6f, h.state.saturation, 1e-6f)
    }

    @Test
    fun `clogging true when alum above seventy five`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(0.9f))
        assertTrue(h.state.clogging)
        assertEquals(1, h.stats.cloggingCount)
        assertEquals(InkvermilionMark.CLOGGING, h.lastMark)
        assertEquals(InkvermilionStage.Degraded, h.stage)
    }

    @Test
    fun `clogging false when alum below seventy five`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(0.5f))
        assertFalse(h.state.clogging)
        assertEquals(0, h.stats.cloggingCount)
    }

    @Test
    fun `clogging boundary equal seventy five does not trigger`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(0.75f))
        assertFalse(h.state.clogging)
        assertEquals(0, h.stats.cloggingCount)
    }

    @Test
    fun `repeated same grain and alum counted idempotent`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(0.4f))
        h.dispatch(InkvermilionEvent.SetAlum(0.4f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkvermilionMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset clears vermilion and returns empty`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(30f))
        h.dispatch(InkvermilionEvent.SetAlum(0.9f))
        h.dispatch(InkvermilionEvent.Reset)
        assertEquals(InkvermilionStage.Empty, h.stage)
        assertEquals(5f, h.state.spec.grainMicron, 0f)
        assertEquals(0f, h.state.spec.alumRatio, 0f)
        assertFalse(h.state.clogging)
    }

    @Test
    fun `ready stage for compliant spec`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(20f))
        h.dispatch(InkvermilionEvent.SetAlum(0.4f))
        assertEquals(InkvermilionStage.Ready, h.stage)
    }

    @Test
    fun `degraded stage persists after clamped input`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(90f))
        h.dispatch(InkvermilionEvent.SetAlum(0.4f))
        assertEquals(InkvermilionStage.Degraded, h.stage)
    }

    @Test
    fun `non finite grain enters failed and later events rejected`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(Float.POSITIVE_INFINITY))
        assertEquals(InkvermilionStage.Failed, h.stage)
        assertEquals(InkvermilionMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
        h.dispatch(InkvermilionEvent.SetAlum(0.4f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkvermilionStage.Failed, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(InkvermilionEvent.SetGrain(90f))
        h.dispatch(InkvermilionEvent.SetAlum(0.9f))
        h.dispatch(InkvermilionEvent.SetAlum(0.9f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["cloggingCount"])
        assertEquals(1, snap["idempotentCount"])
        val empty = InkvermilionStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
