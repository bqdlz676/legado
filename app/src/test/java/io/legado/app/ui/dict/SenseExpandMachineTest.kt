package io.legado.app.ui.dict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SenseExpandMachine] 状态机单测：逐 sealed 分支与边界推演展开 / 折叠 / 全展开 / 全折叠 /
 * 切词重置 / 越界拒绝 / 超量截断 / 幂等与例句联动。纯 JVM，不引平台 / 视图类型；断言都打到
 * 状态类型、词面、义项号集、计数与标记位，可失败。
 */
class SenseExpandMachineTest {

    private fun blocks(n: Int): List<SenseBlock> =
        List(n) { SenseBlock(senseIndex = it, exampleCount = 2, sourceCount = 1, hasImage = it == 0) }

    private fun load(word: String, n: Int): SenseExpandState =
        SenseExpandMachine.reduce(
            SenseExpandState.Idle,
            SenseExpandEvent.LoadWord(word, blocks(n)),
        )

    @Test
    fun `reset returns idle with empty headword and zero blocks`() {
        val state = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.Reset)

        assertTrue(state is SenseExpandState.Idle)
        assertEquals("", state.headword)
        assertEquals(0, state.blocks.size)
        assertEquals(0, state.expanded.size)
    }

    @Test
    fun `single sense loads fully expanded with first sense open`() {
        val state = load("晋", 1)

        assertTrue(state is SenseExpandState.FullyExpanded)
        assertEquals(setOf(0), state.expanded)
        assertTrue(state.examplesVisible(0))
    }

    @Test
    fun `multi sense loads partial with only first sense expanded`() {
        val state = load("晋", 3)

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals(setOf(0), state.expanded)
        assertTrue(state.examplesVisible(0))
        assertFalse(state.examplesVisible(1))
        assertFalse(state.examplesVisible(2))
    }

    @Test
    fun `expand second sense adds it to expanded set`() {
        val state = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ExpandSense(1))

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals(setOf(0, 1), state.expanded)
        assertTrue(state.examplesVisible(1))
    }

    @Test
    fun `collapse expanded sense removes it from expanded set`() {
        val opened = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ExpandSense(1))
        val state = SenseExpandMachine.reduce(opened, SenseExpandEvent.CollapseSense(1))

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals(setOf(0), state.expanded)
        assertFalse(state.examplesVisible(1))
    }

    @Test
    fun `collapse last expanded sense goes all collapsed`() {
        val state = SenseExpandMachine.reduce(load("晋", 1), SenseExpandEvent.CollapseSense(0))

        assertTrue(state is SenseExpandState.AllCollapsed)
        assertEquals(0, state.expanded.size)
        assertFalse(state.examplesVisible(0))
    }

    @Test
    fun `expand all on multi sense goes fully expanded`() {
        val state = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ExpandAll)

        assertTrue(state is SenseExpandState.FullyExpanded)
        assertEquals(setOf(0, 1, 2), state.expanded)
    }

    @Test
    fun `collapse all clears expanded set but keeps blocks`() {
        val opened = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ExpandAll)
        val state = SenseExpandMachine.reduce(opened, SenseExpandEvent.CollapseAll)

        assertTrue(state is SenseExpandState.AllCollapsed)
        assertEquals(0, state.expanded.size)
        assertEquals(3, state.blocks.size)
    }

    @Test
    fun `switch word resets to first-sense default strategy`() {
        val first = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ToggleSense(1))
        val state = SenseExpandMachine.reduce(first, SenseExpandEvent.LoadWord("州", blocks(4)))

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals("州", state.headword)
        assertEquals(setOf(0), state.expanded)
        assertEquals(4, state.blocks.size)
    }

    @Test
    fun `negative sense index rejected and state unchanged`() {
        val before = load("晋", 3)
        val state = SenseExpandMachine.reduce(before, SenseExpandEvent.ExpandSense(-1))

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals(setOf(0), state.expanded)
    }

    @Test
    fun `sense index at count rejected and state unchanged`() {
        val before = load("晋", 3)
        val state = SenseExpandMachine.reduce(before, SenseExpandEvent.CollapseSense(3))

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals(setOf(0), state.expanded)
    }

    @Test
    fun `over limit word rejected with total count and reason`() {
        val state = load("生僻词", SenseExpandLimits.MAX_SENSE_COUNT + 1)

        assertTrue(state is SenseExpandState.Rejected)
        val rejected = state as SenseExpandState.Rejected
        assertEquals(SenseExpandLimits.MAX_SENSE_COUNT + 1, rejected.totalCount)
        assertTrue(rejected.reason.contains(SenseExpandLimits.MAX_SENSE_COUNT.toString()))
        assertEquals(0, state.blocks.size)
    }

    @Test
    fun `expand all over soft cap keeps first N and marks capped`() {
        val state = SenseExpandMachine.reduce(load("晋", 8), SenseExpandEvent.ExpandAll)

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        val partial = state as SenseExpandState.PartiallyExpanded
        assertTrue(partial.capped)
        assertEquals(SenseExpandLimits.EXPAND_ALL_CAP, partial.expanded.size)
        assertEquals(setOf(0, 1, 2, 3, 4), partial.expanded)
        assertFalse(partial.examplesVisible(5))
    }

    @Test
    fun `repeat expand already open sense is idempotent`() {
        val once = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ExpandSense(1))
        val twice = SenseExpandMachine.reduce(once, SenseExpandEvent.ExpandSense(1))

        assertEquals(setOf(0, 1), twice.expanded)
        assertEquals(2, twice.expanded.size)
    }

    @Test
    fun `repeat collapse already closed sense is idempotent`() {
        val once = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.CollapseSense(1))
        val twice = SenseExpandMachine.reduce(once, SenseExpandEvent.CollapseSense(1))

        assertEquals(setOf(0), twice.expanded)
    }

    @Test
    fun `empty sense list lands empty state with reason`() {
        val state = SenseExpandMachine.reduce(
            SenseExpandState.Idle,
            SenseExpandEvent.LoadWord("抽", emptyList()),
        )

        assertTrue(state is SenseExpandState.Empty)
        val empty = state as SenseExpandState.Empty
        assertEquals("抽", empty.headword)
        assertEquals(0, state.blocks.size)
        assertTrue(empty.reason.isNotBlank())
    }

    @Test
    fun `example visibility follows sense expand linkage`() {
        val opened = SenseExpandMachine.reduce(load("晋", 2), SenseExpandEvent.ToggleSense(1))
        assertTrue(opened.examplesVisible(0))
        assertTrue(opened.examplesVisible(1))

        val collapsed = SenseExpandMachine.reduce(opened, SenseExpandEvent.CollapseSense(0))
        assertFalse(collapsed.examplesVisible(0))
        assertTrue(collapsed.examplesVisible(1))
    }

    @Test
    fun `repeated load of same word resets to default and stays idempotent`() {
        val toggled = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ToggleSense(1))
        val reloaded = SenseExpandMachine.reduce(
            toggled,
            SenseExpandEvent.LoadWord("晋", blocks(3)),
        )
        val again = SenseExpandMachine.reduce(
            reloaded,
            SenseExpandEvent.LoadWord("晋", blocks(3)),
        )

        assertEquals(setOf(0), reloaded.expanded)
        assertEquals(reloaded, again)
    }

    @Test
    fun `toggle sense opens then closes back`() {
        val opened = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ToggleSense(1))
        assertEquals(setOf(0, 1), opened.expanded)

        val closed = SenseExpandMachine.reduce(opened, SenseExpandEvent.ToggleSense(1))
        assertEquals(setOf(0), closed.expanded)
    }

    @Test
    fun `load failed keeps headword and blocks in failed state`() {
        val state = SenseExpandMachine.reduce(
            load("晋", 2),
            SenseExpandEvent.LoadFailed(SenseExpandFailureCode.CONTENT_ERROR, "释义装配失败"),
        )

        assertTrue(state is SenseExpandState.Failed)
        assertEquals("晋", state.headword)
        assertEquals(2, state.blocks.size)
        assertEquals(SenseExpandFailureCode.CONTENT_ERROR, (state as SenseExpandState.Failed).failureCode)
    }

    @Test
    fun `expand events rejected in rejected state`() {
        val rejected = load("生僻词", SenseExpandLimits.MAX_SENSE_COUNT + 1)
        val state = SenseExpandMachine.reduce(rejected, SenseExpandEvent.ExpandAll)

        assertTrue(state is SenseExpandState.Rejected)
        assertEquals(0, state.expanded.size)
    }

    @Test
    fun `manual collapse from fully expanded goes partial`() {
        val full = SenseExpandMachine.reduce(load("晋", 3), SenseExpandEvent.ExpandAll)
        val state = SenseExpandMachine.reduce(full, SenseExpandEvent.CollapseSense(0))

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertEquals(setOf(1, 2), state.expanded)
    }

    @Test
    fun `capped flag resets after manual toggle from capped state`() {
        val capped = SenseExpandMachine.reduce(load("晋", 8), SenseExpandEvent.ExpandAll)
        val state = SenseExpandMachine.reduce(capped, SenseExpandEvent.CollapseSense(0))

        assertTrue(state is SenseExpandState.PartiallyExpanded)
        assertFalse((state as SenseExpandState.PartiallyExpanded).capped)
        assertEquals(setOf(1, 2, 3, 4), state.expanded)
    }
}
