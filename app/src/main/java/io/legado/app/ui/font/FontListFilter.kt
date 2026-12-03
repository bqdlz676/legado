package io.legado.app.ui.font

/**
 * 字体列表筛选器（WB48）：纯函数状态机，不读文件系统、不碰 Android、不读全局状态。
 *
 * 筛选口径：
 *  - 来源多选：集合内多来源之间为 OR；空集表示不限来源；
 *  - 可用性单选：不限 / 仅可用 / 仅不可用，互斥；同时勾选「仅可用」与「仅不可用」判冲突拒绝；
 *  - 体积上限单选：≤1MB / ≤2MB / 不限；未知档位在恢复路径按非法快照回落；
 *  - 跨维度组合：来源、可用性、体积三类条件之间为 AND；
 *  - 保序：命中条目按输入原序保留，不做任何重排；
 *  - 无条件：来源不限 + 可用性不限 + 体积不限，等价于展示全部；
 *  - 幂等：同一组输入重复筛选，产出状态与条目序列完全一致；
 *  - 边界：零命中落 [FontListFilterState.EmptyResult]；非法条件落 [FontListFilterState.Rejected]；
 *    记忆快照非法回落 [FontListFilterState.All] 并标 [FontListFilterState.All.restoredFallback]。
 */
object FontListFilter {

    /**
     * 状态迁移主入口：按事件在既有状态上推进，返回新的不可变状态。
     *
     * @param state 当前状态（首次筛选可传任意占位状态，迁移结果由事件决定）。
     * @param event 筛选 / 恢复事件，见 [FontListFilterEvent]。
     * @return 迁移后的显式分型状态；非法输入不抛异常、不返回 null。
     */
    fun reduce(
        state: FontListFilterState,
        event: FontListFilterEvent,
    ): FontListFilterState = when (event) {
        is FontListFilterEvent.FilterRequested -> apply(event.items, event.query)
        is FontListFilterEvent.RestoreRequested -> restore(event.items, event.snapshot)
    }

    /**
     * 新鲜筛选：先校验条目与查询，合法后按条件落「全部 / 已筛选 / 结果为空」分支。
     *
     * @param items 待筛选条目。
     * @param query 原始查询。
     * @return 筛选后的状态；条件冲突或入参非法落 [FontListFilterState.Rejected]。
     */
    fun apply(
        items: List<FontListItem>,
        query: FilterQuery,
    ): FontListFilterState {
        validateItems(items)?.let { return it }
        val tier = resolveTier(query.sizeTierName) ?: return FontListFilterState.Rejected(
            reason = FilterRejectReason.INVALID_SIZE_TIER,
            detail = "体积上限档「${query.sizeTierName}」无法映射到已知档位（≤1MB / ≤2MB / 不限），交调用方修正筛选面板取值。",
            query = query,
        )
        validateQuery(query)?.let { return it }

        val condition = FilterCondition(
            sources = query.sources,
            availability = availabilityOf(query.onlyAvailable, query.onlyUnavailable),
            sizeTier = tier,
        )
        return present(items, condition, restoredFallback = false)
    }

    /**
     * 记忆恢复：解析留存快照；解析合法则按还原条件筛选，解析非法回落全部并标回落。
     *
     * @param items 待筛选条目。
     * @param snapshot 记忆快照。
     * @return 还原后的状态；条目非法落 [FontListFilterState.Rejected]，快照非法落回落 [FontListFilterState.All]。
     */
    fun restore(
        items: List<FontListItem>,
        snapshot: FilterSnapshot,
    ): FontListFilterState {
        validateItems(items)?.let { return it }

        val condition = parseSnapshot(snapshot)
            ?: return FontListFilterState.All(
                totalCount = items.size,
                items = items,
                restoredFallback = true,
            )
        return present(items, condition, restoredFallback = false)
    }

