package io.legado.app.ui.code

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 多光标选区合并器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：两选区不相交不合并、两选区相交合并、两选区相接合并、三选区链式合并、起止倒置拒绝、
 * 止点越界拒绝、起点为负越界拒绝、选区超上限拒绝、文档超长拒绝、文本长度负拒绝、零选区、
 * 单选区、升序稳定、幂等、同起点不同止点、全选与局部选区合并、大样本抽样、乱序输入确定序、
 * 重复选区折叠、相交与独立混合组、零宽光标合法、状态机事件迁移；断言全部落到具体区间端点 /
 * 合并次数 / 拒绝类别，不做非空类假断言。
 */
class MultiCursorMergerTest {
    private fun fail(message: String): Nothing = throw AssertionError(message)

    private fun sel(start: Int, end: Int): TextSelection = TextSelection(start, end)

    private fun asMerged(state: MultiCursorState): MultiCursorState.Merged =
        when (state) {
            is MultiCursorState.Merged -> state
            else -> fail("期望已合并态，实际：$state")
        }

    private fun asUnmerged(state: MultiCursorState): MultiCursorState.Unmerged =
        when (state) {
            is MultiCursorState.Unmerged -> state
            else -> fail("期望无需合并态，实际：$state")
        }

    private fun asRejected(state: MultiCursorState): MultiCursorState.Rejected =
        when (state) {
            is MultiCursorState.Rejected -> state
            else -> fail("期望拒绝态，实际：$state")
        }

    // ---------- 主路径：合并与不合并 ----------

