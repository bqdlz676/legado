package io.legado.app.ui.main

/**
 * WB14 · 书架筛选与排序事件：状态机唯一入口。
 *
 * UI / 宿主只发事件、不直接改 [ShelfFilterState]；事件分条件（叠加 / 单项清除 / 清空）、
 * 结果上报（无结果 / 失败）、排序（换键 / 换向）与恢复四组。归约器纯函数，不碰平台 /
 * 网络 / Compose。
 */
sealed interface ShelfFilterEvent {

    /** 叠加一条条件；重复同值幂等，同维度异值作为另一选项叠加，总条数超上限显式拒绝。 */
    data class AddCondition(val condition: ShelfFilterCondition) : ShelfFilterEvent

    /** 单项清除：按维度摘掉已生效条件；维度缺失时幂等放行，不报错。 */
    data class RemoveCondition(val dimension: FilterDimension) : ShelfFilterEvent

    /** 清空全条件：条件集归零并回未筛选态；排序选择保留。 */
    object ClearAll : ShelfFilterEvent

    /** 宿主上报：当前条件集检索无结果；未筛选态下禁止上报无结果。 */
    object MarkNoResult : ShelfFilterEvent

    /** 宿主上报：检索 / 读取失败；[reason] 空白视为非法事件，显式拒绝。 */
    data class MarkFailed(val reason: String) : ShelfFilterEvent

    /** 切换排序键：条件集与当前结果态保留，只换键。 */
    data class SelectSortKey(val key: ShelfFilterSortKey) : ShelfFilterEvent

    /** 切换排序方向：升降序单值互斥，条件集保留。 */
    data class SetSortOrder(val order: SortOrder) : ShelfFilterEvent

    /** 配置变更 / 进程重建恢复：整快照回填，条件与排序沿用快照。 */
    data class RestoreSnapshot(val snapshot: ShelfFilterState) : ShelfFilterEvent
}

/**
 * 拒绝原因：每条边界分支显式登记，禁静默吞事件、禁默认放行。
 */
enum class ShelfFilterRejectReason {

    /** 在册条件已达 [ShelfFilterState.MAX_ACTIVE_CONDITIONS]，新条件被拒。 */
    TOO_MANY_CONDITIONS,

    /** 条件未通过合法性校验；状态落 [ShelfFilterState.Invalid] 并携带原因码。 */
    INVALID_CONDITION,

    /** 未筛选（空条件集）态下上报无结果，无结果只对已筛选条件有意义。 */
    NO_RESULT_WHEN_UNFILTERED,

    /** 失败原因为空白，无法落日志 / 展示。 */
    FAILED_REASON_BLANK,
}

/**
 * 归约结果：接受携带新态；拒绝携带原因与原样（或仅登记边界后的）状态。
 *
 * 边界不返 null：调用方按 [Accepted] / [Rejected] 两态穷尽处理。
 */
sealed class ShelfFilterResult {

    /** 事件被接受，[state] 为归约后的新快照。 */
    data class Accepted(val state: ShelfFilterState) : ShelfFilterResult()

    /** 事件被显式拒绝；[reason] 记录拒绝原因，[state] 为拒绝后快照。 */
    data class Rejected(val reason: ShelfFilterRejectReason, val state: ShelfFilterState) :
        ShelfFilterResult()
}

/**
 * 书架筛选与排序归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 条件按值去重：重复同值幂等；同维度异值作为另一选项叠加；总条数超上限拒绝；
 *  - 关键字空白 / 空时间区间视为无条件，剔除对应维度后按剩余条件派生；
 *  - 条件非法（时间倒置 / 分组键空白）不落条件集，落 [ShelfFilterState.Invalid]；
 *  - 排序键 / 方向切换保持条件集与结果态；清空全条件回未筛选，排序选择不丢；
 *  - 非法事件一律 [ShelfFilterResult.Rejected]，状态不做静默降级。
 */
object ShelfFilterReducer {

