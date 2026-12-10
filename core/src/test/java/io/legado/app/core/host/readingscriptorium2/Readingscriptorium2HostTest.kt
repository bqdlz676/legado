package io.legado.app.core.host.readingscriptorium2

import io.legado.app.core.host.readingscriptorium2.Scriptorium2Mark
import io.legado.app.core.host.readingscriptorium2.Scriptorium2Stage
import io.legado.app.core.host.readingscriptorium2.Scriptorium2Spec
import io.legado.app.core.host.readingscriptorium2.Readingscriptorium2Event
import io.legado.app.core.host.readingscriptorium2.Readingscriptorium2Host
import io.legado.app.core.host.readingscriptorium2.Readingscriptorium2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 抄写室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingscriptorium2HostTest {

    @Test
    fun `fresh host starts idle with zero lines and flow`() {
        val h = Readingscriptorium2Host()
        assertEquals(Scriptorium2Stage.Idle, h.stage)
        assertEquals(0, h.state.lines)
        assertEquals(0f, h.state.inkFlow, 1e-6f)
    }

    @Test
    fun `line cap below one clamps to min`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(lineCap = 0, quillSharp = 0f))
        assertEquals(1, h.state.spec.lineCap)
    }

    @Test
    fun `line cap above two hundred clamps to max`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(lineCap = 300, quillSharp = 0f))
        assertEquals(200, h.state.spec.lineCap)
    }

    @Test
    fun `quill below zero clamps to min`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, -0.4f))
        h.dispatch(Readingscriptorium2Event.Sharpen(-0.4f))
        assertEquals(0f, h.state.spec.quillSharp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `quill above one clamps to max`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 1.3f))
        h.dispatch(Readingscriptorium2Event.Sharpen(1.3f))
        assertEquals(1f, h.state.spec.quillSharp, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `write accumulates lines and flow follows formula`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0.5f))
        h.dispatch(Readingscriptorium2Event.Write(10))
        assertEquals(10, h.state.lines)
        // 0.5 + 10×0.004 = 0.54
        assertEquals(0.54f, h.state.inkFlow, 1e-6f)
    }

    @Test
    fun `full lines saturate flow at one`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(200, 1f))
        h.dispatch(Readingscriptorium2Event.Write(200))
        assertEquals(1f, h.state.inkFlow, 1e-6f)
    }

    @Test
    fun `lines reaching cap lands cap reached`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(5, 0f))
        h.dispatch(Readingscriptorium2Event.Write(5))
        assertEquals(Scriptorium2Stage.CapReached, h.stage)
        assertEquals(1, h.stats.capReachedCount)
        assertEquals(Scriptorium2Mark.CAPREACHED, h.lastMark)
    }

    @Test
    fun `lines below cap lands writing`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0f))
        h.dispatch(Readingscriptorium2Event.Write(3))
        assertEquals(Scriptorium2Stage.Writing, h.stage)
        assertEquals(0, h.stats.capReachedCount)
    }

    @Test
    fun `repeated sharpen event is idempotent`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0.5f))
        h.dispatch(Readingscriptorium2Event.Sharpen(0.5f))
        val before = h.state.inkFlow
        h.dispatch(Readingscriptorium2Event.Sharpen(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Scriptorium2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.inkFlow, 1e-6f)
    }

    @Test
    fun `zero line write is idempotent and keeps lines`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0f))
        h.dispatch(Readingscriptorium2Event.Write(4))
        h.dispatch(Readingscriptorium2Event.Write(0))
        assertEquals(4, h.state.lines)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `done binds and later writes are rejected`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0f))
        h.dispatch(Readingscriptorium2Event.Write(3))
        h.dispatch(Readingscriptorium2Event.Done)
        assertEquals(Scriptorium2Stage.Bound, h.stage)
        h.dispatch(Readingscriptorium2Event.Write(2))
        assertEquals(3, h.state.lines)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Scriptorium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to idle with zero lines`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0.5f))
        h.dispatch(Readingscriptorium2Event.Write(6))
        h.dispatch(Readingscriptorium2Event.Reset)
        assertEquals(Scriptorium2Stage.Idle, h.stage)
        assertEquals(0, h.state.lines)
        assertEquals(0f, h.state.inkFlow, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `negative write is rejected and lines unchanged`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0f))
        h.dispatch(Readingscriptorium2Event.Write(4))
        h.dispatch(Readingscriptorium2Event.Write(-2))
        assertEquals(4, h.state.lines)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non finite sharpen is rejected`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0f))
        h.dispatch(Readingscriptorium2Event.Sharpen(Float.NaN))
        assertEquals(Scriptorium2Stage.Idle, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Scriptorium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats merge is associative and commutative`() {
        val a = Readingscriptorium2Stats.Empty.bump(eventTotal = 2, success = 1)
        val b = Readingscriptorium2Stats.Empty.bump(eventTotal = 3, rejected = 1)
        val c = Readingscriptorium2Stats.Empty.bump(clamped = 2, idempotent = 1)
        assertEquals(a.merge(b).merge(c), a.merge(b.merge(c)))
        assertEquals(a.merge(b), b.merge(a))
        assertEquals(Readingscriptorium2Stats.Empty.merge(a), a)
    }

    // 主路径：抄写 + 削笔两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0f))
        h.dispatch(Readingscriptorium2Event.Write(3))
        h.dispatch(Readingscriptorium2Event.Sharpen(0.6f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：构造锐度 0.5、抄写 3 行，墨流 = 0.5 + 3×0.004 = 0.512；未满上限，落 Writing。
    @Test
    fun `small write keeps writing with partial flow`() {
        val h = Readingscriptorium2Host(Scriptorium2Spec(10, 0.5f))
        h.dispatch(Readingscriptorium2Event.Write(3))
        assertEquals(3, h.state.lines)
        assertEquals(0.512f, h.state.inkFlow, 1e-6f)
        assertEquals(Scriptorium2Stage.Writing, h.stage)
    }
}
