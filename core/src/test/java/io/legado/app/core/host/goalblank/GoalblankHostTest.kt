package io.legado.app.core.host.goalblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** goalblank 空态识别纯 JVM 单测；断言均为具体值。 */
class GoalblankHostTest {

    private fun probe(goalWords: Int, week: List<Int>, hasRecord: Boolean) =
        BlankProbe(goalWords = goalWords, weekAmounts = week, hasAnyRecord = hasRecord, nowMs = 0L)

    private fun hostProbe(p: BlankProbe): GoalblankHost {
        val host = GoalblankHost()
        host.accept(BlankEvent.Probe(p))
        return host
    }

    @Test
    fun `first use returns first use copy key and daily default`() {
        val host = hostProbe(probe(0, emptyList(), hasRecord = false))
        val result = host.accept(BlankEvent.Probe(probe(0, emptyList(), hasRecord = false)))
        assertEquals(BlankKind.FirstUse, result.state.kind)
        assertEquals(BlankCopyKeys.FirstUse, result.state.copyKey)
        assertEquals(5000, result.state.suggestedGoal)
        assertTrue(result.state.blank)
        assertEquals(BlankStage.Empty, host.stage())
        assertEquals(BlankMark.EmptySource, result.mark)
    }

    @Test
    fun `goal zero returns goal zero copy key and daily default`() {
        val host = hostProbe(probe(0, listOf(100, 200), hasRecord = true))
        val state = host.snapshot()
        assertEquals(BlankKind.GoalZero, state.kind)
        assertEquals(BlankCopyKeys.GoalZero, state.copyKey)
        assertEquals(5000, state.suggestedGoal)
        assertTrue(state.blank)
    }

    @Test
    fun `week all zero returns week copy key and weekly default`() {
        val host = hostProbe(probe(5000, listOf(0, 0, 0), hasRecord = true))
        val state = host.snapshot()
        assertEquals(BlankKind.WeekAllZero, state.kind)
        assertEquals(BlankCopyKeys.WeekAllZero, state.copyKey)
        assertEquals(35000, state.suggestedGoal)
        assertTrue(state.blank)
    }

    @Test
    fun `non empty probe yields none ready`() {
        val host = hostProbe(probe(5000, listOf(100, 200), hasRecord = true))
        val result = host.accept(BlankEvent.Probe(probe(5000, listOf(100, 200), hasRecord = true)))
        assertEquals(BlankKind.None, result.state.kind)
        assertEquals("", result.state.copyKey)
        assertEquals(0, result.state.suggestedGoal)
        assertFalse(result.state.blank)
        assertEquals(BlankStage.Ready, host.stage())
        assertEquals(BlankMark.Ok, result.mark)
    }

    @Test
    fun `negative goal words fails invalid`() {
        val host = hostProbe(probe(-1, listOf(100), hasRecord = true))
        val result = host.accept(BlankEvent.Probe(probe(-1, listOf(100), hasRecord = true)))
        assertEquals(BlankMark.Invalid, result.mark)
        assertEquals(BlankStage.Failed, host.stage())
        assertEquals(BlankKind.None, result.state.kind)
        assertEquals(0, result.state.suggestedGoal)
    }

    @Test
    fun `negative week amount fails invalid`() {
        val host = hostProbe(probe(5000, listOf(0, -5), hasRecord = true))
        val result = host.accept(BlankEvent.Probe(probe(5000, listOf(0, -5), hasRecord = true)))
        assertEquals(BlankMark.Invalid, result.mark)
        assertEquals(BlankStage.Failed, host.stage())
    }

    @Test
    fun `inconsistent signal degrades but still first use`() {
        val host = hostProbe(probe(0, listOf(500), hasRecord = false))
        val result = host.accept(BlankEvent.Probe(probe(0, listOf(500), hasRecord = false)))
        assertEquals(BlankMark.Degraded, result.mark)
        assertEquals(BlankStage.Empty, host.stage())
        assertEquals(BlankKind.FirstUse, result.state.kind)
    }

    @Test
    fun `reset clears to baseline`() {
        val host = hostProbe(probe(0, listOf(100), hasRecord = true))
        host.accept(BlankEvent.Reset)
        assertEquals(BlankKind.None, host.snapshot().kind)
        assertEquals(0, host.snapshot().suggestedGoal)
        assertEquals(BlankStage.Empty, host.stage())
    }

    @Test
    fun `stats bucket counts three blank kinds`() {
        val host = GoalblankHost()
        host.accept(BlankEvent.Probe(probe(0, emptyList(), hasRecord = false)))
        host.accept(BlankEvent.Probe(probe(0, listOf(100), hasRecord = true)))
        host.accept(BlankEvent.Probe(probe(5000, listOf(0, 0), hasRecord = true)))
        val s = host.stats().snapshot()
        assertEquals(3, s["events"])
        assertEquals(1, s["firstUse"])
        assertEquals(1, s["goalZero"])
        assertEquals(1, s["weekAllZero"])
        assertEquals(0, s["invalid"])
    }

    @Test
    fun `empty week amounts with positive goal yields none ready`() {
        val host = hostProbe(probe(5000, emptyList(), hasRecord = true))
        assertEquals(BlankKind.None, host.snapshot().kind)
        assertEquals(BlankStage.Ready, host.stage())
    }

    @Test
    fun `goal zero precedence over week all zero`() {
        val host = hostProbe(probe(0, listOf(0, 0), hasRecord = true))
        assertEquals(BlankKind.GoalZero, host.snapshot().kind)
        assertEquals(BlankCopyKeys.GoalZero, host.snapshot().copyKey)
    }

    @Test
    fun `first use precedence over goal zero and week all zero`() {
        val host = hostProbe(probe(0, listOf(0, 0), hasRecord = false))
        assertEquals(BlankKind.FirstUse, host.snapshot().kind)
        assertEquals(BlankCopyKeys.FirstUse, host.snapshot().copyKey)
    }

    @Test
    fun `fresh host baseline is empty none`() {
        val host = GoalblankHost()
        assertEquals(BlankStage.Empty, host.stage())
        assertEquals(BlankKind.None, host.snapshot().kind)
        assertFalse(host.snapshot().blank)
    }

    @Test
    fun `非法与矛盾分项计数回查`() {
        val host = GoalblankHost()
        host.accept(BlankEvent.Probe(probe(-1, listOf(100), hasRecord = true)))
        host.accept(BlankEvent.Probe(probe(0, listOf(500), hasRecord = false)))
        val s = host.stats().snapshot()
        assertEquals(2, s["events"])
        assertEquals(1, s["invalid"])
        assertEquals(1, s["degraded"])
    }

    @Test
    fun `无记录优先判首次使用即使周量为空`() {
        val host = hostProbe(probe(5000, emptyList(), hasRecord = false))
        assertEquals(BlankKind.FirstUse, host.snapshot().kind)
        assertEquals(BlankCopyKeys.FirstUse, host.snapshot().copyKey)
    }
}
