package io.legado.app.core.host.readingcarrel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅书龛状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcarrelHostTest {

    @Test
    fun `fresh host starts empty with zero privacy and no disturbed`() {
        val h = ReadingcarrelHost()
        assertEquals(ReadingcarrelStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertFalse(h.state.disturbed)
        assertEquals(1, h.state.spec.niches)
        assertEquals(0f, h.state.spec.screenRatio, 1e-4f)
    }

    @Test
    fun `set niches seeds condition and lands ready`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        assertEquals(ReadingcarrelStage.Ready, h.stage)
        assertEquals(30, h.state.spec.niches)
    }

    @Test
    fun `standard niches and screen compute privacy without disturbed`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        // (60-30)/59×0.4 + 0.5×0.6 = 0.2034 + 0.3 = 0.5034，板率 0.5 不判互扰。
        assertEquals(0.5034f, h.state.privacy, 1e-3f)
        assertFalse(h.state.disturbed)
        assertEquals(ReadingcarrelStage.Ready, h.stage)
    }

    @Test
    fun `niches below one clamps to one and above sixty clamps to sixty`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(0))
        assertEquals(1, h.state.spec.niches)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcarrelEvent.SetNiches(70))
        assertEquals(60, h.state.spec.niches)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `screen below zero clamps to zero and above one clamps to one`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(-0.2f))
        assertEquals(0f, h.state.spec.screenRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingcarrelEvent.SetScreens(1.5f))
        assertEquals(1f, h.state.spec.screenRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low screen marks disturbed and degrades`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.2f))
        assertTrue(h.state.disturbed)
        assertEquals(1, h.stats.disturbedCount)
        assertEquals(ReadingcarrelMark.DISTURBED, h.lastMark)
        assertEquals(ReadingcarrelStage.Degraded, h.stage)
    }

    @Test
    fun `screen exactly quarter does not disturbed`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.25f))
        // 严格小于 0.25 才判互扰，临界值 0.25 不判。
        assertFalse(h.state.disturbed)
    }

    @Test
    fun `screen point two four nine disturbed`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.249f))
        assertTrue(h.state.disturbed)
    }

    @Test
    fun `niches event reads back disturbed without double counting`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.2f))
        h.dispatch(ReadingcarrelEvent.SetNiches(31))
        assertTrue(h.state.disturbed)
        assertEquals(1, h.stats.disturbedCount)
        assertEquals(ReadingcarrelMark.PLAIN, h.lastMark)
    }

    @Test
    fun `privacy reaches one at single niche and full screen`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(1))
        h.dispatch(ReadingcarrelEvent.SetScreens(1f))
        assertEquals(1f, h.state.privacy, 1e-4f)
        assertTrue(h.state.privacy <= 1f)
    }

    @Test
    fun `privacy stays zero at sixty niches and bare screen`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(60))
        h.dispatch(ReadingcarrelEvent.SetScreens(0f))
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertTrue(h.state.privacy >= 0f)
    }

    @Test
    fun `repeating same niches and screen is idempotent`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcarrelMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5034f, h.state.privacy, 1e-3f)
    }

    @Test
    fun `set screens before niches is rejected and stays empty`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        assertEquals(ReadingcarrelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcarrelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan screen enters failed and later events are rejected`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(Float.NaN))
        assertEquals(ReadingcarrelStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingcarrelEvent.SetNiches(31))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcarrelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite screen enters failed`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(Float.POSITIVE_INFINITY))
        assertEquals(ReadingcarrelStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        h.dispatch(ReadingcarrelEvent.Reset)
        assertEquals(ReadingcarrelStage.Empty, h.stage)
        assertEquals(0f, h.state.privacy, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(0))
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        assertEquals(ReadingcarrelStage.Degraded, h.stage)
        assertEquals(30, h.state.spec.niches)
    }

    @Test
    fun `clamped low screen still reads disturbed`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        // 原始 -0.2 夹回下限 0，0 < 0.25 仍判互扰；钳制与互扰两条判定独立。
        h.dispatch(ReadingcarrelEvent.SetScreens(-0.2f))
        assertEquals(0f, h.state.spec.screenRatio, 1e-4f)
        assertTrue(h.state.disturbed)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(0))
        h.dispatch(ReadingcarrelEvent.SetNiches(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingcarrelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `disturbed clears when screen raised`() {
        val h = ReadingcarrelHost()
        h.dispatch(ReadingcarrelEvent.SetNiches(30))
        h.dispatch(ReadingcarrelEvent.SetScreens(0.2f))
        assertTrue(h.state.disturbed)
        h.dispatch(ReadingcarrelEvent.SetScreens(0.5f))
        assertFalse(h.state.disturbed)
        assertEquals(1, h.stats.disturbedCount)
        assertEquals(0.5034f, h.state.privacy, 1e-3f)
        assertEquals(ReadingcarrelStage.Degraded, h.stage)
    }
}
