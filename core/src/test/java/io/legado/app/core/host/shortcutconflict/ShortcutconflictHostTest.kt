package io.legado.app.core.host.shortcutconflict

import io.legado.app.core.host.shortcutconflict.ConflictEvent
import io.legado.app.core.host.shortcutconflict.ConflictMark
import io.legado.app.core.host.shortcutconflict.ConflictStage
import io.legado.app.core.host.shortcutconflict.ShortcutconflictHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冲突检测单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShortcutconflictHostTest {

    private fun host() = ShortcutconflictHost()

    @Test
    fun `initial snapshot has no bindings and no pairs`() {
        val h = host()
        assertEquals(0, h.state.bindingCount)
        assertEquals(0, h.state.pairCount)
        assertEquals("", h.state.suggestUnbind)
        assertEquals(ConflictStage.Empty, h.stage)
    }

    @Test
    fun `two bindings sharing code produce one conflict pair`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 100))
        h.dispatch(ConflictEvent.AddBinding("actB", 100))
        assertEquals(1, h.state.pairCount)
        assertEquals("actB", h.state.suggestUnbind)
        assertEquals("actA", h.state.pairs[0].firstAction)
        assertEquals("actB", h.state.pairs[0].secondAction)
        assertEquals(ConflictStage.Degraded, h.stage)
    }

    @Test
    fun `distinct codes evaluate clear and ready`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 100))
        h.dispatch(ConflictEvent.AddBinding("actB", 200))
        h.dispatch(ConflictEvent.Evaluate(10L))
        assertEquals(0, h.state.pairCount)
        assertEquals(ConflictMark.CLEAR, h.lastMark)
        assertEquals(ConflictStage.Ready, h.stage)
        assertEquals(1, h.stats.clearCount)
    }

    @Test
    fun `three bindings sharing code yield two adjacent pairs`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 300))
        h.dispatch(ConflictEvent.AddBinding("actB", 300))
        h.dispatch(ConflictEvent.AddBinding("actC", 300))
        assertEquals(2, h.state.pairCount)
        assertEquals("actC", h.state.suggestUnbind)
        assertEquals("actB", h.state.pairs[1].firstAction)
        assertEquals("actC", h.state.pairs[1].secondAction)
    }

    @Test
    fun `removing one side resolves conflict`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 400))
        h.dispatch(ConflictEvent.AddBinding("actB", 400))
        h.dispatch(ConflictEvent.RemoveBinding("actB"))
        assertEquals(0, h.state.pairCount)
        assertEquals(ConflictStage.Ready, h.stage)
    }

    @Test
    fun `remove missing action is rejected`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 500))
        h.dispatch(ConflictEvent.RemoveBinding("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ConflictMark.REJECTED, h.lastMark)
    }

    @Test
    fun `add with negative code lands failed`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", -1))
        assertEquals(ConflictStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `add with blank action id lands failed`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("  ", 600))
        assertEquals(ConflictStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `evaluate with negative nowms lands failed`() {
        val h = host()
        h.dispatch(ConflictEvent.Evaluate(-4L))
        assertEquals(ConflictStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `conflicting evaluate accumulates conflict count by pair count`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 700))
        h.dispatch(ConflictEvent.AddBinding("actB", 700))
        h.dispatch(ConflictEvent.AddBinding("actC", 700))
        h.dispatch(ConflictEvent.Evaluate(10L))
        assertEquals(2, h.stats.conflictCount)
        assertEquals(ConflictMark.CONFLICT, h.lastMark)
    }

    @Test
    fun `re adding same action replaces its code`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 800))
        h.dispatch(ConflictEvent.AddBinding("actB", 800))
        h.dispatch(ConflictEvent.AddBinding("actA", 900))
        assertEquals(0, h.state.pairCount)
        assertEquals(ConflictStage.Ready, h.stage)
    }

    @Test
    fun `reset restores empty snapshot`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 1000))
        h.dispatch(ConflictEvent.AddBinding("actB", 1000))
        h.dispatch(ConflictEvent.Reset)
        assertEquals(0, h.state.bindingCount)
        assertEquals(ConflictStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero deferred and placeholder`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 1100))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["deferredCount"])
        assertEquals(0, snap["placeholderCount"])
    }

    // 主路径：编码 0 为下限等号（非负）合法登记，单绑定 Ready，无冲突对。
    @Test
    fun `zero code lower bound registers single binding ready`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 0))
        assertEquals(1, h.state.bindingCount)
        assertEquals(0, h.state.pairCount)
        assertEquals(ConflictStage.Ready, h.stage)
        assertEquals(1, h.stats.finishedCount)
    }

    // 边界：评估时刻 0 为下限等号不拒，单绑定扫描清净，clearCount=1。
    @Test
    fun `evaluate at zero nowms clears without fail`() {
        val h = host()
        h.dispatch(ConflictEvent.AddBinding("actA", 1200))
        h.dispatch(ConflictEvent.Evaluate(0L))
        assertEquals(ConflictMark.CLEAR, h.lastMark)
        assertEquals(1, h.stats.clearCount)
        assertEquals(ConflictStage.Ready, h.stage)
    }
}