    /**
     * 纯函数归约：[state] + [event] → 结果；不碰平台 / 网络 / Compose，不抛业务异常。
     */
    fun reduce(state: ShelfFilterState, event: ShelfFilterEvent): ShelfFilterResult = when (event) {
        is ShelfFilterEvent.AddCondition -> addCondition(state, event)
        is ShelfFilterEvent.RemoveCondition -> removeCondition(state, event.dimension)
        ShelfFilterEvent.ClearAll -> clearAll(state)
        ShelfFilterEvent.MarkNoResult -> markNoResult(state)
        is ShelfFilterEvent.MarkFailed -> markFailed(state, event.reason)
        is ShelfFilterEvent.SelectSortKey -> ShelfFilterResult.Accepted(retarget(state, key = event.key))
        is ShelfFilterEvent.SetSortOrder -> ShelfFilterResult.Accepted(retarget(state, order = event.order))
        is ShelfFilterEvent.RestoreSnapshot -> ShelfFilterResult.Accepted(event.snapshot)
    }

    /**
     * 顺序归约一串事件：被拒绝的事件不改变状态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun reduceAll(initial: ShelfFilterState, events: List<ShelfFilterEvent>): ShelfFilterState {
        var current = initial
        for (event in events) {
            current = when (val result = reduce(current, event)) {
                is ShelfFilterResult.Accepted -> result.state
                is ShelfFilterResult.Rejected -> result.state
            }
        }
        return current
    }

    /** 叠加条件：先剔无条件项，再校验合法性，最后按值去重 / 上限闸口归约。 */
    private fun addCondition(
        state: ShelfFilterState,
        event: ShelfFilterEvent.AddCondition,
    ): ShelfFilterResult {
        val condition = event.condition

        // 空白关键字 / 空时间区间视为无条件：剔除对应维度后按剩余条件派生。
        if (isUnconditional(condition)) {
            val remaining = state.conditions.filterNot { it.dimension == condition.dimension }
            return ShelfFilterResult.Accepted(derive(remaining.toSet(), state))
        }

        val invalidReason = validate(condition)
        if (invalidReason != null) {
            val invalid = ShelfFilterState.Invalid(
                reason = invalidReason,
                rejected = condition,
                conditions = state.conditions,
                sortKey = state.sortKey,
                sortOrder = state.sortOrder,
            )
            return ShelfFilterResult.Rejected(ShelfFilterRejectReason.INVALID_CONDITION, invalid)
        }

        if (condition in state.conditions) {
            // 幂等：重复同值叠加，状态不改变。
            return ShelfFilterResult.Accepted(state)
        }
        if (state.conditions.size >= ShelfFilterState.MAX_ACTIVE_CONDITIONS) {
            return ShelfFilterResult.Rejected(ShelfFilterRejectReason.TOO_MANY_CONDITIONS, state)
        }
        val added = state.conditions + condition
        return ShelfFilterResult.Accepted(derive(added, state))
    }

    /** 单项清除：维度缺失幂等放行；摘掉后条件集归零则回未筛选态。 */
    private fun removeCondition(
        state: ShelfFilterState,
        dimension: FilterDimension,
    ): ShelfFilterResult {
        if (state.conditionOf(dimension) == null) {
            return ShelfFilterResult.Accepted(state)
        }
        val remaining = state.conditions.filterNot { it.dimension == dimension }.toSet()
        return ShelfFilterResult.Accepted(derive(remaining, state))
    }

    /** 清空全条件：回未筛选态，排序键与方向保留；本就未筛选时幂等放行。 */
    private fun clearAll(state: ShelfFilterState): ShelfFilterResult {
        if (state.conditions.isEmpty()) {
            return ShelfFilterResult.Accepted(state)
        }
        return ShelfFilterResult.Accepted(
            ShelfFilterState.Unfiltered(sortKey = state.sortKey, sortOrder = state.sortOrder),
        )
    }

