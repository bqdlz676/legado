package io.legado.app.core.host.readingscriptorium3

import io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Host
import io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Mark
import io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Stage
import io.legado.app.core.host.readingscriptorium3.ReadingScriptorium3Stats
import io.legado.app.core.host.readingscriptorium3.Readingscriptorium3Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缮写室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingScriptorium3HostTest {

    @Test
    fun `fresh host starts empty with zero clarity and not dim`() {
        val h = ReadingScriptorium3Host()
        assertEquals(ReadingScriptorium3Stage.Empty, h.stage)
        assertEquals(0f, h.state.clarity, 1e-6f)
        assertFalse(h.state.dim)
    }

    @Test
    fun `set desks lands ready with configured desks`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        assertEquals(ReadingScriptorium3Stage.Ready, h.stage)
        assertEquals(6, h.state.spec.desks)
    }

    @Test
    fun `full desks and full window compute full clarity`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(12))
        h.dispatch(Readingscriptorium3Event.SetWindow(3600))
        assertEquals(1f, h.state.clarity, 1e-6f)
        assertEquals(ReadingScriptorium3Stage.Ready, h.stage)
    }

    @Test
    fun `two desks and lowest window compute low clarity`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(2))
        h.dispatch(Readingscriptorium3Event.SetWindow(600))
        assertEquals(0.1667f, h.state.clarity, 1e-3f)
    }

    @Test
    fun `mid values compute half clarity`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(2100))
        assertEquals(0.55f, h.state.clarity, 1e-3f)
    }

    @Test
    fun `desks below two and above twelve both clamp`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(1))
        assertEquals(2, h.state.spec.desks)
        h.dispatch(Readingscriptorium3Event.SetDesks(15))
        assertEquals(12, h.state.spec.desks)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingScriptorium3Stage.Degraded, h.stage)
    }

    @Test
    fun `window below six hundred and above thirty six hundred both clamp`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(500))
        assertEquals(600, h.state.spec.windowMm)
        h.dispatch(Readingscriptorium3Event.SetWindow(4000))
        assertEquals(3600, h.state.spec.windowMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow window marks dim and counts`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(900))
        assertTrue(h.state.dim)
        assertEquals(1, h.stats.dimCount)
        assertEquals(ReadingScriptorium3Stage.Degraded, h.stage)
        assertEquals(ReadingScriptorium3Mark.DIM, h.lastMark)
    }

    @Test
    fun `window at one thousand stays not dim`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(1000))
        assertFalse(h.state.dim)
        assertEquals(0, h.stats.dimCount)
    }

    @Test
    fun `desks alone does not mark dim before window set`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(2))
        assertFalse(h.state.dim)
        assertEquals(0, h.stats.dimCount)
    }

    @Test
    fun `repeated same desks is idempotent and state unchanged`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        val before = h.state.clarity
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingScriptorium3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.clarity, 1e-6f)
        assertEquals(6, h.state.spec.desks)
    }

    @Test
    fun `repeated same window is idempotent`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(2100))
        h.dispatch(Readingscriptorium3Event.SetWindow(2100))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2100, h.state.spec.windowMm)
    }

    @Test
    fun `set window before desks is rejected`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetWindow(2100))
        assertEquals(ReadingScriptorium3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingScriptorium3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(1))
        h.dispatch(Readingscriptorium3Event.SetWindow(4000))
        h.dispatch(Readingscriptorium3Event.Reset)
        assertEquals(ReadingScriptorium3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.desks)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `clamped window still reads dim after floor`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(500))
        assertEquals(600, h.state.spec.windowMm)
        assertTrue(h.state.dim)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.dimCount)
    }

    @Test
    fun `degraded stays sticky after later plain update`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(900))
        h.dispatch(Readingscriptorium3Event.SetWindow(2100))
        assertEquals(ReadingScriptorium3Stage.Degraded, h.stage)
        assertFalse(h.state.dim)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingScriptorium3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `rejected event does not count as success`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetWindow(900))
        assertEquals(0, h.stats.successCount)
        assertEquals(1, h.stats.rejectedCount)
    }

    // 主路径：设案数 + 设窗宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        h.dispatch(Readingscriptorium3Event.SetWindow(2100))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位案数 6、窗宽未设取 600，明亮 = 6/12×0.4 + 600/3600×0.6 = 0.2 + 0.1 = 0.3；窗宽未设前不判昏暗。
    @Test
    fun `desks only blends minimum window part`() {
        val h = ReadingScriptorium3Host()
        h.dispatch(Readingscriptorium3Event.SetDesks(6))
        assertEquals(0.3f, h.state.clarity, 1e-4f)
        assertFalse(h.state.dim)
    }
}