    @Test
    fun `two disjoint selections stay separate and unmerged`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(4, 6)),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertEquals(2, unmerged.selections.size)
        assertEquals(sel(0, 2), unmerged.selections[0])
        assertEquals(sel(4, 6), unmerged.selections[1])
    }

    @Test
    fun `two overlapping selections merge into one`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(1, 3)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(1, merged.selections.size)
        assertEquals(sel(0, 3), merged.selections[0])
        assertEquals(1, merged.mergeCount)
    }

    @Test
    fun `two touching selections merge because next start equals previous end`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(2, 4)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(1, merged.selections.size)
        assertEquals(sel(0, 4), merged.selections[0])
        assertEquals(1, merged.mergeCount)
    }

    @Test
    fun `three chained selections merge into one group with two merges`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(1, 3), sel(2, 6)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(1, merged.selections.size)
        assertEquals(sel(0, 6), merged.selections[0])
        assertEquals(2, merged.mergeCount)
    }

    @Test
    fun `mixed overlapping pair and independent group keep two groups`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(1, 3), sel(7, 9)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(2, merged.selections.size)
        assertEquals(sel(0, 3), merged.selections[0])
        assertEquals(sel(7, 9), merged.selections[1])
        assertEquals(1, merged.mergeCount)
    }

    @Test
    fun `duplicate identical selections fold into one group`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(2, 5), sel(2, 5)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(1, merged.selections.size)
        assertEquals(sel(2, 5), merged.selections[0])
        assertEquals(1, merged.mergeCount)
    }

    @Test
    fun `same start different end merges to wider end`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(0, 4)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(1, merged.selections.size)
        assertEquals(sel(0, 4), merged.selections[0])
        assertEquals(1, merged.mergeCount)
    }

    @Test
    fun `select-all wraps a local selection into the whole range`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(3, 6), sel(0, 10)),
            textLength = 10,
        )

        val merged = asMerged(state)
        assertEquals(1, merged.selections.size)
        assertEquals(sel(0, 10), merged.selections[0])
        assertEquals(1, merged.mergeCount)
    }

    // ---------- 空态与单条 ----------

    @Test
    fun `empty selection list lands in unmerged empty state`() {
        val state = MultiCursorMerger.coalesce(
            selections = emptyList(),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertTrue(unmerged.selections.isEmpty())
    }

    @Test
    fun `single legal selection stays unmerged`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(2, 5)),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertEquals(1, unmerged.selections.size)
        assertEquals(sel(2, 5), unmerged.selections[0])
    }

    @Test
    fun `zero-width caret selection is legal and unmerged`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(4, 4)),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertEquals(sel(4, 4), unmerged.selections[0])
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `reversed start beyond end is rejected`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(5, 2)),
            textLength = 10,
        )

        val rejected = asRejected(state)
        assertEquals(SelectionRejectReason.REVERSED, rejected.reason)
        assertEquals(sel(5, 2), rejected.offendingSelection)
    }

    @Test
    fun `end beyond text length is rejected`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(2, 12)),
            textLength = 10,
        )

        val rejected = asRejected(state)
        assertEquals(SelectionRejectReason.OUT_OF_BOUNDS, rejected.reason)
        assertEquals(sel(2, 12), rejected.offendingSelection)
    }

    @Test
    fun `negative start is rejected as out of bounds`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(-1, 3)),
            textLength = 10,
        )

        val rejected = asRejected(state)
        assertEquals(SelectionRejectReason.OUT_OF_BOUNDS, rejected.reason)
        assertEquals(sel(-1, 3), rejected.offendingSelection)
    }

    @Test
    fun `selection count over limit is rejected without trimming`() {
        val limits = MultiCursorLimits(maxSelections = 2, maxTextLength = 12_000)
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 1), sel(2, 3), sel(4, 5)),
            textLength = 10,
            limits = limits,
        )

        val rejected = asRejected(state)
        assertEquals(SelectionRejectReason.SELECTION_LIMIT_EXCEEDED, rejected.reason)
    }

    @Test
    fun `document longer than text limit is rejected`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 1)),
            textLength = MultiCursorLimits.DEFAULT_MAX_TEXT_LENGTH + 1,
        )

        val rejected = asRejected(state)
        assertEquals(SelectionRejectReason.OUT_OF_BOUNDS, rejected.reason)
    }

    @Test
    fun `negative text length is rejected before selection checks`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(5, 2)),
            textLength = -1,
        )

        val rejected = asRejected(state)
        assertEquals(SelectionRejectReason.NEGATIVE_TEXT_LENGTH, rejected.reason)
    }

    // ---------- 序、幂等与确定性 ----------

    @Test
    fun `scrambled input is emitted in stable start then end order`() {
        val state = MultiCursorMerger.coalesce(
            selections = listOf(sel(7, 9), sel(0, 2), sel(3, 5), sel(6, 6)),
            textLength = 10,
        )

        val unmerged = asUnmerged(state)
        assertEquals(listOf(sel(0, 2), sel(3, 5), sel(6, 6), sel(7, 9)), unmerged.selections)
    }

    @Test
    fun `merged result coalesced again is idempotent`() {
        val first = MultiCursorMerger.coalesce(
            selections = listOf(sel(0, 2), sel(1, 3), sel(5, 8)),
            textLength = 10,
        )
        val firstMerged = asMerged(first)

        val second = MultiCursorMerger.coalesce(
            selections = firstMerged.selections,
            textLength = 10,
        )
        val secondUnmerged = asUnmerged(second)
        assertEquals(firstMerged.selections, secondUnmerged.selections)
    }

    @Test
    fun `same intervals in different input order yield identical result`() {
        val intervalsA = listOf(sel(0, 2), sel(1, 3), sel(7, 9), sel(4, 6))
        val intervalsB = listOf(sel(7, 9), sel(4, 6), sel(0, 2), sel(1, 3))

        val resultA = MultiCursorMerger.coalesce(intervalsA, textLength = 10)
        val resultB = MultiCursorMerger.coalesce(intervalsB, textLength = 10)

        assertEquals(resultA, resultB)
    }

    @Test
    fun `large sample stays ascending and groups do not overlap`() {
        val selections = (0 until 50).map { i -> sel(i * 2, i * 2 + 1) }
        val state = MultiCursorMerger.coalesce(selections, textLength = 200)

        val unmerged = asUnmerged(state)
        assertEquals(50, unmerged.selections.size)
        unmerged.selections.zipWithNext { a, b ->
            assertTrue("起点应升序：$a 与 $b", a.start <= b.start)
            assertTrue("组间不应相交：$a 与 $b", a.end <= b.start)
        }
    }

    @Test
    fun `large mixed sample output count never exceeds input and is ordered`() {
        val selections = buildList {
            repeat(30) { i -> add(sel(i * 3, i * 3 + 2)) }
            repeat(20) { i -> add(sel(i * 3, i * 3 + 5)) }
        }
        val state = MultiCursorMerger.coalesce(selections, textLength = 400)

        val result = when (state) {
            is MultiCursorState.Merged -> state.selections
            is MultiCursorState.Unmerged -> state.selections
            is MultiCursorState.Rejected -> fail("大样本不应被拒绝：$state")
        }
        assertTrue(result.size <= selections.size)
        result.zipWithNext { a, b ->
            assertTrue("起点应升序：$a 与 $b", a.start <= b.start)
        }
    }

    // ---------- 状态机事件迁移 ----------

    @Test
    fun `machine coalesce event delegates to merger`() {
        val state = MultiCursorMachine.reduce(
            MultiCursorMachine.initial(),
            MultiCursorEvent.Coalesce(listOf(sel(0, 2), sel(1, 3)), textLength = 10),
        )

        val merged = asMerged(state)
        assertEquals(sel(0, 3), merged.selections[0])
    }

    @Test
    fun `machine reset returns to empty unmerged state`() {
        val busy = MultiCursorMachine.reduce(
            MultiCursorMachine.initial(),
            MultiCursorEvent.Coalesce(listOf(sel(0, 2), sel(1, 3)), textLength = 10),
        )
        val reset = MultiCursorMachine.reduce(busy, MultiCursorEvent.Reset)

        val unmerged = asUnmerged(reset)
        assertTrue(unmerged.selections.isEmpty())
        assertEquals(MultiCursorMachine.initial(), reset)
    }
}
