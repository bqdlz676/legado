package io.legado.app.core.host.readingdusk

import io.legado.app.core.host.readingdusk.ReadingduskEvent
import io.legado.app.core.host.readingdusk.ReadingduskHost
import io.legado.app.core.host.readingdusk.ReadingduskMark
import io.legado.app.core.host.readingdusk.ReadingduskStage
import io.legado.app.core.host.readingdusk.ReadingduskStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 黄昏状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingduskHostTest {

    @Test
    fun `fresh host starts empty with zero warmth`() {
        val h = ReadingduskHost()
        assertEquals(ReadingduskStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 0.0001f)
        assertFalse(h.state.ended)
    }

    @Test
    fun `set dusk before hour idle keeps warmth zero`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        assertEquals(ReadingduskStage.Ready, h.stage)
        assertEquals(0f, h.state.warmth, 0.0001f)
        assertEquals(1, h.stats.idleCount)
    }

    @Test
    fun `dusk above upper bound clamps to thirteen eighty`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1500))
        assertEquals(1380, h.state.spec.duskMinute)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingduskStage.Degraded, h.stage)
    }

    @Test
    fun `dusk below lower bound clamps to nine sixty`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(800))
        assertEquals(960, h.state.spec.duskMinute)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tick one hour before sunset stays idle`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1100))
        assertEquals(0f, h.state.warmth, 0.0001f)
        assertEquals(2, h.stats.idleCount)
    }

    @Test
    fun `tick half hour before sunset rises to mid warmth`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1170))
        assertEquals(0.275f, h.state.warmth, 0.0001f)
        assertFalse(h.state.ended)
    }

    @Test
    fun `tick at sunset reaches peak warmth`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1200))
        assertEquals(0.55f, h.state.warmth, 0.0001f)
    }

    @Test
    fun `tick half hour after sunset falls to mid warmth`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1220))
        assertEquals(0.325f, h.state.warmth, 0.0001f)
    }

    @Test
    fun `tick beyond forty minutes after sunset ends`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1241))
        assertTrue(h.state.ended)
        assertEquals(0.1f, h.state.warmth, 0.0001f)
        assertEquals(1, h.stats.endedCount)
        assertEquals(ReadingduskStage.Degraded, h.stage)
    }

    @Test
    fun `negative now minute wraps into day`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(-60))
        assertEquals(1380, h.state.spec.nowMinute)
        assertEquals(1, h.stats.wrappedCount)
        assertEquals(ReadingduskStage.Degraded, h.stage)
    }

    @Test
    fun `now minute over day wraps modulo`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1500))
        assertEquals(60, h.state.spec.nowMinute)
        assertEquals(1, h.stats.wrappedCount)
    }

    @Test
    fun `repeated same tick event is idempotent`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1170))
        val before = h.stats.successCount
        h.dispatch(ReadingduskEvent.Tick(1170))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingduskMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `repeated same dusk event is idempotent`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingduskMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Reset)
        assertEquals(ReadingduskStage.Empty, h.stage)
        assertEquals(0f, h.state.warmth, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1500))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingduskStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设日落 + 推进分钟各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1170))
        assertEquals(2, h.stats.successCount)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = ReadingduskHost()
        h.dispatch(ReadingduskEvent.SetDusk(1200))
        h.dispatch(ReadingduskEvent.Tick(1200))
        h.dispatch(ReadingduskEvent.Reset)
        assertEquals(3, h.stats.eventTotal)
    }
}
