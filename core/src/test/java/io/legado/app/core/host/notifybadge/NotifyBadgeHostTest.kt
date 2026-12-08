package io.legado.app.core.host.notifybadge

import io.legado.app.core.host.notifybadge.BadgeKind
import io.legado.app.core.host.notifybadge.NotifyBadgeEvent
import io.legado.app.core.host.notifybadge.NotifyBadgeHost
import io.legado.app.core.host.notifybadge.NotifyBadgeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知角标状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯内存状态，不读系统时钟、不触碰持久化。
 */
class NotifyBadgeHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = NotifyBadgeHost()
        assertEquals(NotifyBadgeStage.Empty, h.stage)
        assertEquals(BadgeKind.NONE, h.state.kind)
        assertEquals(0, h.state.count)
        assertFalse(h.state.visible)
    }

    @Test
    fun `set count in range keeps plain and ready`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetCount(12))
        assertEquals(NotifyBadgeStage.Ready, h.stage)
        assertEquals(12, h.state.count)
    }

    @Test
    fun `count over cap is clamped and shows ninety nine plus`() {
        val h = NotifyBadgeHost()
        // 漏驱动前置事件：先置 COUNT 形态，否则 kind 保持 NONE，COUNT 超上限出「99+」的文案分支不可达（NotifyBadgeModel.kt L49-55）。
        h.dispatch(NotifyBadgeEvent.SetKind(BadgeKind.COUNT))
        h.dispatch(NotifyBadgeEvent.SetCount(120))
        assertEquals(99, h.state.count)
        assertEquals(1, h.stats.cappedCount)
        assertEquals("99+", h.state.label)
        assertEquals(NotifyBadgeStage.Degraded, h.stage)
    }

    @Test
    fun `negative count falls back to zero and invalid`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetCount(-7))
        assertEquals(0, h.state.count)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `count zero with count kind auto falls back to none`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetCount(5))
        h.dispatch(NotifyBadgeEvent.SetKind(BadgeKind.COUNT))
        h.dispatch(NotifyBadgeEvent.SetCount(0))
        assertEquals(BadgeKind.NONE, h.state.kind)
        assertEquals(1, h.stats.autoNoneCount)
    }

    @Test
    fun `unknown kind null falls back to none and invalid`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetKind(null))
        assertEquals(BadgeKind.NONE, h.state.kind)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `clear resets count and kind but keeps visible`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetVisible(true))
        h.dispatch(NotifyBadgeEvent.SetCount(8))
        h.dispatch(NotifyBadgeEvent.Clear)
        assertEquals(0, h.state.count)
        assertEquals(BadgeKind.NONE, h.state.kind)
        assertTrue(h.state.visible)
    }

    @Test
    fun `hidden badge still updates state without rejection`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetVisible(false))
        h.dispatch(NotifyBadgeEvent.SetCount(6))
        h.dispatch(NotifyBadgeEvent.SetKind(BadgeKind.DOT))
        assertEquals(6, h.state.count)
        assertEquals(BadgeKind.DOT, h.state.kind)
        assertEquals(0, h.stats.rejectedCount)
        assertFalse(h.state.visible)
    }

    @Test
    fun `set kind dot keeps dot label`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetKind(BadgeKind.DOT))
        assertEquals(BadgeKind.DOT, h.state.kind)
        assertEquals("•", h.state.label)
    }

    @Test
    fun `reset restores empty defaults`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetCount(30))
        h.dispatch(NotifyBadgeEvent.SetVisible(true))
        h.dispatch(NotifyBadgeEvent.Reset)
        assertEquals(NotifyBadgeStage.Empty, h.stage)
        assertEquals(0, h.state.count)
        assertEquals(BadgeKind.NONE, h.state.kind)
        assertFalse(h.state.visible)
    }

    @Test
    fun `degraded after capped then ready is not downgraded`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetCount(200))
        h.dispatch(NotifyBadgeEvent.SetCount(3))
        assertEquals(NotifyBadgeStage.Degraded, h.stage)
    }

    @Test
    fun `visible toggle flips flag`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetVisible(true))
        assertTrue(h.state.visible)
        h.dispatch(NotifyBadgeEvent.SetVisible(false))
        assertFalse(h.state.visible)
    }

    @Test
    fun `new kind shows new label`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetKind(BadgeKind.NEW))
        assertEquals("NEW", h.state.label)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = NotifyBadgeHost()
        h.dispatch(NotifyBadgeEvent.SetCount(4))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["cappedCount"])
        assertEquals(0, snap["autoNoneCount"])
    }
}
