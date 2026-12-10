package io.legado.app.core.host.relativitylab

import io.legado.app.core.host.relativitylab.LabMark
import io.legado.app.core.host.relativitylab.LabStage
import io.legado.app.core.host.relativitylab.LabStep
import io.legado.app.core.host.relativitylab.LabTerminal
import io.legado.app.core.host.relativitylab.RelativityLabEvent
import io.legado.app.core.host.relativitylab.RelativityLabHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 实验台依赖拓扑状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RelativityLabHostTest {

    private fun host() = RelativityLabHost()

    private fun step(id: String, prev: String? = null) = LabStep(id, id, prev)

    private fun chain() = listOf(step("s1"), step("s2", "s1"), step("s3", "s2"))

    @Test
    fun `fresh host starts empty`() {
        val h = host()
        assertEquals(LabStage.Empty, h.stage)
        assertNull(h.state.current)
        assertTrue(h.state.steps.isEmpty())
    }

    @Test
    fun `load ready and current is first runnable`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        assertEquals(LabStage.Ready, h.stage)
        assertEquals("s1", h.state.current)
    }

    @Test
    fun `run root step completes and advances current`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("s1"))
        assertEquals(1, h.stats.doneCount)
        assertEquals("s2", h.state.current)
    }

    @Test
    fun `run blocked when prev missing and hint returns missing prev id`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("s2"))
        assertEquals(1, h.stats.blockedCount)
        assertEquals(LabMark.BLOCKED, h.lastMark)
        assertEquals("s1", h.lastHint)
        assertEquals(LabStage.Degraded, h.stage)
    }

    @Test
    fun `run succeeds after prev done`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("s1"))
        h.dispatch(RelativityLabEvent.Run("s2"))
        assertEquals(2, h.stats.doneCount)
        assertEquals("s3", h.state.current)
    }

    @Test
    fun `skip records skipped and blocks its successor`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Skip("s1"))
        assertEquals(1, h.stats.skippedCount)
        h.dispatch(RelativityLabEvent.Run("s2"))
        assertEquals(1, h.stats.blockedCount)
        // s1 已跳过、不在 done；s2 前置未满足，提示码回传缺失前置 id「s1」（SKIPPED_STEP 仅用于跑被跳过步自身）。
        assertEquals("s1", h.lastHint)
    }

    @Test
    fun `dependency cycle degrades without infinite loop`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(listOf(step("a", "b"), step("b", "a"))))
        assertEquals(LabStage.Degraded, h.stage)
        assertEquals(1, h.stats.cycleCount)
        assertEquals("DEPENDENCY_CYCLE", h.lastHint)
        assertNull(h.state.current)
    }

    @Test
    fun `unknown step rejected`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("UNKNOWN_STEP", h.lastHint)
    }

    @Test
    fun `run before load rejected into empty`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Run("s1"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(LabStage.Empty, h.stage)
    }

    @Test
    fun `skip already done step rejected`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("s1"))
        h.dispatch(RelativityLabEvent.Skip("s1"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("ALREADY_DONE", h.lastHint)
    }

    @Test
    fun `all steps done reaches done terminal`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("s1"))
        h.dispatch(RelativityLabEvent.Run("s2"))
        h.dispatch(RelativityLabEvent.Run("s3"))
        assertEquals(LabTerminal.Done, h.terminal)
        assertEquals(LabStage.Ready, h.stage)
        assertNull(h.state.current)
    }

    @Test
    fun `all steps skipped reaches done terminal`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Skip("s1"))
        h.dispatch(RelativityLabEvent.Skip("s2"))
        h.dispatch(RelativityLabEvent.Skip("s3"))
        assertEquals(LabTerminal.Done, h.terminal)
    }

    @Test
    fun `current stays nearest runnable incomplete`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("s1"))
        assertEquals("s2", h.state.current)
        assertTrue(h.state.done.contains("s1"))
    }

    @Test
    fun `reset clears steps done and terminal`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(chain()))
        h.dispatch(RelativityLabEvent.Run("s1"))
        h.dispatch(RelativityLabEvent.Reset)
        assertEquals(LabStage.Empty, h.stage)
        assertTrue(h.state.done.isEmpty())
        assertNull(h.terminal)
    }

    @Test
    fun `single root step runs to done terminal`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(listOf(step("a"))))
        assertEquals("a", h.state.current)
        h.dispatch(RelativityLabEvent.Run("a"))
        assertEquals(LabTerminal.Done, h.terminal)
    }

    @Test
    fun `mixed done and skipped reaches done terminal`() {
        val h = host()
        h.dispatch(RelativityLabEvent.Load(listOf(step("s1"), step("s2", "s1"))))
        h.dispatch(RelativityLabEvent.Run("s1"))
        h.dispatch(RelativityLabEvent.Skip("s2"))
        assertEquals(LabTerminal.Done, h.terminal)
        assertEquals(1, h.stats.doneCount)
        assertEquals(1, h.stats.skippedCount)
    }
}
