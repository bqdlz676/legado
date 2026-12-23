package io.legado.app.core.host.bookdetail.action

import io.legado.app.core.host.bookdetail.model.BookFlags
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 动作可用性、分组上限与留痕单测：逐动作对原因码，主动作数量与顺序收口核验。
 */
class ActionEnableTest {

    private val enable = ActionEnable()
    private val order = ActionOrder()

    private fun flags(
        inShelf: Boolean = false,
        hasUpdate: Boolean = false,
        finished: Boolean = false,
        localCached: Boolean = false,
    ) = BookFlags(inShelf, hasUpdate, finished, localCached)

    private fun action(actions: List<DetailAction>, kind: ActionKind) =
        actions.first { it.kind == kind }

    @Test
    fun `not in shelf enables add and disables remove`() {
        val actions = enable.evaluate(flags(), ActionProgress(hasProgress = false))
        assertTrue(action(actions, ActionKind.ADD_TO_SHELF).enabled)
        val remove = action(actions, ActionKind.REMOVE_FROM_SHELF)
        assertFalse(remove.enabled)
        assertEquals(ReasonCode.NOT_IN_SHELF, remove.reason)
    }

    @Test
    fun `in shelf disables add and enables remove`() {
        val actions = enable.evaluate(flags(inShelf = true), ActionProgress(hasProgress = false))
        val add = action(actions, ActionKind.ADD_TO_SHELF)
        assertFalse(add.enabled)
        assertEquals(ReasonCode.ALREADY_IN_SHELF, add.reason)
        assertTrue(action(actions, ActionKind.REMOVE_FROM_SHELF).enabled)
    }

    @Test
    fun `no progress disables continue and keeps start`() {
        val actions = enable.evaluate(flags(), ActionProgress(hasProgress = false))
        val continueRead = action(actions, ActionKind.CONTINUE_READ)
        assertFalse(continueRead.enabled)
        assertEquals(ReasonCode.NO_PROGRESS, continueRead.reason)
        assertTrue(action(actions, ActionKind.START_READ).enabled)
    }

    @Test
    fun `existing progress enables continue and disables start`() {
        val actions = enable.evaluate(flags(), ActionProgress(hasProgress = true))
        assertTrue(action(actions, ActionKind.CONTINUE_READ).enabled)
        val start = action(actions, ActionKind.START_READ)
        assertFalse(start.enabled)
        assertEquals(ReasonCode.PROGRESS_EXISTS, start.reason)
    }

    @Test
    fun `finished book disables both read actions`() {
        val actions = enable.evaluate(flags(finished = true), ActionProgress(hasProgress = true))
        val continueRead = action(actions, ActionKind.CONTINUE_READ)
        val start = action(actions, ActionKind.START_READ)
        assertFalse(continueRead.enabled)
        assertEquals(ReasonCode.ALREADY_FINISHED, continueRead.reason)
        assertFalse(start.enabled)
        assertEquals(ReasonCode.ALREADY_FINISHED, start.reason)
    }

    @Test
    fun `local cached book disables switch source`() {
        val actions = enable.evaluate(flags(localCached = true), ActionProgress(hasProgress = false))
        val switch = action(actions, ActionKind.SWITCH_SOURCE)
        assertFalse(switch.enabled)
        assertEquals(ReasonCode.LOCAL_ONLY, switch.reason)
    }

    @Test
    fun `remote book enables switch source`() {
        val actions = enable.evaluate(flags(), ActionProgress(hasProgress = false))
        val switch = action(actions, ActionKind.SWITCH_SOURCE)
        assertTrue(switch.enabled)
        assertNull(switch.reason)
    }

    @Test
    fun `delete enabled in shelf but disabled for stray remote book`() {
        val inShelf = enable.evaluate(flags(inShelf = true), ActionProgress(hasProgress = false))
        assertTrue(action(inShelf, ActionKind.DELETE).enabled)
        val stray = enable.evaluate(flags(), ActionProgress(hasProgress = false))
        val delete = action(stray, ActionKind.DELETE)
        assertFalse(delete.enabled)
        assertEquals(ReasonCode.NOT_IN_SHELF, delete.reason)
    }

    @Test
    fun `primary group capped at three and ranked continue start add`() {
        val fabricated = listOf(
            DetailAction(ActionKind.ADD_TO_SHELF, true, null),
            DetailAction(ActionKind.CONTINUE_READ, true, null),
            DetailAction(ActionKind.START_READ, true, null),
            DetailAction(ActionKind.REMOVE_FROM_SHELF, true, null),
        )
        val groups = order.group(fabricated)
        assertEquals(ActionOrder.MAX_PRIMARY, groups.primary.size)
        assertEquals(ActionKind.CONTINUE_READ, groups.primary[0].kind)
        assertEquals(ActionKind.START_READ, groups.primary[1].kind)
        assertEquals(ActionKind.ADD_TO_SHELF, groups.primary[2].kind)
        assertEquals(ActionKind.REMOVE_FROM_SHELF, groups.secondary.first().kind)
    }

    @Test
    fun `disabled action never enters primary group`() {
        val fabricated = listOf(
            DetailAction(ActionKind.ADD_TO_SHELF, false, ReasonCode.ALREADY_IN_SHELF),
            DetailAction(ActionKind.CONTINUE_READ, true, null),
        )
        val groups = order.group(fabricated)
        assertTrue(groups.primary.all { it.enabled })
        assertEquals(ActionKind.CONTINUE_READ, groups.primary.first().kind)
        assertEquals(ActionKind.ADD_TO_SHELF, groups.secondary.first().kind)
    }

    @Test
    fun `trace records kind timestamp enabled and reason`() {
        val recorder = ActionRecorder()
        val action = DetailAction(ActionKind.SWITCH_SOURCE, false, ReasonCode.LOCAL_ONLY)
        val trace = recorder.record(action, 1767705600000L)
        assertEquals(ActionKind.SWITCH_SOURCE, trace.kind)
        assertEquals(1767705600000L, trace.atMs)
        assertFalse(trace.enabled)
        assertEquals(ReasonCode.LOCAL_ONLY, trace.reason)
    }

    @Test
    fun `trace snapshot is an immutable copy`() {
        val recorder = ActionRecorder()
        recorder.record(DetailAction(ActionKind.DELETE, true, null), 1L)
        val snapshot = recorder.snapshot()
        recorder.clear()
        assertEquals(1, snapshot.size)
        assertEquals(ActionKind.DELETE, snapshot.first().kind)
    }
}
