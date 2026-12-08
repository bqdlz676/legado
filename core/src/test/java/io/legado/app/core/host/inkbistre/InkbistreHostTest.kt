package io.legado.app.core.host.inkbistre

import io.legado.app.core.host.inkbistre.InkbistreEvent
import io.legado.app.core.host.inkbistre.InkbistreHost
import io.legado.app.core.host.inkbistre.InkbistreMark
import io.legado.app.core.host.inkbistre.InkbistreStage
import io.legado.app.core.host.inkbistre.InkbistreStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 焦茶墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkbistreHostTest {

    @Test
    fun `fresh host starts empty with zero mellowness and no bitterness`() {
        val h = InkbistreHost()
        assertEquals(InkbistreStage.Empty, h.stage)
        assertEquals(0f, h.state.mellowness, 1e-4f)
        assertFalse(h.state.bitter)
    }

    @Test
    fun `set liquor seeds condition and leaves host non empty`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        assertTrue(h.stage != InkbistreStage.Empty)
        assertEquals(0.6f, h.state.spec.teaLiquorRatio, 1e-4f)
    }

    @Test
    fun `rich liquor at gentle heat reaches full mellowness without bitterness`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(1f))
        h.dispatch(InkbistreEvent.SetTemp(120f))
        // 1×0.5 + (1−0)×0.5 = 0.5 + 0.5 = 1.0，不判焦苦。
        assertEquals(1f, h.state.mellowness, 1e-4f)
        assertFalse(h.state.bitter)
        assertEquals(InkbistreStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `over roasted tea is flagged bitter`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.3f))
        h.dispatch(InkbistreEvent.SetTemp(200f))
        // 0.3×0.5 + (1−0.4)×0.5 = 0.15 + 0.3 = 0.45；200 > 180 判焦苦。
        assertEquals(0.45f, h.state.mellowness, 1e-3f)
        assertTrue(h.state.bitter)
        assertEquals(1, h.stats.bitterCount)
        assertEquals(InkbistreMark.BITTER, h.lastMark)
        assertEquals(InkbistreStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly one eighty does not go bitter`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.5f))
        h.dispatch(InkbistreEvent.SetTemp(180f))
        // 闸门严格大于，等号不成立。
        assertFalse(h.state.bitter)
        assertEquals(0.6f, h.state.mellowness, 1e-3f)
    }

    @Test
    fun `temp just above gate is bitter`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.5f))
        h.dispatch(InkbistreEvent.SetTemp(181f))
        assertTrue(h.state.bitter)
    }

    @Test
    fun `liquor below zero clamps to zero and counts clamped`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(-0.2f))
        assertEquals(0f, h.state.spec.teaLiquorRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbistreMark.CLAMPED, h.lastMark)
        assertEquals(InkbistreStage.Degraded, h.stage)
    }

    @Test
    fun `liquor above one clamps to one`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(1.4f))
        assertEquals(1f, h.state.spec.teaLiquorRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `temp below sixty clamps to sixty`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        h.dispatch(InkbistreEvent.SetTemp(30f))
        assertEquals(60f, h.state.spec.roastTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkbistreMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `temp above two hundred clamps to two hundred`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        h.dispatch(InkbistreEvent.SetTemp(250f))
        assertEquals(200f, h.state.spec.roastTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same liquor and temp is idempotent`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        h.dispatch(InkbistreEvent.SetTemp(120f))
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        h.dispatch(InkbistreEvent.SetTemp(120f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkbistreMark.IDEMPOTENT, h.lastMark)
        // 0.6×0.5 + (1−0)×0.5 = 0.3 + 0.5 = 0.8。
        assertEquals(0.8f, h.state.mellowness, 1e-3f)
    }

    @Test
    fun `temp before liquor is rejected and stays empty`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetTemp(120f))
        assertEquals(InkbistreStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbistreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite liquor enters failed and later events are rejected`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        h.dispatch(InkbistreEvent.SetLiquor(Float.NaN))
        assertEquals(InkbistreStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkbistreEvent.SetLiquor(0.8f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbistreMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite temp enters failed`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetTemp(Float.POSITIVE_INFINITY))
        assertEquals(InkbistreStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(1f))
        h.dispatch(InkbistreEvent.SetTemp(120f))
        h.dispatch(InkbistreEvent.Reset)
        assertEquals(InkbistreStage.Empty, h.stage)
        assertEquals(0f, h.state.mellowness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(-0.2f))
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        assertEquals(InkbistreStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(-0.2f))
        h.dispatch(InkbistreEvent.SetTemp(120f))
        h.dispatch(InkbistreEvent.SetTemp(120f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkbistreStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names liquor field`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        h.dispatch(InkbistreEvent.SetLiquor(Float.NaN))
        assertTrue(h.reason!!.contains("茶汤"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkbistreHost()
        h.dispatch(InkbistreEvent.SetLiquor(0.6f))
        h.dispatch(InkbistreEvent.SetLiquor(Float.POSITIVE_INFINITY))
        h.dispatch(InkbistreEvent.Reset)
        assertEquals(InkbistreStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkbistreMark.PLAIN, h.lastMark)
    }
}
