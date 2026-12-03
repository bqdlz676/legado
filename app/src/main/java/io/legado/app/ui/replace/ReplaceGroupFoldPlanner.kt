package io.legado.app.ui.replace

/**
 * 替换规则分组折叠纯函数规划器：合法性校验 → 分组归并 → 组序 / 组内序排定 → 折叠事件纯函数迁移。
 *
 * 为什么存在：把「规则按分组键分块、确定组与组的展示序、组内规则序、逐组展开 / 折叠与全量切换」
 * 从 ViewModel 抽成无状态纯函数——同一输入两次调用结论逐字段一致（幂等）；不联网、不读时钟、不持有可变状态、
 * 不回写输入条目，可在单测里逐分支推演。
 *
 * 〔排序口径〕
 * - 组间序：分组键字典序升序，稳定排列；不依赖哈希遍历序；
 * - 组内序：规则键字典序升序，同键不重复（重复在条目层面对分组键校验，规则键同组重复不并入本域）；
 * - 全展开 / 全折叠：规划态下逐组置标志；本就处于目标态时确定无迁移，原样返回；
 * - 空白组键 / 重复组键 / 空组 / 超组数 / 超规则数 / 切换目标不明：整批拒绝，带原因码与涉事组键，不静默合并、不部分放行。
 *
 * 〔纯度边界〕本件只算分组折叠与展开序；不编译正则、不执行正文替换、不改写文本，不接渲染高亮、持久化与 Compose。
 * 命中区间冲突归 [ReplaceRuleArbiter]（[ReplaceRuleConflictState]），执行顺序与依赖环归 [ReplaceOrderPlanner]
 * （[ReplaceOrderState]），命中预览归 [ReplacePreviewResolver]，跨章批量切块归 [ReplaceBatchPlanner]；
 * 本件不引用上述件的符号。
 */
object ReplaceGroupFoldPlanner {

    /**
     * 规划入口：纯函数，输入分组条目清单，输出已规划 / 拒绝之一的终端态；入参条目不被修改。
     *
     * @param entries 待折叠条目清单（只读）
     * @return [ReplaceGroupFoldState.Planned]（分组清单 + 组序 + 组内序 + 展开态）或
     *   [ReplaceGroupFoldState.Rejected]（原因码 + 涉事组键 / 实测数值）
     */
    fun plan(entries: List<ReplaceGroupFoldEntry>): ReplaceGroupFoldState {
        if (entries.isEmpty()) {
            return ReplaceGroupFoldState.Planned(
                groups = emptyList(),
                allExpanded = true,
                allCollapsed = true,
            )
        }

        val blank = rejectIfBlankGroupKey(entries)
        if (blank != null) return blank

        val duplicate = rejectIfDuplicateGroupKey(entries)
        if (duplicate != null) return duplicate

        val emptyGroup = rejectIfEmptyGroupMembers(entries)
        if (emptyGroup != null) return emptyGroup

        val tooManyGroups = rejectIfGroupCountExceeded(entries)
        if (tooManyGroups != null) return tooManyGroups

        val tooManyRules = rejectIfRuleCountExceeded(entries)
        if (tooManyRules != null) return tooManyRules

        val groups = entries
            .sortedBy { it.groupKey }
            .map { entry ->
                ReplaceFoldGroup(
                    groupKey = entry.groupKey,
                    rules = entry.rules.sortedBy { rule -> rule.key },
                    expanded = true,
                )
            }
        return ReplaceGroupFoldState.Planned(
            groups = groups,
            allExpanded = groups.all { it.expanded },
            allCollapsed = groups.none { it.expanded },
        )
    }

    /**
     * 事件迁移：纯函数；提交条目当场规划，全量 / 单组折叠切换在规划态上纯函数翻转，重置事件回到空基线态。
     *
     * @param state 当前状态
     * @param event 待处理事件
     * @return 迁移后的状态；纯函数，不修改入参状态对象
     */
    fun reduce(
        state: ReplaceGroupFoldState,
        event: ReplaceGroupFoldEvent,
    ): ReplaceGroupFoldState = when (event) {
        is ReplaceGroupFoldEvent.EntriesSubmitted -> plan(event.entries)
        ReplaceGroupFoldEvent.Reset -> ReplaceGroupFoldState.Planned(emptyList(), allExpanded = true, allCollapsed = true)
        is ReplaceGroupFoldEvent.ExpandAll -> expandAll(state)
        is ReplaceGroupFoldEvent.CollapseAll -> collapseAll(state)
        is ReplaceGroupFoldEvent.ToggleGroup -> toggleGroup(state, event.groupKey)
    }

    /** 空白组键：按条目输入顺序找首个全空白组键；无分组身份，不继续后续校验。 */
    private fun rejectIfBlankGroupKey(entries: List<ReplaceGroupFoldEntry>): ReplaceGroupFoldState.Rejected? {
        entries.forEach { entry ->
            if (entry.groupKey.isBlank()) {
                return ReplaceGroupFoldState.Rejected(
                    reason = ReplaceGroupFoldRejectReason.BLANK_GROUP_KEY,
                    detail = "分组键为空白，无分组身份，整批拒绝",
                    offendingGroupKey = entry.groupKey,
                )
            }
        }
        return null
    }

