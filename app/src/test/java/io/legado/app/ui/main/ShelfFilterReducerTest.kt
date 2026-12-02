package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB14 书架筛选与排序状态机单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：条件叠加与单项清除、清空回未筛选、无结果 / 失败 / 条件非法三态区分、
 * 排序键与方向切换保条件、超条件数拒绝、空白关键字与空区间按无条件收口、重复同值幂等、
 * 恢复态条件保留、各边界拒绝分支。
 */
class ShelfFilterReducerTest {

    private val groupA = ShelfFilterCondition.GroupCondition("春秋组")
    private val groupB = ShelfFilterCondition.GroupCondition("史记组")
    private val stateUnread = ShelfFilterCondition.ReadingStateCondition(ShelfReadingState.UNREAD)
    private val stateReading = ShelfFilterCondition.ReadingStateCondition(ShelfReadingState.READING)
    private val keywordZuo = ShelfFilterCondition.KeywordCondition("左传")
    private val rangeRecent = ShelfFilterCondition.TimeRangeCondition(ShelfTimeRange(1000L, 2000L))

    private fun accepted(result: ShelfFilterResult): ShelfFilterState {
        assertTrue("事件应被接受：$result", result is ShelfFilterResult.Accepted)
        return (result as ShelfFilterResult.Accepted).state
    }

    private fun rejected(
        result: ShelfFilterResult,
        reason: ShelfFilterRejectReason,
    ): ShelfFilterState {
        assertTrue("事件应被拒绝：$result", result is ShelfFilterResult.Rejected)
        val rejected = result as ShelfFilterResult.Rejected
        assertEquals(reason, rejected.reason)
        return rejected.state
    }

    private fun add(state: ShelfFilterState, condition: ShelfFilterCondition): ShelfFilterState =
        accepted(ShelfFilterReducer.reduce(state, ShelfFilterEvent.AddCondition(condition)))

    // ─────────────────────────── 初始态 ───────────────────────────

    @Test
    fun `initial state is unfiltered with default sort and empty conditions`() {
        val state = ShelfFilterState.Initial
        assertTrue(state is ShelfFilterState.Unfiltered)
        assertTrue(state.conditions.isEmpty())
        assertEquals(ShelfFilterSortKey.LAST_READ, state.sortKey)
        assertEquals(SortOrder.DESC, state.sortOrder)
    }

    // ─────────────────────────── 条件叠加与清除 ───────────────────────────

    @Test
    fun `add two conditions accumulates into filtered state`() {
        var state: ShelfFilterState = ShelfFilterState.Initial
        state = add(state, groupA)
        state = add(state, stateUnread)

        assertTrue(state is ShelfFilterState.Filtered)
        assertEquals(2, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
        assertEquals(stateUnread, state.conditionOf(FilterDimension.READING_STATE))
    }

    @Test
    fun `remove one condition leaves the other intact`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, stateUnread)

        state = accepted(
            ShelfFilterReducer.reduce(
                state,
                ShelfFilterEvent.RemoveCondition(FilterDimension.READING_STATE),
            ),
        )
        assertEquals(1, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
        assertFalse(state.conditions.contains(stateUnread))
    }