    /**
     * 按生效条件分组落态：无条件落全部；命中非空落已筛选；零命中落结果为空。
     *
     * @param items 已校验条目。
     * @param condition 已校验生效条件。
     * @param restoredFallback 是否回落进入，透传给 [FontListFilterState.All]。
     */
    private fun present(
        items: List<FontListItem>,
        condition: FilterCondition,
        restoredFallback: Boolean,
    ): FontListFilterState {
        if (condition.isUnconditional) {
            return FontListFilterState.All(
                totalCount = items.size,
                items = items,
                restoredFallback = restoredFallback,
            )
        }

        val hits = items.filter { matches(it, condition) }
        return if (hits.isEmpty()) {
            FontListFilterState.EmptyResult(condition = condition, totalCount = items.size)
        } else {
            FontListFilterState.Filtered(
                hitCount = hits.size,
                condition = condition,
                items = hits,
            )
        }
    }

    /** 单条目匹配：来源 OR、可用性、体积三类条件逐项 AND；不修改条目顺序。 */
    private fun matches(item: FontListItem, condition: FilterCondition): Boolean {
        val sourceOk = condition.sources.isEmpty() || item.source in condition.sources
        val availabilityOk = when (condition.availability) {
            AvailabilityFilter.ALL -> true
            AvailabilityFilter.ONLY_AVAILABLE -> item.available
            AvailabilityFilter.ONLY_UNAVAILABLE -> !item.available
        }
        val sizeOk = when (condition.sizeTier) {
            SizeTier.UNLIMITED -> true
            SizeTier.UP_TO_1MB -> item.bytes <= FontListFilterSpec.ONE_MB_BYTES
            SizeTier.UP_TO_2MB -> item.bytes <= FontListFilterSpec.TWO_MB_BYTES
        }
        return sourceOk && availabilityOk && sizeOk
    }

    /** 新鲜查询校验：可用性双选冲突落拒绝；其余维度枚举本身已闭合。 */
    private fun validateQuery(query: FilterQuery): FontListFilterState.Rejected? {
        if (query.onlyAvailable && query.onlyUnavailable) {
            return FontListFilterState.Rejected(
                reason = FilterRejectReason.CONFLICTING_AVAILABILITY,
                detail = "同时勾选「仅可用」与「仅不可用」：可用性条件互斥，交调用方清除其中一项。",
                query = query,
            )
        }
        return null
    }

    /** 条目校验：任一条目体积为负落拒绝；空集本身合法（落全部 / 空结果分支）。 */
    private fun validateItems(items: List<FontListItem>): FontListFilterState.Rejected? {
        val negative = items.firstOrNull { it.bytes < 0 } ?: return null
        return FontListFilterState.Rejected(
            reason = FilterRejectReason.NEGATIVE_ITEM_BYTES,
            detail = "条目「${negative.id}」体积 ${negative.bytes} 字节为负：字节计数不可为负，交调用方修正数据源。",
            query = null,
        )
    }

    /** 解析体积档枚举名；未知名称返回 null，由调用方落非法档位拒绝分支。 */
    private fun resolveTier(name: String): SizeTier? =
        runCatching { SizeTier.valueOf(name) }.getOrNull()

    /** 由双勾选标志推导可用性单选档；调用前已保证不同时为 true。 */
    private fun availabilityOf(
        onlyAvailable: Boolean,
        onlyUnavailable: Boolean,
    ): AvailabilityFilter = when {
        onlyAvailable -> AvailabilityFilter.ONLY_AVAILABLE
        onlyUnavailable -> AvailabilityFilter.ONLY_UNAVAILABLE
        else -> AvailabilityFilter.ALL
    }

    /**
     * 解析记忆快照：来源名 / 档位名映射不到已知枚举，或可用性双选冲突，一律返回 null 走回落。
     *
     * @return 解析后的生效条件；快照非法返回 null。
     */
    private fun parseSnapshot(snapshot: FilterSnapshot): FilterCondition? {
        if (snapshot.onlyAvailable && snapshot.onlyUnavailable) return null

        val sources = snapshot.sourceNames.mapNotNull { name ->
            runCatching { FontListSource.valueOf(name) }.getOrNull()
        }.toSet()
        if (sources.size != snapshot.sourceNames.size) return null

        val tier = runCatching { SizeTier.valueOf(snapshot.sizeTierName) }.getOrNull()
            ?: return null

        return FilterCondition(
            sources = sources,
            availability = availabilityOf(snapshot.onlyAvailable, snapshot.onlyUnavailable),
            sizeTier = tier,
        )
    }
}