    /** 重复组键：按输入顺序找首个第二次出现的组键；身份不唯一，不静默合并或去重。 */
    private fun rejectIfDuplicateGroupKey(entries: List<ReplaceGroupFoldEntry>): ReplaceGroupFoldState.Rejected? {
        val seen = HashSet<String>()
        entries.forEach { entry ->
            if (!seen.add(entry.groupKey)) {
                return ReplaceGroupFoldState.Rejected(
                    reason = ReplaceGroupFoldRejectReason.DUPLICATE_GROUP_KEY,
                    detail = "分组键「${entry.groupKey}」重复出现，整批拒绝",
                    offendingGroupKey = entry.groupKey,
                )
            }
        }
        return null
    }

    /** 空组：组内规则清单为空；不渲染空组行，不按空态兜底。 */
    private fun rejectIfEmptyGroupMembers(entries: List<ReplaceGroupFoldEntry>): ReplaceGroupFoldState.Rejected? {
        entries.forEach { entry ->
            if (entry.rules.isEmpty()) {
                return ReplaceGroupFoldState.Rejected(
                    reason = ReplaceGroupFoldRejectReason.EMPTY_GROUP_MEMBERS,
                    detail = "分组「${entry.groupKey}」组内规则数为零，整批拒绝",
                    offendingGroupKey = entry.groupKey,
                )
            }
        }
        return null
    }

    /** 组数超上限：不同组键数超 [ReplaceGroupFoldLimits.MAX_GROUP_COUNT]；不静默丢弃后段组。 */
    private fun rejectIfGroupCountExceeded(entries: List<ReplaceGroupFoldEntry>): ReplaceGroupFoldState.Rejected? {
        if (entries.size <= ReplaceGroupFoldLimits.MAX_GROUP_COUNT) return null
        return ReplaceGroupFoldState.Rejected(
            reason = ReplaceGroupFoldRejectReason.GROUP_COUNT_EXCEEDED,
            detail = "组数 ${entries.size} 超上限 ${ReplaceGroupFoldLimits.MAX_GROUP_COUNT}，整批拒绝",
        )
    }

    /** 规则数超上限：组内规则总数超 [ReplaceGroupFoldLimits.MAX_RULE_COUNT]；不静默截断后段规则。 */
    private fun rejectIfRuleCountExceeded(entries: List<ReplaceGroupFoldEntry>): ReplaceGroupFoldState.Rejected? {
        val total = entries.sumOf { it.rules.size }
        if (total <= ReplaceGroupFoldLimits.MAX_RULE_COUNT) return null
        return ReplaceGroupFoldState.Rejected(
            reason = ReplaceGroupFoldRejectReason.RULE_COUNT_EXCEEDED,
            detail = "规则数 $total 超上限 ${ReplaceGroupFoldLimits.MAX_RULE_COUNT}，整批拒绝",
        )
    }

    /** 全展开：规划态下逐组置展开；本就全展开时原样返回（确定无迁移）；拒绝态不被折叠事件改写。 */
    private fun expandAll(state: ReplaceGroupFoldState): ReplaceGroupFoldState {
        if (state !is ReplaceGroupFoldState.Planned) return state
        if (state.allExpanded) return state
        val groups = state.groups.map { it.copy(expanded = true) }
        return ReplaceGroupFoldState.Planned(
            groups = groups,
            allExpanded = true,
            allCollapsed = groups.none { it.expanded },
        )
    }

    /** 全折叠：规划态下逐组置折叠；本就全折叠时原样返回（确定无迁移）；拒绝态不被折叠事件改写。 */
    private fun collapseAll(state: ReplaceGroupFoldState): ReplaceGroupFoldState {
        if (state !is ReplaceGroupFoldState.Planned) return state
        if (state.allCollapsed) return state
        val groups = state.groups.map { it.copy(expanded = false) }
        return ReplaceGroupFoldState.Planned(
            groups = groups,
            allExpanded = groups.all { it.expanded },
            allCollapsed = true,
        )
    }

    /** 单组切换：命中组翻转展开态；目标组键不存在显式拒绝，不静默忽略事件；拒绝态不被折叠事件改写。 */
    private fun toggleGroup(state: ReplaceGroupFoldState, groupKey: String): ReplaceGroupFoldState {
        if (state !is ReplaceGroupFoldState.Planned) return state
        val hit = state.groups.firstOrNull { it.groupKey == groupKey }
            ?: return ReplaceGroupFoldState.Rejected(
                reason = ReplaceGroupFoldRejectReason.UNKNOWN_GROUP_KEY,
                detail = "待切换分组「$groupKey」不在当前规划组清单内",
                offendingGroupKey = groupKey,
            )
        val groups = state.groups.map { group ->
            if (group.groupKey == groupKey) group.copy(expanded = !hit.expanded) else group
        }
        return ReplaceGroupFoldState.Planned(
            groups = groups,
            allExpanded = groups.all { it.expanded },
            allCollapsed = groups.none { it.expanded },
        )
    }
}
