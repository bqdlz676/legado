package io.legado.app.core.host.shortcutblank

import io.legado.app.core.host.shortcutblank.BlankEvent
import io.legado.app.core.host.shortcutblank.BlankKind
import io.legado.app.core.host.shortcutblank.BlankMark
import io.legado.app.core.host.shortcutblank.BlankStage
import io.legado.app.core.host.shortcutblank.ShortcutblankHost
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态判定单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShortcutblankHostTest {

    private fun host() = ShortcutblankHost()

    @Test
    fun `initial snapshot is non-kind empty stage`() {
        val h = host()
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `zero custom bindings give no-custom blank copy`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(0, 0, 10L))
        assertEquals(BlankKind.NO_CUSTOM, h.state.kind)
        assertEquals("shortcut.blank.noCustom", h.state.copyKey)
        assertEquals("action.restoreDefaults", h.state.suggestion)
        assertEquals(BlankMark.EMPTY, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
    }

    @Test
    fun `all bindings conflict give all-conflict blank copy`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(3, 3, 10L))
        assertEquals(BlankKind.ALL_CONFLICT, h.state.kind)
        assertEquals("shortcut.blank.allConflict", h.state.copyKey)
        assertEquals("action.resolveConflictOrReset", h.state.suggestion)
        assertEquals(BlankMark.CONFLICT, h.lastMark)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.conflictCount)
    }

    @Test
    fun `partial conflict stays non blank ready`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(3, 1, 10L))
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    @Test
    fun `conflict count above custom count still all conflict`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(2, 3, 10L))
        assertEquals(BlankKind.ALL_CONFLICT, h.state.kind)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `negative custom count lands failed`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(-1, 0, 10L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative conflicted count lands failed`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(2, -1, 10L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative nowms lands failed`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(2, 1, -7L))
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset restores neutral snapshot`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(3, 3, 10L))
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(0, h.state.customCount)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `evaluate records custom and conflicted counts`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(5, 2, 10L))
        assertEquals(5, h.state.customCount)
        assertEquals(2, h.state.conflictedCount)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `second evaluate overwrites previous kind`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(0, 0, 10L))
        h.dispatch(BlankEvent.Evaluate(4, 4, 10L))
        assertEquals(BlankKind.ALL_CONFLICT, h.state.kind)
        assertEquals(BlankStage.Degraded, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(3, 1, 10L))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    // 主路径：1 个自定义、0 冲突为最小非空态，落 Ready，计数回读 1 / 0。
    @Test
    fun `single custom with no conflict stays ready`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(1, 0, 10L))
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(1, h.state.customCount)
        assertEquals(0, h.state.conflictedCount)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    // 边界：1 个自定义、1 冲突命中 ≥ 等号，归全部冲突，conflictCount=1。
    @Test
    fun `one conflict equal to one custom is all conflict`() {
        val h = host()
        h.dispatch(BlankEvent.Evaluate(1, 1, 10L))
        assertEquals(BlankKind.ALL_CONFLICT, h.state.kind)
        assertEquals(BlankStage.Degraded, h.stage)
        assertEquals(1, h.stats.conflictCount)
    }
}
