package io.legado.app.core.host.tocbadge

import io.legado.app.core.host.tocbadge.BadgeEvent
import io.legado.app.core.host.tocbadge.BadgeKind
import io.legado.app.core.host.tocbadge.BadgeMark
import io.legado.app.core.host.tocbadge.BadgeStage
import io.legado.app.core.host.tocbadge.BadgeVolume
import io.legado.app.core.host.tocbadge.TocBadgeHost
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 目录徽标单测：卷内章数 / 未读数 / 缓存状态 → 徽标种类与数字，边界与非法输入逐条断言。
 */
class TocBadgeHostTest {

    private fun host() = TocBadgeHost()

    @Test
    fun `unread volume gets unread badge carrying number`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(0, 10, 4, false))))
        assertEquals(BadgeStage.Ready, h.stage)
        assertEquals(BadgeKind.UNREAD, h.state.entries[0].kind)
        assertEquals(4, h.state.entries[0].number)
    }

    @Test
    fun `finished uncached volume gets done badge`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(1, 8, 0, false))))
        assertEquals(BadgeKind.DONE, h.state.entries[0].kind)
        assertEquals(0, h.state.entries[0].number)
    }

    @Test
    fun `finished cached volume gets cached badge`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(2, 8, 0, true))))
        assertEquals(BadgeKind.CACHED, h.state.entries[0].kind)
        assertEquals(0, h.state.entries[0].number)
    }

    @Test
    fun `empty volume gets none badge`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(3, 0, 0, false))))
        assertEquals(BadgeKind.NONE, h.state.entries[0].kind)
        assertEquals(0, h.state.entries[0].number)
    }

    @Test
    fun `negative unread clamps to zero and marks clamped`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(4, 5, -3, false))))
        assertEquals(0, h.state.entries[0].unreadChapters)
        assertEquals(BadgeKind.DONE, h.state.entries[0].kind)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(BadgeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `negative total chapters degrades`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(5, -1, 0, false))))
        assertEquals(BadgeStage.Degraded, h.stage)
        assertEquals(BadgeKind.NONE, h.state.entries[0].kind)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `refresh existing volume updates unread badge`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(0, 10, 4, false))))
        h.dispatch(BadgeEvent.RefreshVolume(0, 1, true))
        assertEquals(BadgeKind.UNREAD, h.state.entries[0].kind)
        assertEquals(1, h.state.entries[0].number)
        assertEquals(true, h.state.entries[0].cached)
    }

    @Test
    fun `refresh missing volume invalid`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(0, 10, 4, false))))
        h.dispatch(BadgeEvent.RefreshVolume(9, 1, false))
        assertEquals(BadgeMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `empty volume list settles empty`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(emptyList()))
        assertEquals(BadgeStage.Empty, h.stage)
        assertEquals(0, h.state.entries.size)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(BadgeEvent.DataMissing("badge offline", nowMs = 3L))
        assertEquals(BadgeStage.Failed, h.stage)
        assertEquals("badge offline", h.reason)
    }

    @Test
    fun `multiple volumes classify independently`() {
        val h = host()
        val raw = listOf(
            BadgeVolume(0, 10, 3, false),
            BadgeVolume(1, 8, 0, false),
            BadgeVolume(2, 8, 0, true),
        )
        h.dispatch(BadgeEvent.SetVolumes(raw))
        assertEquals(BadgeKind.UNREAD, h.state.entries[0].kind)
        assertEquals(BadgeKind.DONE, h.state.entries[1].kind)
        assertEquals(BadgeKind.CACHED, h.state.entries[2].kind)
    }

    @Test
    fun `refresh to zero switches badge to done`() {
        val h = host()
        h.dispatch(BadgeEvent.SetVolumes(listOf(BadgeVolume(0, 10, 3, false))))
        h.dispatch(BadgeEvent.RefreshVolume(0, 0, false))
        assertEquals(BadgeKind.DONE, h.state.entries[0].kind)
        assertEquals(0, h.state.entries[0].number)
    }
}
