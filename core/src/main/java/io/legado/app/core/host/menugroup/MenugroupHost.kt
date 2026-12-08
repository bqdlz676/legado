package io.legado.app.core.host.menugroup

/**
 * 菜单分组状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点：
 * - 固定分组序：复制 → 笔记 → 翻译 → 更多；空可见分组整组省略；
 * - 单组可见项数超过 capacity 自动折叠；折叠标记可由切换事件显式翻转；
 * - 空 id 条目丢弃并记降级；禁用条目不进任何分组；
 * - 四态：Ready / Degraded（有非法条目被丢）/ Empty（无可见项）/ Failed（上下文缺失）。
 */
class MenugroupHost {

    /** 当前分组快照（不可变，外部只读）。 */
    var state: GroupState = GroupState(emptyList(), emptyList())
        private set

    /** 宿主显式状态。 */
    var stage: GroupStage = GroupStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GroupMark = GroupMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: MenugroupStats = MenugroupStats.Empty
        private set

    private var items: List<GroupItem> = emptyList()
    private var capacity: Int = 3
    private var collapseOverride: Map<GroupDomain, Boolean> = emptyMap()

    /**
     * 事件入口。
     * 为什么分组归一、容量折叠与禁用剔除收口在本入口：固定分组序、空 id 丢弃与折叠翻转只随本入口推进，
     * 外部不就地改分组条目，保证同一批条目重复迁移四态结论一致，复位只清分组而累计台账不清零。
     */
    fun dispatch(event: GroupEvent): GroupState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GroupEvent.ItemsReady -> onItemsReady(event.items, event.capacity)
            is GroupEvent.ToggleCollapse -> onToggleCollapse(event.domain)
            is GroupEvent.ItemsMissing -> onItemsMissing(event.reason)
            GroupEvent.Reset -> onReset()
        }
    }

    private fun onItemsReady(raw: List<GroupItem>, capacity: Int): GroupState {
        val badCapacity = capacity <= 0
        val blankIds = raw.count { it.id.isBlank() }
        val valid = raw.filter { it.id.isNotBlank() }
        this.items = valid
        this.capacity = capacity
        collapseOverride = emptyMap()

        val groups = GroupDomain.values().map { domain ->
            val ids = valid.filter { it.enabled && it.domain == domain }.map { it.id }
            val autoCollapsed = ids.size > capacity
            GroupEntry(domain = domain, visibleIds = ids, collapsed = autoCollapsed)
        }.filter { it.visibleIds.isNotEmpty() }

        val degraded = badCapacity || blankIds > 0
        stats = stats.copy(
            invalidCount = stats.invalidCount + blankIds,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
        )

        when {
            groups.isEmpty() -> {
                stage = GroupStage.Empty
                lastMark = GroupMark.PLAIN
                reason = ""
            }
            degraded -> {
                stage = GroupStage.Degraded
                lastMark = GroupMark.DEGRADED
                reason = ""
            }
            else -> {
                stage = GroupStage.Ready
                lastMark = GroupMark.PLAIN
                reason = ""
            }
        }
        publish(groups)
        return state
    }

    private fun onToggleCollapse(domain: GroupDomain): GroupState {
        val present = state.groups.any { it.domain == domain }
        if (!present) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = GroupMark.INVALID
            reason = ""
            return state
        }
        val current = state.groups.first { it.domain == domain }.collapsed
        collapseOverride = collapseOverride + (domain to !current)
        val groups = state.groups.map { entry ->
            if (entry.domain == domain) entry.copy(collapsed = !current) else entry
        }
        lastMark = GroupMark.PLAIN
        reason = ""
        publish(groups)
        return state
    }

    private fun onItemsMissing(reason: String): GroupState {
        items = emptyList()
        collapseOverride = emptyMap()
        stage = GroupStage.Failed
        this.reason = reason
        lastMark = GroupMark.INVALID
        publish(emptyList())
        return state
    }

    private fun onReset(): GroupState {
        if (stage == GroupStage.Empty) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            lastMark = GroupMark.INVALID
            return state
        }
        items = emptyList()
        collapseOverride = emptyMap()
        stage = GroupStage.Empty
        reason = ""
        lastMark = GroupMark.PLAIN
        publish(emptyList())
        return state
    }

    private fun publish(groups: List<GroupEntry>) {
        state = GroupState(groups = groups, allItems = items)
    }
}
