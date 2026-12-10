package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架筛选与排序状态机回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / Compose 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [ShelfFilterState] / [ShelfFilterReducer] 既有公开入口
 * 尚未被 [ShelfFilterReducerTest] 按行号钉死的分支逐条补钉：每条断言注释标注被 pin 的源码文件与
 * 行号；阈值沿用既有实现，不新增口径。
 *
 * 〔与既有测试分工〕条件叠加 / 清除 / 清空、无结果 / 失败 / 非法三态、超上限拒绝、空白关键字与空区间
 * 剔除、重复幂等、恢复态保留等主路径已由 [ShelfFilterReducerTest] 覆盖；本件只补：默认常量钉值、
 * 排序键名解析口径、维度查询缺省、单侧时间区间放行、末条清除回未筛选、失败态换排序键留态、
 * 非法态改条件新鲜派生、失败文案留白放行、空序列边界。
 */
class MainPinShelfFilterContractTest {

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

    private val groupA = ShelfFilterCondition.GroupCondition("春秋组")
    private val keywordZuo = ShelfFilterCondition.KeywordCondition("左传")

    // ---- 默认常量钉值 ----

    /** 条件上限 4、默认排序键最近阅读、默认方向降序、初始态未筛选；沿用既有实现，不新增口径。 */
    @Test
    fun pin_defaultConstantsAndInitial() {
        // ShelfFilterState.kt:254 MAX_ACTIVE_CONDITIONS = 4（兜底取值，规格切片-10 未给条数上限）
        assertEquals(4, ShelfFilterState.MAX_ACTIVE_CONDITIONS)
        // ShelfFilterState.kt:257 DEFAULT_SORT_KEY = LAST_READ
        assertEquals(ShelfFilterSortKey.LAST_READ, ShelfFilterState.DEFAULT_SORT_KEY)
        // ShelfFilterState.kt:260 DEFAULT_SORT_ORDER = DESC
        assertEquals(SortOrder.DESC, ShelfFilterState.DEFAULT_SORT_ORDER)
        // ShelfFilterState.kt:263 Initial = Unfiltered()
        val initial = ShelfFilterState.Initial
        assertTrue(initial is ShelfFilterState.Unfiltered)
        assertTrue(initial.conditions.isEmpty())
    }

    // ---- 排序键名解析口径 ----

    /** fromName 按枚举名大小写敏感精确匹配；未知名 / 小写 / null 返回 null，不做别名兜底。 */
    @Test
    fun pin_sortKeyFromNameExactCaseSensitive() {
        // ShelfFilterState.kt:127-128 values().firstOrNull { it.name == name }
        assertEquals(ShelfFilterSortKey.LAST_READ, ShelfFilterSortKey.fromName("LAST_READ"))
        assertEquals(ShelfFilterSortKey.AUTHOR, ShelfFilterSortKey.fromName("AUTHOR"))
        assertNull(ShelfFilterSortKey.fromName("last_read"))
        assertNull(ShelfFilterSortKey.fromName("Author"))
        assertNull(ShelfFilterSortKey.fromName("NOPE_KEY"))
        assertNull(ShelfFilterSortKey.fromName(null))
    }

    // ---- 维度查询缺省 ----

    /** 未在册维度 conditionOf 返回 null；在册维度返回该条件。 */
    @Test
    fun pin_conditionOfAbsentDimensionReturnsNull() {
        // ShelfFilterState.kt:267-268 conditionOf：conditions.firstOrNull { it.dimension == dimension }
        val state = add(ShelfFilterState.Initial, groupA)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
        assertNull(state.conditionOf(FilterDimension.READING_STATE))
        assertNull(state.conditionOf(FilterDimension.KEYWORD))
        assertNull(state.conditionOf(FilterDimension.TIME_RANGE))
    }

    // ---- 单侧时间区间放行 ----

    /** 只设起点 / 只设终点的区间属合法条件；两侧皆空才按无条件剔除。 */
    @Test
    fun pin_oneSidedTimeRangeAccepted() {
        // ShelfFilterReducer.kt:226-227 isUnconditional：since 与 until 同时为 null 才剔除
        val leftOnly = ShelfFilterCondition.TimeRangeCondition(ShelfTimeRange(1000L, null))
        val rightOnly = ShelfFilterCondition.TimeRangeCondition(ShelfTimeRange(null, 2000L))

        val first = add(ShelfFilterState.Initial, leftOnly)
        assertEquals(1, first.conditionCount)
        assertEquals(leftOnly, first.conditionOf(FilterDimension.TIME_RANGE))

        val second = add(first, rightOnly)
        assertEquals(2, second.conditionCount)
        // ShelfFilterReducer.kt:213-215 validate：仅两侧皆非空且 since > until 才判倒置
        assertTrue(second.conditions.contains(rightOnly))
    }

    // ---- 末条清除回未筛选 ----

