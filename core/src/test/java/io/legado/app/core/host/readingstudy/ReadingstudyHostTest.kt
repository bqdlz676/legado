package io.legado.app.core.host.readingstudy

import io.legado.app.core.host.readingstudy.ReadingstudyEvent
import io.legado.app.core.host.readingstudy.ReadingstudyHost
import io.legado.app.core.host.readingstudy.ReadingstudyMark
import io.legado.app.core.host.readingstudy.ReadingstudyStage
import io.legado.app.core.host.readingstudy.ReadingstudyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读书斋状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingstudyHostTest {

    private fun host(): ReadingstudyHost = ReadingstudyHost()

    @Test
    fun `desks below minimum clamped to one`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(0))
        assertEquals(1, h.state.spec.deskCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingstudyMark.CLAMPED, h.lastMark)
        assertEquals(ReadingstudyStage.Degraded, h.stage)
    }

    @Test
    fun `desks above maximum clamped to six`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(10))
        assertEquals(6, h.state.spec.deskCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `light before desks rejected`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetLight(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingstudyMark.REJECTED, h.lastMark)
        assertEquals(ReadingstudyStage.Empty, h.stage)
    }

    @Test
    fun `light below minimum clamped to zero`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(-0.3f))
        assertEquals(0f, h.state.spec.windowLightRatio, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `light above maximum clamped to one`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(1.5f))
        assertEquals(1f, h.state.spec.windowLightRatio, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `focus reaches one at full desks and ideal light`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(6))
        h.dispatch(ReadingstudyEvent.SetLight(0.45f))
        assertEquals(1f, h.state.focus, 0f)
    }

    @Test
    fun `focus minimal desks with ideal light`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(1))
        h.dispatch(ReadingstudyEvent.SetLight(0.45f))
        val expected = 1f / 6f * 0.4f + 1f * 0.6f
        assertEquals(expected, h.state.focus, 1e-6f)
    }

    @Test
    fun `glare true when light above eighty five`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(0.95f))
        assertTrue(h.state.glare)
        assertEquals(1, h.stats.glareCount)
        assertEquals(ReadingstudyMark.GLARE, h.lastMark)
        assertEquals(ReadingstudyStage.Degraded, h.stage)
    }

    @Test
    fun `glare false when light below eighty five`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(0.6f))
        assertFalse(h.state.glare)
        assertEquals(0, h.stats.glareCount)
    }

    @Test
    fun `glare boundary equal eighty five does not trigger`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(0.85f))
        assertFalse(h.state.glare)
        assertEquals(0, h.stats.glareCount)
    }

    @Test
    fun `repeated same desks and light counted idempotent`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(0.5f))
        h.dispatch(ReadingstudyEvent.SetLight(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingstudyMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset clears study and returns empty`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(4))
        h.dispatch(ReadingstudyEvent.SetLight(0.95f))
        h.dispatch(ReadingstudyEvent.Reset)
        assertEquals(ReadingstudyStage.Empty, h.stage)
        assertEquals(1, h.state.spec.deskCount)
        assertEquals(0f, h.state.spec.windowLightRatio, 0f)
        assertFalse(h.state.glare)
    }

    @Test
    fun `ready stage for compliant spec`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(0.5f))
        assertEquals(ReadingstudyStage.Ready, h.stage)
    }

    @Test
    fun `degraded stage persists after clamped input`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(10))
        h.dispatch(ReadingstudyEvent.SetLight(0.5f))
        assertEquals(ReadingstudyStage.Degraded, h.stage)
    }

    @Test
    fun `non finite light enters failed and later events rejected`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(3))
        h.dispatch(ReadingstudyEvent.SetLight(Float.NaN))
        assertEquals(ReadingstudyStage.Failed, h.stage)
        assertEquals(ReadingstudyMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
        h.dispatch(ReadingstudyEvent.SetLight(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingstudyStage.Failed, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(ReadingstudyEvent.SetDesks(10))
        h.dispatch(ReadingstudyEvent.SetLight(0.95f))
        h.dispatch(ReadingstudyEvent.SetLight(0.95f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["glareCount"])
        assertEquals(1, snap["idempotentCount"])
        val empty = ReadingstudyStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
