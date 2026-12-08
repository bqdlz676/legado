package io.legado.app.core.host.remindblank

import io.legado.app.core.host.remindblank.BlankAction
import io.legado.app.core.host.remindblank.BlankKind
import io.legado.app.core.host.remindblank.BlankMark
import io.legado.app.core.host.remindblank.RemindblankEvent
import io.legado.app.core.host.remindblank.RemindblankHost
import io.legado.app.core.host.remindblank.RemindblankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯内存状态，不读系统时钟、不触碰持久化。
 */
class RemindblankHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = RemindblankHost()
        assertEquals(RemindblankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(BlankAction.NONE, h.state.action)
    }

    @Test
    fun `permission missing goes to settings action`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, false, 0, 1_700_000_000_000L))
        assertEquals(BlankKind.PERMISSION_MISSING, h.state.kind)
        assertEquals(BlankAction.OPEN_SETTINGS, h.state.action)
        assertEquals("remind.blank.permission", h.state.copyKey)
        assertEquals(RemindblankStage.Degraded, h.stage)
        assertEquals(BlankMark.PERMISSION, h.lastMark)
        assertEquals(1, h.stats.permissionCount)
    }

    @Test
    fun `all read suggests next book`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, true, true, 0, 1_700_000_000_000L))
        assertEquals(BlankKind.ALL_READ, h.state.kind)
        assertEquals(BlankAction.RECOMMEND_BOOK, h.state.action)
        assertEquals("remind.blank.all_read", h.state.copyKey)
        assertEquals(RemindblankStage.Ready, h.stage)
    }

    @Test
    fun `no reminder browses shelf`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(true, false, true, 0, 1_700_000_000_000L))
        assertEquals(BlankKind.NO_REMINDER, h.state.kind)
        assertEquals(BlankAction.BROWSE_SHELF, h.state.action)
        assertEquals("remind.blank.no_reminder", h.state.copyKey)
    }

    @Test
    fun `all flags clear yields none kind and empty stage`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, true, 0, 1_700_000_000_000L))
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(BlankMark.EMPTY, h.lastMark)
        assertEquals(RemindblankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `all read flag contradicts unread count and is dropped invalid`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, true, true, 3, 1_700_000_000_000L))
        assertEquals(1, h.stats.invalidCount)
        // allRead 与未读 3 矛盾，已读标记作废；noReminder=false、权限已授，裁决落 NONE。
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(RemindblankStage.Degraded, h.stage)
    }

    @Test
    fun `negative unread clamps to zero and invalid`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, true, -4, 1_700_000_000_000L))
        assertEquals(0, h.state.unread)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `permission missing outranks all read`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, true, false, 0, 1_700_000_000_000L))
        assertEquals(BlankKind.PERMISSION_MISSING, h.state.kind)
        assertEquals(BlankAction.OPEN_SETTINGS, h.state.action)
    }

    @Test
    fun `all read outranks no reminder`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(true, true, true, 0, 1_700_000_000_000L))
        assertEquals(BlankKind.ALL_READ, h.state.kind)
        assertEquals(BlankAction.RECOMMEND_BOOK, h.state.action)
    }

    @Test
    fun `unread over cap is clamped`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, true, 5_000, 1_700_000_000_000L))
        assertEquals(999, h.state.unread)
    }

    @Test
    fun `reset restores empty defaults`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(true, false, true, 2, 1_700_000_000_000L))
        h.dispatch(RemindblankEvent.Reset)
        assertEquals(RemindblankStage.Empty, h.stage)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded after invalid is not downgraded by later plain`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, true, true, 3, 1_700_000_000_000L))
        h.dispatch(RemindblankEvent.Assess(false, false, true, 0, 1_700_000_000_000L))
        assertEquals(RemindblankStage.Degraded, h.stage)
    }

    @Test
    fun `detail string carries unread`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, true, 7, 1_700_000_000_000L))
        assertEquals("unread=7", h.state.detail)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, true, 1, 1_700_000_000_000L))
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["permissionCount"])
    }

    @Test
    fun `zero unread stays valid at lower bound`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, true, 0, 1_700_000_000_000L))
        assertEquals(0, h.state.unread)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `unread equal to cap keeps value without clamp`() {
        val h = RemindblankHost()
        h.dispatch(RemindblankEvent.Assess(false, false, true, 999, 1_700_000_000_000L))
        assertEquals(999, h.state.unread)
        assertEquals(0, h.stats.invalidCount)
    }
}