    /** 摘掉唯一在册条件后条件集归零，派生回未筛选态，排序选择保留。 */
    @Test
    fun pin_removeLastConditionDerivesUnfilteredKeepingSort() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = accepted(
            ShelfFilterReducer.reduce(
                state,
                ShelfFilterEvent.SelectSortKey(ShelfFilterSortKey.AUTHOR),
            ),
        )
        state = accepted(
            ShelfFilterReducer.reduce(
                state,
                ShelfFilterEvent.RemoveCondition(FilterDimension.GROUP),
            ),
        )
        // ShelfFilterReducer.kt:156-157 摘除后 derive；:241-242 空集 → Unfiltered(sortKey, sortOrder)
        assertTrue(state is ShelfFilterState.Unfiltered)
        assertTrue(state.conditions.isEmpty())
        assertEquals(ShelfFilterSortKey.AUTHOR, state.sortKey)
    }

    // ---- 失败态换排序键留态 ----

    /** 失败上报后切换排序键，Failed 态与已保留条件原样保留，只更新排序选择。 */
    @Test
    fun pin_sortSwitchOnFailedStatePreservesFailedAndConditions() {
        var state = add(ShelfFilterState.Initial, keywordZuo)
        state = accepted(
            ShelfFilterReducer.reduce(state, ShelfFilterEvent.MarkFailed("书架读取失败，请重试")),
        )
        assertTrue(state is ShelfFilterState.Failed)

        state = accepted(
            ShelfFilterReducer.reduce(
                state,
                ShelfFilterEvent.SelectSortKey(ShelfFilterSortKey.PROGRESS),
            ),
        )
        // ShelfFilterReducer.kt:272-273 retarget Failed 分支：Failed.copy(sortKey, sortOrder)
        assertTrue(state is ShelfFilterState.Failed)
        assertEquals(ShelfFilterSortKey.PROGRESS, state.sortKey)
        assertEquals(1, state.conditionCount)
        assertEquals(keywordZuo, state.conditionOf(FilterDimension.KEYWORD))
    }

    // ---- 非法态改条件新鲜派生 ----

    /** 条件非法落 Invalid 后，再叠加合法条件按新鲜条件集派生回 Filtered，不陈旧挂着边界结果。 */
    @Test
    fun pin_addAfterInvalidDerivesFreshFiltered() {
        val inverted = ShelfFilterCondition.TimeRangeCondition(ShelfTimeRange(2000L, 1000L))
        val invalid = rejected(
            ShelfFilterReducer.reduce(
                ShelfFilterState.Initial,
                ShelfFilterEvent.AddCondition(inverted),
            ),
            ShelfFilterRejectReason.INVALID_CONDITION,
        )
        assertTrue(invalid is ShelfFilterState.Invalid)

        val state = add(invalid, groupA)
        // ShelfFilterReducer.kt:238-249 derive：非空集 → Filtered(conditions, sortKey, sortOrder)
        assertTrue(state is ShelfFilterState.Filtered)
        assertEquals(1, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
    }

    // ---- 失败文案留白放行 ----

    /** 失败原因首尾带空白但非纯空白即合法；仅纯空白（isBlank）拒绝。 */
    @Test
    fun pin_failedReasonWithSurroundingSpacesAccepted() {
        // ShelfFilterReducer.kt:186-187 reason.isBlank() 才落 FAILED_REASON_BLANK
        val state = accepted(
            ShelfFilterReducer.reduce(
                ShelfFilterState.Initial,
                ShelfFilterEvent.MarkFailed("  书架读取失败，请重试  "),
            ),
        )
        assertTrue(state is ShelfFilterState.Failed)
        val failed = state as ShelfFilterState.Failed
        assertEquals("  书架读取失败，请重试  ", failed.reason)
    }

    // ---- 空白关键字剔除同维度 ----

    /** 已有在册关键字时再叠空白关键字，关键字维度被剔出条件集，其余条件保留。 */
    @Test
    fun pin_blankKeywordRemovesExistingKeywordDimension() {
        var state = add(ShelfFilterState.Initial, groupA)
        state = add(state, keywordZuo)
        assertEquals(2, state.conditionCount)

        state = add(state, ShelfFilterCondition.KeywordCondition("   "))
        // ShelfFilterReducer.kt:120-123 isUnconditional 命中 → filterNot 同维度后 derive
        assertEquals(1, state.conditionCount)
        assertEquals(groupA, state.conditionOf(FilterDimension.GROUP))
        assertNull(state.conditionOf(FilterDimension.KEYWORD))
    }

    // ---- 空序列边界 ----

    /** 空事件序列原样返回初始态，便于宿主回放事件日志。 */
    @Test
    fun pin_emptyEventSequenceReturnsInitial() {
        // ShelfFilterReducer.kt:101-109 reduceAll：空循环不改动 current
        val state = ShelfFilterReducer.reduceAll(ShelfFilterState.Initial, emptyList())
        assertEquals(ShelfFilterState.Initial, state)
        assertTrue(state is ShelfFilterState.Unfiltered)
    }
}
