package io.legado.app.core.host.inklampblack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 灯黑状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InklampblackHostTest {

    @Test
    fun `fresh host starts empty with zero blackness and no blue cast`() {
        val h = InklampblackHost()
        assertEquals(InklampblackStage.Empty, h.stage)
        assertEquals(0f, h.state.blackness, 1e-4f)
        assertFalse(h.state.blueCast)
        assertEquals(0f, h.state.spec.sootGrams, 1e-4f)
        assertEquals(1, h.state.spec.wickCount)
    }

    @Test
    fun `set soot seeds condition and lands ready`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(25f))
        assertEquals(InklampblackStage.Ready, h.stage)
        assertEquals(25f, h.state.spec.sootGrams, 1e-4f)
    }

    @Test
    fun `standard soot and wick compute blackness without blue cast`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(25f))
        h.dispatch(InklampblackEvent.SetWicks(6))
        // 25/50×0.7 + 6/12×0.3 = 0.35 + 0.15 = 0.50，不判泛蓝。
        assertEquals(0.50f, h.state.blackness, 1e-3f)
        assertFalse(h.state.blueCast)
        assertEquals(InklampblackStage.Ready, h.stage)
    }

    @Test
    fun `soot below zero clamps to zero and above fifty clamps to fifty`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(-1f))
        assertEquals(0f, h.state.spec.sootGrams, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InklampblackEvent.SetSoot(60f))
        assertEquals(50f, h.state.spec.sootGrams, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `wick below one clamps to one and above twelve clamps to twelve`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(25f))
        h.dispatch(InklampblackEvent.SetWicks(0))
        assertEquals(1, h.state.spec.wickCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InklampblackEvent.SetWicks(20))
        assertEquals(12, h.state.spec.wickCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low soot marks blue cast and degrades`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(4.9f))
        h.dispatch(InklampblackEvent.SetWicks(6))
        assertTrue(h.state.blueCast)
        assertEquals(1, h.stats.blueCastCount)
        // 后到的 SetWicks 收口时 blueCast=true 但非 clamped，覆盖 lastMark=PLAIN（Host.kt:194），前置 BLUE 标记被覆盖
        assertEquals(InklampblackMark.PLAIN, h.lastMark)
        assertEquals(InklampblackStage.Degraded, h.stage)
    }

    @Test
    fun `soot exactly five does not blue cast`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(5f))
        // 严格小于 5 克才判泛蓝，临界值 5 不判。
        assertFalse(h.state.blueCast)
    }

    @Test
    fun `soot four point nine blue casts`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(4.9f))
        assertTrue(h.state.blueCast)
    }

    @Test
    fun `wick event reads back blue cast without double counting`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(4.9f))
        h.dispatch(InklampblackEvent.SetWicks(6))
        h.dispatch(InklampblackEvent.SetWicks(7))
        assertTrue(h.state.blueCast)
        assertEquals(1, h.stats.blueCastCount)
        assertEquals(InklampblackMark.PLAIN, h.lastMark)
    }

    @Test
    fun `blackness reaches one at fifty soot and twelve wicks`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(50f))
        h.dispatch(InklampblackEvent.SetWicks(12))
        assertEquals(1f, h.state.blackness, 1e-4f)
        assertTrue(h.state.blackness <= 1f)
    }

    @Test
    fun `blackness stays floor at zero soot and one wick`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(0f))
        h.dispatch(InklampblackEvent.SetWicks(1))
        assertEquals(0.025f, h.state.blackness, 1e-3f)
        assertTrue(h.state.blackness >= 0f)
    }

    @Test
    fun `repeating same soot and wick is idempotent`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(25f))
        h.dispatch(InklampblackEvent.SetWicks(6))
        h.dispatch(InklampblackEvent.SetSoot(25f))
        h.dispatch(InklampblackEvent.SetWicks(6))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InklampblackMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.50f, h.state.blackness, 1e-3f)
    }

    @Test
    fun `set wicks before soot is rejected and stays empty`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetWicks(6))
        assertEquals(InklampblackStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklampblackMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan soot enters failed and later events are rejected`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(Float.NaN))
        assertEquals(InklampblackStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InklampblackEvent.SetWicks(6))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklampblackMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite soot enters failed`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(Float.POSITIVE_INFINITY))
        assertEquals(InklampblackStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(25f))
        h.dispatch(InklampblackEvent.SetWicks(6))
        h.dispatch(InklampblackEvent.Reset)
        assertEquals(InklampblackStage.Empty, h.stage)
        assertEquals(0f, h.state.blackness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(-1f))
        h.dispatch(InklampblackEvent.SetSoot(25f))
        assertEquals(InklampblackStage.Degraded, h.stage)
        assertEquals(25f, h.state.spec.sootGrams, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(-1f))
        h.dispatch(InklampblackEvent.SetSoot(-1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InklampblackStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names soot field`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(Float.NaN))
        assertTrue(h.reason!!.contains("烟炱"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InklampblackHost()
        h.dispatch(InklampblackEvent.SetSoot(Float.POSITIVE_INFINITY))
        h.dispatch(InklampblackEvent.Reset)
        assertEquals(InklampblackStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InklampblackMark.PLAIN, h.lastMark)
    }
}
