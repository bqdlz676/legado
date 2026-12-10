package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮半屏 Sheet 状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：六态可达（默认 / 展开 / 收起 / 加载 / 空 / 错误）；阶段三段互迁；连点同档幂等拒收；
 * 加载中 / 空态 / 错误态的非法事件拒收；错误 / 空态重试；快速开关起手 → 收束到关闭；
 * 离场动画中断回弹恢复起点快照；离场段上锁；刷新到空清单；重复打开拒收；五档行描述
 * 单源派生（顺序 / 字段 / 条数聚合）；关闭终态重开计数复位。
 */
class HighlightSheetMachineTest {

    private fun hit(index: Int, mark: HighlightMark, snippet: String = "片段$index"): HighlightHit =
        HighlightHit(chapterIndex = 0, start = index * 10, end = index * 10 + 4, mark = mark, snippet = snippet)

    private fun items(vararg marks: HighlightMark): List<HighlightHit> =
        marks.mapIndexed { i, mark -> hit(i, mark) }

    private fun reduce(event: HighlightSheetEvent, state: HighlightSheetState = HighlightSheetMachine.initial()) =
        HighlightSheetMachine.reduce(event, state)

    // ---------- 初始与会话开闭 ----------

    @Test
    fun `initial state is closed terminal`() {
        assertTrue(HighlightSheetMachine.initial() is HighlightSheetState.Closed)
    }

    @Test
    fun `open from closed enters loading`() {
        val state = reduce(HighlightSheetEvent.Open)
        assertTrue(state is HighlightSheetState.Loading)
    }

    @Test
    fun `closed rejects non-open events with session closed reason`() {
        val state = reduce(HighlightSheetEvent.Expand)
        assertTrue(state is HighlightSheetState.Closed)
        assertEquals(1, state.rejectedCount)
        assertEquals(
            HighlightSheetRejectReason.SESSION_CLOSED,
            state.lastRejected?.reason,
        )
    }

