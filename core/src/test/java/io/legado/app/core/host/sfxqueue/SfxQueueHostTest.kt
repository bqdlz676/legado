package io.legado.app.core.host.sfxqueue

import io.legado.app.core.host.sfxqueue.SfxEvent
import io.legado.app.core.host.sfxqueue.SfxKind
import io.legado.app.core.host.sfxqueue.SfxMark
import io.legado.app.core.host.sfxqueue.SfxStage
import io.legado.app.core.host.sfxqueue.SfxQueueHost
import io.legado.app.core.host.sfxqueue.SfxQueueStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 音效队列状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class SfxQueueHostTest {

    private fun enqueue(host: SfxQueueHost, kind: SfxKind, atMs: Long) {
        host.dispatch(SfxEvent.Enqueue(kind, atMs))
    }

    @Test
    fun `priority table high mid and rest`() {
        val high = listOf(SfxKind.CONFIRM, SfxKind.ERROR, SfxKind.SUCCESS)
        val mid = listOf(
            SfxKind.PAGE_TURN,
            SfxKind.BUBBLE_POP,
            SfxKind.OPEN_BOOK,
            SfxKind.CLOSE_BOOK,
        )
        high.forEach { kind ->
            val h = SfxQueueHost()
            enqueue(h, kind, 0L)
            assertEquals(2, h.state.playing!!.priority)
        }
        mid.forEach { kind ->
            val h = SfxQueueHost()
            enqueue(h, kind, 0L)
            assertEquals(1, h.state.playing!!.priority)
        }
        val rest = listOf(SfxKind.MAP_PIN, SfxKind.SLIDE, SfxKind.TAP, SfxKind.CANCEL, SfxKind.FINALE)
        rest.forEach { kind ->
            val h = SfxQueueHost()
            enqueue(h, kind, 0L)
            assertEquals(0, h.state.playing!!.priority)
        }
    }

    @Test
    fun `queue cap three evicts lowest tier`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.CANCEL, 0L) // 0，在播
        enqueue(h, SfxKind.MAP_PIN, 10L) // 0，队一
        enqueue(h, SfxKind.SLIDE, 20L) // 0，队二
        enqueue(h, SfxKind.PAGE_TURN, 30L) // 1，队三
        enqueue(h, SfxKind.OPEN_BOOK, 40L) // 1，超限逐出最低档
        assertEquals(3, h.state.queue.size)
        assertEquals(1, h.stats.droppedCount)
        // 被逐的是最低档里最旧的 MAP_PIN；PAGE_TURN / OPEN_BOOK 同档保留。
        assertTrue(h.state.queue.none { it.kind == SfxKind.MAP_PIN })
        assertTrue(h.state.queue.any { it.kind == SfxKind.SLIDE })
        assertTrue(h.state.queue.any { it.kind == SfxKind.PAGE_TURN })
    }

    @Test
    fun `same tier evicts oldest by atMs`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.CANCEL, 0L) // 在播
        enqueue(h, SfxKind.MAP_PIN, 10L)
        enqueue(h, SfxKind.SLIDE, 20L)
        enqueue(h, SfxKind.FINALE, 30L)
        enqueue(h, SfxKind.TAP, 40L)
        assertEquals(1, h.stats.droppedCount)
        // 同档 0：最旧的 MAP_PIN(10) 被逐，SLIDE(20) 保留。
        assertNull(h.state.queue.firstOrNull { it.kind == SfxKind.MAP_PIN })
        assertEquals(20L, h.state.queue.first { it.kind == SfxKind.SLIDE }.atMs)
    }

    @Test
    fun `throttle keeps first and ignores later atMs`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.TAP, 100L)
        enqueue(h, SfxKind.TAP, 150L) // 50ms 内，节流
        assertEquals(1, h.stats.throttledCount)
        assertEquals(SfxMark.THROTTLED, h.lastMark)
        assertEquals(100L, h.state.playing!!.atMs)
        assertTrue(h.state.queue.isEmpty())
    }

    @Test
    fun `throttle boundary at 120 keeps both`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.TAP, 100L)
        enqueue(h, SfxKind.TAP, 220L) // 差值恰好 120，不在窗口内
        assertEquals(0, h.stats.throttledCount)
        assertEquals(1, h.state.queue.size)
        assertEquals(220L, h.state.queue.first().atMs)
    }

    @Test
    fun `muted suppresses enqueue and unmuted resumes`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.TAP, 0L)
        h.dispatch(SfxEvent.SetMuted(true))
        enqueue(h, SfxKind.CONFIRM, 10L)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SfxMark.SUPPRESSED, h.lastMark)
        assertTrue(h.state.queue.isEmpty())
        assertEquals(SfxKind.TAP, h.state.playing!!.kind)
        h.dispatch(SfxEvent.SetMuted(false))
        enqueue(h, SfxKind.CONFIRM, 20L)
        assertEquals(SfxKind.CONFIRM, h.state.queue.first().kind)
    }

    @Test
    fun `higher priority jumps to queue head`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.CANCEL, 0L) // 0，在播
        enqueue(h, SfxKind.MAP_PIN, 10L) // 0，队一
        enqueue(h, SfxKind.CONFIRM, 20L) // 2，高于队首与在播
        assertEquals(SfxKind.CONFIRM, h.state.queue.first().kind)
    }

    @Test
    fun `equal priority does not interrupt playing`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.CONFIRM, 0L) // 2，在播
        enqueue(h, SfxKind.SUCCESS, 10L) // 2，同级，不得打断
        assertEquals(SfxKind.CONFIRM, h.state.playing!!.kind)
        assertEquals(SfxKind.SUCCESS, h.state.queue.first().kind)
    }

    @Test
    fun `tick clips at per kind cap then plays next`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.PAGE_TURN, 0L) // 上限 220ms
        enqueue(h, SfxKind.TAP, 10L)
        h.dispatch(SfxEvent.Tick(219L))
        assertEquals(SfxKind.PAGE_TURN, h.state.playing!!.kind)
        h.dispatch(SfxEvent.Tick(220L))
        assertEquals(1, h.stats.clippedCount)
        assertEquals(SfxMark.CLIPPED, h.lastMark)
        assertEquals(SfxKind.TAP, h.state.playing!!.kind)
    }

    @Test
    fun `duration table bubble tap and default`() {
        val bubble = SfxQueueHost()
        enqueue(bubble, SfxKind.BUBBLE_POP, 0L)
        bubble.dispatch(SfxEvent.Tick(179L))
        assertEquals(SfxKind.BUBBLE_POP, bubble.state.playing!!.kind)
        bubble.dispatch(SfxEvent.Tick(180L))
        assertEquals(1, bubble.stats.clippedCount)

        val tap = SfxQueueHost()
        enqueue(tap, SfxKind.TAP, 0L)
        tap.dispatch(SfxEvent.Tick(89L))
        assertEquals(SfxKind.TAP, tap.state.playing!!.kind)
        tap.dispatch(SfxEvent.Tick(90L))
        assertEquals(1, tap.stats.clippedCount)

        val rest = SfxQueueHost()
        enqueue(rest, SfxKind.FINALE, 0L)
        rest.dispatch(SfxEvent.Tick(299L))
        assertEquals(SfxKind.FINALE, rest.state.playing!!.kind)
        rest.dispatch(SfxEvent.Tick(300L))
        assertEquals(1, rest.stats.clippedCount)
    }

    @Test
    fun `unknown kind degrades and leaves state unchanged`() {
        val h = SfxQueueHost()
        h.dispatch(SfxEvent.Enqueue(null, 5L))
        assertEquals(1, h.stats.unknownCount)
        assertEquals(SfxStage.Degraded, h.stage)
        assertEquals(SfxMark.UNKNOWN, h.lastMark)
        assertTrue(h.state.queue.isEmpty())
        assertNull(h.state.playing)
    }

    @Test
    fun `empty before first enqueue and ready after`() {
        val h = SfxQueueHost()
        assertEquals(SfxStage.Empty, h.stage)
        enqueue(h, SfxKind.TAP, 0L)
        assertEquals(SfxStage.Ready, h.stage)
    }

    @Test
    fun `data missing fails with reason`() {
        val h = SfxQueueHost()
        h.dispatch(SfxEvent.DataMissing("音效清单丢失"))
        assertEquals(SfxStage.Failed, h.stage)
        assertEquals("音效清单丢失", h.reason)
    }

    @Test
    fun `reset clears queue and playing`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.TAP, 0L)
        enqueue(h, SfxKind.CONFIRM, 10L)
        h.dispatch(SfxEvent.Reset)
        assertTrue(h.state.queue.isEmpty())
        assertNull(h.state.playing)
        assertEquals(SfxStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = SfxQueueHost()
        enqueue(h, SfxKind.TAP, 0L)
        enqueue(h, SfxKind.TAP, 30L)
        h.dispatch(SfxEvent.SetMuted(true))
        enqueue(h, SfxKind.CONFIRM, 40L)
        val snap = h.stats.snapshot()
        assertEquals(4, snap["eventTotal"])
        assertEquals(1, snap["throttledCount"])
        assertEquals(1, snap["rejectedCount"])
        val empty = SfxQueueStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