    /** 无结果只对非空条件集有意义；空条件集上报无结果显式拒绝。 */
    private fun markNoResult(state: ShelfFilterState): ShelfFilterResult {
        if (state.conditions.isEmpty()) {
            return ShelfFilterResult.Rejected(ShelfFilterRejectReason.NO_RESULT_WHEN_UNFILTERED, state)
        }
        return ShelfFilterResult.Accepted(
            ShelfFilterState.NoResult(
                conditions = state.conditions,
                sortKey = state.sortKey,
                sortOrder = state.sortOrder,
            ),
        )
    }

    /** 失败上报：原因空白拒绝；非空则落失败态，条件与排序原样保留。 */
    private fun markFailed(state: ShelfFilterState, reason: String): ShelfFilterResult {
        if (reason.isBlank()) {
            return ShelfFilterResult.Rejected(ShelfFilterRejectReason.FAILED_REASON_BLANK, state)
        }
        return ShelfFilterResult.Accepted(
            ShelfFilterState.Failed(
                reason = reason,
                conditions = state.conditions,
                sortKey = state.sortKey,
                sortOrder = state.sortOrder,
            ),
        )
    }

    /**
     * 条件合法性校验：返回原因码；合法返回 null。
     *
     * 关键字空白 / 空区间在 [isUnconditional] 已按无条件剔除，不走本校验。
     */
    private fun validate(condition: ShelfFilterCondition): FilterInvalidReason? = when (condition) {
        is ShelfFilterCondition.GroupCondition ->
            if (condition.groupKey.isBlank()) FilterInvalidReason.BLANK_GROUP_KEY else null

        is ShelfFilterCondition.ReadingStateCondition -> null

        is ShelfFilterCondition.KeywordCondition -> null

        is ShelfFilterCondition.TimeRangeCondition -> {
            val since = condition.range.sinceMs
            val until = condition.range.untilMs
            if (since != null && until != null && since > until) {
                FilterInvalidReason.INVALID_TIME_RANGE
            } else {
                null
            }
        }
    }

    /** 是否视为无条件：空白关键字、两侧皆空的时间区间剔除出条件集。 */
    private fun isUnconditional(condition: ShelfFilterCondition): Boolean = when (condition) {
        is ShelfFilterCondition.KeywordCondition -> condition.keyword.isBlank()
        is ShelfFilterCondition.TimeRangeCondition ->
            condition.range.sinceMs == null && condition.range.untilMs == null

        is ShelfFilterCondition.GroupCondition,
        is ShelfFilterCondition.ReadingStateCondition -> false
    }

    /**
     * 按条件集派生结果态：空集回未筛选，非空落已筛选；排序选择沿用 [state]。
     *
     * 从无结果 / 非法 / 失败态改条件时，新鲜派生到已筛选态，不陈旧挂着边界结果。
     */
    private fun derive(
        conditions: Set<ShelfFilterCondition>,
        state: ShelfFilterState,
    ): ShelfFilterState = if (conditions.isEmpty()) {
        ShelfFilterState.Unfiltered(sortKey = state.sortKey, sortOrder = state.sortOrder)
    } else {
        ShelfFilterState.Filtered(
            conditions = conditions,
            sortKey = state.sortKey,
            sortOrder = state.sortOrder,
        )
    }

    /** 换排序键 / 方向：保留条件集与当前结果态，仅更新排序选择。 */
    private fun retarget(
        state: ShelfFilterState,
        key: ShelfFilterSortKey? = null,
        order: SortOrder? = null,
    ): ShelfFilterState {
        val nextKey = key ?: state.sortKey
        val nextOrder = order ?: state.sortOrder
        return when (state) {
            is ShelfFilterState.Unfiltered ->
                state.copy(sortKey = nextKey, sortOrder = nextOrder)

            is ShelfFilterState.Filtered ->
                state.copy(sortKey = nextKey, sortOrder = nextOrder)

            is ShelfFilterState.NoResult ->
                state.copy(sortKey = nextKey, sortOrder = nextOrder)

            is ShelfFilterState.Invalid ->
                state.copy(sortKey = nextKey, sortOrder = nextOrder)

            is ShelfFilterState.Failed ->
                state.copy(sortKey = nextKey, sortOrder = nextOrder)
        }
    }
}