    @Test
    fun `clear all conditions returns to unfiltered and keeps sort choice`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, keywordZuo)
        state = accepted(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.SelectSortKey(ShelfFilterSortKey.AUTHOR)),
        )

        state = accepted(ShelfFilterReducer.reduce(state, ShelfFilterEvent.ClearAll))
        assertTrue(state is ShelfFilterState.Unfiltered)
        assertTrue(state.conditions.isEmpty())
        assertEquals(ShelfFilterSortKey.AUTHOR, state.sortKey)
        assertEquals(SortOrder.DESC, state.sortOrder)
    }

    @Test
    fun `clear all when already unfiltered is idempotent`() {
        val state = accepted(ShelfFilterReducer.reduce(ShelfFilterState.Initial, ShelfFilterEvent.ClearAll))
        assertTrue(state is ShelfFilterState.Unfiltered)
        assertTrue(state.conditions.isEmpty())
    }

    @Test
    fun `remove absent dimension is idempotent and leaves state unchanged`() {
        val state = accepted(
            ShelfFilterReducer.reduce(
                ShelfFilterState.Initial,
                ShelfFilterEvent.RemoveCondition(FilterDimension.TIME_RANGE),
            ),
        )
        assertTrue(state.conditions.isEmpty())
    }

    @Test
    fun `same dimension different values both kept under cap`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, groupB)
        assertEquals(2, state.conditionCount)
        assertTrue(state.conditions.contains(groupA))
        assertTrue(state.conditions.contains(groupB))
    }

    @Test
    fun `duplicate same condition is idempotent and does not grow set`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, groupA)
        assertEquals(1, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
    }

    // ─────────────────────────── 无结果 / 失败 ───────────────────────────

    @Test
    fun `mark no result keeps current conditions`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, stateUnread)

        state = accepted(ShelfFilterReducer.reduce(state, ShelfFilterEvent.MarkNoResult))
        assertTrue(state is ShelfFilterState.NoResult)
        assertEquals(2, state.conditionCount)
        assertTrue(state.conditions.contains(groupA))
        assertTrue(state.conditions.contains(stateUnread))
    }

    @Test
    fun `mark no result when unfiltered rejects`() {
        val state = rejected(
            ShelfFilterReducer.reduce(ShelfFilterState.Initial, ShelfFilterEvent.MarkNoResult),
            ShelfFilterRejectReason.NO_RESULT_WHEN_UNFILTERED,
        )
        assertTrue(state.conditions.isEmpty())
    }

    @Test
    fun `failed state keeps conditions and records non blank reason`() {
        var state = add(ShelfFilterState.Initial, keywordZuo)

        state = accepted(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.MarkFailed("书架读取失败，请重试")),
        )
        assertTrue(state is ShelfFilterState.Failed)
        val failed = state as ShelfFilterState.Failed
        assertEquals("书架读取失败，请重试", failed.reason)
        assertEquals(1, failed.conditionCount)
        assertEquals(keywordZuo, failed.conditionOf(FilterDimension.KEYWORD))
    }

    @Test
    fun `blank failed reason rejects`() {
        val state = rejected(
            ShelfFilterReducer.reduce(ShelfFilterState.Initial, ShelfFilterEvent.MarkFailed("   ")),
            ShelfFilterRejectReason.FAILED_REASON_BLANK,
        )
        assertTrue(state.conditions.isEmpty())
    }

    @Test
    fun `adding condition after no result returns to filtered`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = accepted(ShelfFilterReducer.reduce(state, ShelfFilterEvent.MarkNoResult))
        assertTrue(state is ShelfFilterState.NoResult)

        state = add(state, stateUnread)
        assertTrue(state is ShelfFilterState.Filtered)
        assertEquals(2, state.conditionCount)
    }

    // ─────────────────────────── 条件非法 ───────────────────────────

    @Test
    fun `inverted time range lands invalid state and keeps prior conditions`() {
        var state = add(ShelfFilterState.Initial, groupA)
        val inverted = ShelfFilterCondition.TimeRangeCondition(ShelfTimeRange(2000L, 1000L))

        state = rejected(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.AddCondition(inverted)),
            ShelfFilterRejectReason.INVALID_CONDITION,
        )
        assertTrue(state is ShelfFilterState.Invalid)
        val invalid = state as ShelfFilterState.Invalid
        assertEquals(FilterInvalidReason.INVALID_TIME_RANGE, invalid.reason)
        assertEquals(inverted, invalid.rejected)
        assertEquals(1, invalid.conditionCount)
        assertEquals(groupA, invalid.conditionOf(FilterDimension.GROUP))
        assertEquals(ShelfFilterSortKey.LAST_READ, invalid.sortKey)
    }

    @Test
    fun `blank group key rejects as invalid condition`() {
        val blankGroup = ShelfFilterCondition.GroupCondition("  ")
        val state = rejected(
            ShelfFilterReducer.reduce(ShelfFilterState.Initial, ShelfFilterEvent.AddCondition(blankGroup)),
            ShelfFilterRejectReason.INVALID_CONDITION,
        )
        assertTrue(state is ShelfFilterState.Invalid)
        val invalid = state as ShelfFilterState.Invalid
        assertEquals(FilterInvalidReason.BLANK_GROUP_KEY, invalid.reason)
        assertTrue(invalid.conditions.isEmpty())
    }

    @Test
    fun `blank keyword is treated as unconditional and does not add condition`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, ShelfFilterCondition.KeywordCondition("   "))
        assertEquals(1, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
        assertFalse(state.conditions.any { it.dimension == FilterDimension.KEYWORD })
    }

    @Test
    fun `blank keyword from initial stays unfiltered`() {
        val state = add(ShelfFilterState.Initial, ShelfFilterCondition.KeywordCondition(""))
        assertTrue(state is ShelfFilterState.Unfiltered)
        assertTrue(state.conditions.isEmpty())
    }

    @Test
    fun `empty time range is treated as unconditional`() {
        val emptyRange = ShelfFilterCondition.TimeRangeCondition(ShelfTimeRange(null, null))
        val state = add(ShelfFilterState.Initial, emptyRange)
        assertTrue(state is ShelfFilterState.Unfiltered)
        assertTrue(state.conditions.isEmpty())
    }

    // ─────────────────────────── 上限闸口 ───────────────────────────

    @Test
    fun `fifth condition beyond cap is rejected and state unchanged`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, stateUnread)
        state = add(state, keywordZuo)
        state = add(state, rangeRecent)
        assertEquals(ShelfFilterState.MAX_ACTIVE_CONDITIONS, state.conditionCount)

        state = rejected(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.AddCondition(groupB)),
            ShelfFilterRejectReason.TOO_MANY_CONDITIONS,
        )
        assertEquals(ShelfFilterState.MAX_ACTIVE_CONDITIONS, state.conditionCount)
        assertFalse(state.conditions.contains(groupB))
    }

    // ─────────────────────────── 排序选择 ───────────────────────────

    @Test
    fun `switch sort key keeps conditions intact`() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, keywordZuo)

        state = accepted(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.SelectSortKey(ShelfFilterSortKey.TITLE)),
        )
        assertTrue(state is ShelfFilterState.Filtered)
        assertEquals(ShelfFilterSortKey.TITLE, state.sortKey)
        assertEquals(2, state.conditionCount)
        assertTrue(state.conditions.contains(groupA))
        assertTrue(state.conditions.contains(keywordZuo))
    }

    @Test
    fun `switch sort order keeps conditions and order is mutually exclusive`() {
        var state = add(ShelfFilterState.Initial, groupA)

        state = accepted(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.SetSortOrder(SortOrder.ASC)),
        )
        assertEquals(SortOrder.ASC, state.sortOrder)
        assertEquals(1, state.conditionCount)

        state = accepted(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.SetSortOrder(SortOrder.DESC)),
        )
        assertEquals(SortOrder.DESC, state.sortOrder)
        assertEquals(1, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
    }

    @Test
    fun `sort switch on no result state preserves conditions and outcome`() {
        var state = add(ShelfFilterState.Initial, stateReading)
        state = accepted(ShelfFilterReducer.reduce(state, ShelfFilterEvent.MarkNoResult))

        state = accepted(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.SelectSortKey(ShelfFilterSortKey.PROGRESS)),
        )
        assertTrue(state is ShelfFilterState.NoResult)
        assertEquals(ShelfFilterSortKey.PROGRESS, state.sortKey)
        assertEquals(1, state.conditionCount)
        assertEquals(stateReading, state.conditionOf(FilterDimension.READING_STATE))
    }

    // ─────────────────────────── 恢复态 ───────────────────────────

    @Test
    fun `restore snapshot keeps conditions and sort choice`() {
        var prior = add(ShelfFilterState.Initial, groupA)
        prior = add(prior, rangeRecent)
        prior = accepted(
            ShelfFilterReducer.reduce(prior, ShelfFilterEvent.SelectSortKey(ShelfFilterSortKey.ADDED_TIME)),
        )
        prior = accepted(
            ShelfFilterReducer.reduce(prior, ShelfFilterEvent.SetSortOrder(SortOrder.ASC)),
        )

        val restored = accepted(
            ShelfFilterReducer.reduce(ShelfFilterState.Initial, ShelfFilterEvent.RestoreSnapshot(prior)),
        )
        assertEquals(prior.conditionCount, restored.conditionCount)
        assertEquals(prior.conditions, restored.conditions)
        assertEquals(ShelfFilterSortKey.ADDED_TIME, restored.sortKey)
        assertEquals(SortOrder.ASC, restored.sortOrder)
    }

    @Test
    fun `restore snapshot of invalid state preserves invalid branch`() {
        val invalid = ShelfFilterState.Invalid(
            reason = FilterInvalidReason.INVALID_TIME_RANGE,
            rejected = rangeRecent,
            conditions = setOf(groupA),
            sortKey = ShelfFilterSortKey.TITLE,
            sortOrder = SortOrder.ASC,
        )
        val restored = accepted(
            ShelfFilterReducer.reduce(ShelfFilterState.Initial, ShelfFilterEvent.RestoreSnapshot(invalid)),
        )
        assertTrue(restored is ShelfFilterState.Invalid)
        assertEquals(FilterInvalidReason.INVALID_TIME_RANGE, (restored as ShelfFilterState.Invalid).reason)
        assertEquals(setOf(groupA), restored.conditions)
    }

    // ─────────────────────────── 序列边界 ───────────────────────────

    @Test
    fun `empty event sequence leaves initial state unchanged`() {
        val state = ShelfFilterReducer.reduceAll(ShelfFilterState.Initial, emptyList())
        assertEquals(ShelfFilterState.Initial, state)
    }

    @Test
    fun `rejected event does not mutate state for subsequent events`() {
        var state = ShelfFilterState.Initial
        state = rejected(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.MarkFailed("   ")),
            ShelfFilterRejectReason.FAILED_REASON_BLANK,
        )
        assertTrue(state is ShelfFilterState.Unfiltered)
        state = add(state, groupA)
        assertEquals(1, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
    }
}