    @Test
    fun `reopen after close resets rejection count to fresh loading`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Collapse)
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.Open, state)
        assertTrue(state is HighlightSheetState.Loading)
        assertEquals(0, state.rejectedCount)
    }

    // ---------- 六态可达 ----------

    @Test
    fun `loading succeeded with items lands default state`() {
        val loading = reduce(HighlightSheetEvent.Open)
        val state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadSucceeded(items(HighlightMark.KEY_POINT)),
            loading,
        )
        assertTrue(state is HighlightSheetState.Default)
        assertEquals(1, (state as HighlightSheetState.Default).items.size)
    }

    @Test
    fun `loading succeeded with empty list lands empty state`() {
        val loading = reduce(HighlightSheetEvent.Open)
        val state = HighlightSheetMachine.reduce(HighlightSheetEvent.LoadSucceeded(emptyList()), loading)
        assertTrue(state is HighlightSheetState.Empty)
    }

    @Test
    fun `loading failed lands error state with reason and message`() {
        val loading = reduce(HighlightSheetEvent.Open)
        val state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadFailed(HighlightSheetFailureReason.SOURCE_UNAVAILABLE, "数据源不可用"),
            loading,
        )
        assertTrue(state is HighlightSheetState.Error)
        val error = state as HighlightSheetState.Error
        assertEquals(HighlightSheetFailureReason.SOURCE_UNAVAILABLE, error.reason)
        assertEquals("数据源不可用", error.message)
    }

    @Test
    fun `stage cycle default expand collapse restore default`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadSucceeded(items(HighlightMark.GOLD_MARK)),
            state,
        )
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.Expand, state)
        assertTrue(state is HighlightSheetState.Expanded)
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.Collapse, state)
        assertTrue(state is HighlightSheetState.Collapsed)
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.RestoreDefault, state)
        assertTrue(state is HighlightSheetState.Default)
    }

    // ---------- 连点竞态：同档幂等 ----------

    @Test
    fun `double expand is no-op and counts rejection`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadSucceeded(items(HighlightMark.KEY_POINT)),
            state,
        )
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.Expand, state)
        assertTrue(state is HighlightSheetState.Expanded)

        val again = HighlightSheetMachine.reduce(HighlightSheetEvent.Expand, state)
        assertTrue(again is HighlightSheetState.Expanded)
        assertEquals(1, again.rejectedCount)
        assertEquals(HighlightSheetRejectReason.ALREADY_IN_STAGE, again.lastRejected?.reason)
    }

    @Test
    fun `loaded state rejects repeated open as already open`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadSucceeded(items(HighlightMark.SECONDARY)),
            state,
        )
        val rejected = HighlightSheetMachine.reduce(HighlightSheetEvent.Open, state)
        assertTrue(rejected is HighlightSheetState.Default)
        assertEquals(HighlightSheetRejectReason.ALREADY_OPEN, rejected.lastRejected?.reason)
    }

    // ---------- 非在场态拒收 ----------

    @Test
    fun `loading rejects stage gesture`() {
        val loading = reduce(HighlightSheetEvent.Open)
        val state = HighlightSheetMachine.reduce(HighlightSheetEvent.Expand, loading)
        assertTrue(state is HighlightSheetState.Loading)
        assertEquals(HighlightSheetRejectReason.NOT_LOADABLE_STAGE, state.lastRejected?.reason)
    }

    @Test
    fun `empty rejects stage gesture but accepts retry`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.LoadSucceeded(emptyList()), state)
        assertTrue(state is HighlightSheetState.Empty)

        val stageRejected = HighlightSheetMachine.reduce(HighlightSheetEvent.Collapse, state)
        assertTrue(stageRejected is HighlightSheetState.Empty)
        assertEquals(HighlightSheetRejectReason.NOT_LOADABLE_STAGE, stageRejected.lastRejected?.reason)

        val retried = HighlightSheetMachine.reduce(HighlightSheetEvent.Retry, stageRejected)
        assertTrue(retried is HighlightSheetState.Loading)
    }

    @Test
    fun `error rejects stage gesture but accepts retry`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadFailed(HighlightSheetFailureReason.DATA_MALFORMED, "区间畸形"),
            state,
        )
        assertTrue(state is HighlightSheetState.Error)

        val stageRejected = HighlightSheetMachine.reduce(HighlightSheetEvent.Expand, state)
        assertTrue(stageRejected is HighlightSheetState.Error)
        assertEquals(HighlightSheetRejectReason.NOT_LOADABLE_STAGE, stageRejected.lastRejected?.reason)

        val retried = HighlightSheetMachine.reduce(HighlightSheetEvent.Retry, stageRejected)
        assertTrue(retried is HighlightSheetState.Loading)
    }

    // ---------- 快速开关与离场动画中断 ----------

    @Test
    fun `rapid open then dismiss drag complete closes session`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadSucceeded(items(HighlightMark.COPPER_TAG)),
            state,
        )
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragStart, state)
        assertTrue(state is HighlightSheetState.Dismissing)

        val closed = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragComplete, state)
        assertTrue(closed is HighlightSheetState.Closed)
    }

    @Test
    fun `interrupted dismiss drag cancels restores previous snapshot`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        val items = items(HighlightMark.KEY_POINT, HighlightMark.LIGHT_NOTE)
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.LoadSucceeded(items), state)
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragStart, state)

        val restored = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragCancel, state)
        assertTrue(restored is HighlightSheetState.Default)
        assertEquals(items, (restored as HighlightSheetState.Default).items)
    }

    @Test
    fun `dismissing phase locks stage and repeated dismiss events`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadSucceeded(items(HighlightMark.KEY_POINT)),
            state,
        )
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragStart, state)

        val lockedStage = HighlightSheetMachine.reduce(HighlightSheetEvent.Expand, state)
        assertTrue(lockedStage is HighlightSheetState.Dismissing)
        assertEquals(HighlightSheetRejectReason.DISMISSING_LOCK, lockedStage.lastRejected?.reason)

        val repeatedStart = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragStart, lockedStage)
        assertTrue(repeatedStart is HighlightSheetState.Dismissing)
        assertEquals(2, repeatedStart.rejectedCount)
    }

    @Test
    fun `dismiss from empty and error can start exit drag`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(HighlightSheetEvent.LoadSucceeded(emptyList()), state)
        var exiting = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragStart, state)
        assertTrue(exiting is HighlightSheetState.Dismissing)
        exiting = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragComplete, exiting)
        assertTrue(exiting is HighlightSheetState.Closed)

        state = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadFailed(HighlightSheetFailureReason.SOURCE_UNAVAILABLE, "无网"),
            state,
        )
        exiting = HighlightSheetMachine.reduce(HighlightSheetEvent.DismissDragStart, state)
        assertTrue(exiting is HighlightSheetState.Dismissing)
    }

    // ---------- 刷新分流 ----------

    @Test
    fun `refresh to empty list moves loaded state to empty`() {
        var state: HighlightSheetState = reduce(HighlightSheetEvent.Open)
        state = HighlightSheetMachine.reduce(
            HighlightSheetEvent.LoadSucceeded(items(HighlightMark.GOLD_MARK)),
            state,
        )
        val emptied = HighlightSheetMachine.reduce(HighlightSheetEvent.LoadSucceeded(emptyList()), state)
        assertTrue(emptied is HighlightSheetState.Empty)
    }

    // ---------- 五档行描述单源 ----------

    @Test
    fun `rows derive from mark enum in declaration order with copied style fields`() {
        val rows = HighlightSheetMarks.rowsOf(
            items(HighlightMark.KEY_POINT, HighlightMark.KEY_POINT, HighlightMark.LIGHT_NOTE),
        )
        assertEquals(HighlightMark.MARK_COUNT, rows.size)
        assertEquals(HighlightMark.entries.toList(), rows.map { it.mark })

        rows.forEach { row ->
            val mark = row.mark
            assertEquals(mark.displayName, row.displayName)
            assertEquals(mark.semantic, row.semantic)
            assertEquals(mark.colorToken, row.colorToken)
            assertEquals(mark.priority, row.priority)
        }
    }

    @Test
    fun `row counts aggregate per mark and zero for absent marks`() {
        val rows = HighlightSheetMarks.rowsOf(
            items(HighlightMark.KEY_POINT, HighlightMark.KEY_POINT, HighlightMark.GOLD_MARK),
        )
        val byMark = rows.associate { it.mark to it.count }
        assertEquals(2, byMark[HighlightMark.KEY_POINT])
        assertEquals(1, byMark[HighlightMark.GOLD_MARK])
        assertEquals(0, byMark[HighlightMark.COPPER_TAG])
        assertEquals(0, byMark[HighlightMark.SECONDARY])
        assertEquals(0, byMark[HighlightMark.LIGHT_NOTE])
    }

    @Test
    fun `rowOf single mark carries zero count and enum style fields`() {
        val row = HighlightSheetMarks.rowOf(HighlightMark.COPPER_TAG)
        assertEquals("古铜标签", row.displayName)
        assertEquals("brand-copper", row.colorToken)
        assertEquals(3, row.priority)
        assertEquals(0, row.count)
        assertFalse(row.count < 0)
    }

    // ---------- 阶段高度口径 ----------

    @Test
    fun `stage height ratios pin three bands`() {
        assertEquals(0.30f, HighlightSheetStage.COLLAPSED.heightRatio, 0.0001f)
        assertEquals(0.60f, HighlightSheetStage.DEFAULT.heightRatio, 0.0001f)
        assertEquals(0.90f, HighlightSheetStage.EXPANDED.heightRatio, 0.0001f)
    }
}
