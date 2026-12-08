package io.legado.app.core.host.inkburntumber

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 焦赭墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkburntumberHostTest {

    @Test
    fun `fresh host starts empty with zero warmth and no blackening`() {
        val h = InkburntumberHost()
        assertEquals(InkburntumberStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.blackened)
    }

    @Test
    fun `set temp seeds condition and lands ready`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        assertEquals(InkburntumberStage.Ready, h.stage)
        assertEquals(300f, h.state.spec.calcineTempC, 1e-4f)
    }

    @Test
    fun `standard temp and sweet iron compute warmth without blackening`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        // 300/600×0.5 + (1−0)×0.5 = 0.25 + 0.5 = 0.75，不判发黑。
        assertEquals(0.75f, h.state.warmth, 1e-4f)
        assertFalse(h.state.blackened)
        assertEquals(InkburntumberStage.Ready, h.stage)
        assertEquals(InkburntumberMark.PLAIN, h.lastMark)
    }

    @Test
    fun `temp below one twenty clamps to one twenty and counts clamped`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(60f))
        assertEquals(120f, h.state.spec.calcineTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkburntumberMark.CLAMPED, h.lastMark)
        assertEquals(InkburntumberStage.Degraded, h.stage)
    }

    @Test
    fun `temp above six hundred clamps to six hundred`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(900f))
        assertEquals(600f, h.state.spec.calcineTempC, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `negative iron clamps to zero and iron above one clamps to one`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(-0.3f))
        assertEquals(0f, h.state.spec.ironOxideRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkburntumberEvent.SetIron(1.4f))
        assertEquals(1f, h.state.spec.ironOxideRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `temp above five twenty marks blackened and degrades`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(560f))
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        assertTrue(h.state.blackened)
        // SetTemp、SetIron 两次收口均按 blackened=true 各 +1（Host.kt:146、:191）→ 2
        assertEquals(2, h.stats.blackenedCount)
        assertEquals(InkburntumberMark.BLACKENED, h.lastMark)
        assertEquals(InkburntumberStage.Degraded, h.stage)
    }

    @Test
    fun `temp exactly five twenty does not blacken`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(520f))
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        assertFalse(h.state.blackened)
        assertEquals(InkburntumberMark.PLAIN, h.lastMark)
    }

    @Test
    fun `max temp and sweet iron yield full warmth`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(600f))
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        assertEquals(1f, h.state.warmth, 1e-4f)
        assertFalse(h.state.blackened)
    }

    @Test
    fun `repeating same temp and iron is idempotent`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkburntumberMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.75f, h.state.warmth, 1e-4f)
    }

    @Test
    fun `set iron before temp is rejected and stays empty`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        assertEquals(InkburntumberStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkburntumberMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite iron enters failed and later events are rejected`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(Float.POSITIVE_INFINITY))
        assertEquals(InkburntumberStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkburntumberEvent.SetTemp(360f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkburntumberMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(0.4f))
        h.dispatch(InkburntumberEvent.Reset)
        assertEquals(InkburntumberStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(60f))
        h.dispatch(InkburntumberEvent.SetTemp(60f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkburntumberStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `iron far from sweet point lowers warmth`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(0.9f))
        // 铁氧比 0.9 距甜点位 0.4 为 0.5，铁氧折算 = 0.5；总暖褐 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.warmth, 1e-4f)
        assertFalse(h.state.blackened)
    }

    @Test
    fun `failed reason names iron field`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(300f))
        h.dispatch(InkburntumberEvent.SetIron(Float.NaN))
        assertTrue(h.reason!!.contains("铁氧比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkburntumberHost()
        h.dispatch(InkburntumberEvent.SetTemp(Float.POSITIVE_INFINITY))
        h.dispatch(InkburntumberEvent.Reset)
        assertEquals(InkburntumberStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkburntumberMark.PLAIN, h.lastMark)
    }
}
