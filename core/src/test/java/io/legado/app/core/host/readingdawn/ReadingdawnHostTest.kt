package io.legado.app.core.host.readingdawn

import io.legado.app.core.host.readingdawn.ReadingdawnEvent
import io.legado.app.core.host.readingdawn.ReadingdawnHost
import io.legado.app.core.host.readingdawn.ReadingdawnMark
import io.legado.app.core.host.readingdawn.ReadingdawnStage
import io.legado.app.core.host.readingdawn.ReadingdawnStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 晨读状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingdawnHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ReadingdawnHost()
        assertEquals(ReadingdawnStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.done)
    }

    @Test
    fun `set dawn yields ready with zero warmth`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        assertEquals(ReadingdawnStage.Ready, h.stage)
        assertEquals(0f, h.state.warmth, 1e-4f)
    }

    @Test
    fun `dawn below min and above max are clamped and degraded`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(200))
        assertEquals(240, h.state.spec.dawnMinute)
        h.dispatch(ReadingdawnEvent.SetDawn(700))
        assertEquals(660, h.state.spec.dawnMinute)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingdawnStage.Degraded, h.stage)
    }

    @Test
    fun `tick before dawn is rejected and stays empty`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.Tick(400))
        assertEquals(ReadingdawnStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingdawnMark.REJECTED, h.lastMark)
    }

    @Test
    fun `minute before dawn keeps warmth zero and counts preDawn`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(300))
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.done)
        assertEquals(1, h.stats.preDawnCount)
        assertEquals(ReadingdawnMark.PREDOWN, h.lastMark)
        assertEquals(ReadingdawnStage.Degraded, h.stage)
    }

    @Test
    fun `warmth peaks at sunrise`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(360))
        assertEquals(0.65f, h.state.warmth, 1e-4f)
        assertFalse(h.state.done)
    }

    @Test
    fun `warmth drops halfway after forty five minutes`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(405))
        assertEquals(0.325f, h.state.warmth, 1e-4f)
        assertFalse(h.state.done)
    }

    @Test
    fun `warmth reaches zero at ninety minutes without finishing`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(450))
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertFalse(h.state.done)
    }

    @Test
    fun `past ninety minutes marks finished with zero warmth`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(460))
        assertEquals(0f, h.state.warmth, 1e-4f)
        assertTrue(h.state.done)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(ReadingdawnMark.FINISHED, h.lastMark)
    }

    @Test
    fun `negative minute wraps to one thousand four hundred thirty nine`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(-1))
        assertEquals(1439, h.state.spec.nowMinute)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `minute over one thousand four hundred wraps by modulo`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(1500))
        assertEquals(60, h.state.spec.nowMinute)
        assertEquals(1, h.stats.wrappedCount)
        assertEquals(1, h.stats.preDawnCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(400))
        h.dispatch(ReadingdawnEvent.Reset)
        assertEquals(ReadingdawnStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(-1))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["wrappedCount"])
        assertEquals(1, snap["finishedCount"])
        val emptySnap = ReadingdawnStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设日出 + 推进分钟各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(405))
        assertEquals(2, h.stats.successCount)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingdawnHost()
        h.dispatch(ReadingdawnEvent.SetDawn(360))
        h.dispatch(ReadingdawnEvent.Tick(400))
        h.dispatch(ReadingdawnEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
