package io.legado.app.ui.association

/**
 * WB149 · 关系图分组折叠 / 展开归约器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[GroupFoldState] 只钉出口形状与阈值；本件把可迁移规则收成一组无状态纯函数——
 * 载入分组全量回填、折叠把成员收进簇并按分组键稳定序输出、展开回填成员并报回填数、空组折叠 /
 * 全折叠致可见 0 / 空白键 / 重复键 / 超长键 / 分组超上限 / 目标未在册按 sealed 分支拒绝。
 * 同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态；分组按分组键字典序固定，
 * 簇内成员保持登记次序，不依赖集合 hash 序。
 *
 * 边界口径：折叠与回填都显式报数（折叠成员总数、回填成员数、本轮新折叠分组数），不允许静默丢
 * 成员；拒绝态保留拒绝前快照，改输入后可直接重试，不静默改写输入、不出降级默认空态。
 */
object GroupFoldMachine {

    /**
     * 初始空态：尚未载入任何分组；首个载入事件落正式已展开结论。
     *
     * @return 分组、成员、回填数均为 0 的空已展开态。
     */
    fun initial(): GroupFoldState =
        GroupFoldState.Expanded(
            groups = emptyList(),
            members = emptyList(),
            expandedGroupKeys = emptyList(),
            backfilledCount = 0,
        )

    /**
     * 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。
     *
     * @param state 当前折叠状态。
     * @param event 载入分组 / 折叠一批 / 展开单个事件。
     * @return 归约后的已展开、已折叠或拒绝态。
     */
    fun reduce(
        state: GroupFoldState,
        event: GroupFoldEvent,
    ): GroupFoldState = when (event) {
        is GroupFoldEvent.Load -> load(event.groups)
        is GroupFoldEvent.Fold -> fold(state, event.groupKeys)
        is GroupFoldEvent.Expand -> expand(state, event.groupKey)
    }

    /**
     * 载入在册分组：整批校验通过后全部分组落已展开态，成员回填可见。
     *
     * 闸门次序：① 分组条数 ≤ [GroupFoldLimits.MAX_GROUP_COUNT]；② 分组键 trim 后非空白；
     * ③ 键长 ≤ [GroupFoldLimits.MAX_GROUP_KEY_LENGTH]；④ trim 后键不重复。任一闸门不过
     * 整批拒绝、不落半批；空清单落空已展开态。
     *
     * @param groups 待登记分组清单。
     * @return 已展开态或拒绝态；拒绝态无前快照（首帧前）。
     */
    fun load(groups: List<FoldGroup>): GroupFoldState {
        // 闸门①：分组数上限。超限整批退回，不逐条部分写入。
        if (groups.size > GroupFoldLimits.MAX_GROUP_COUNT) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.GROUP_COUNT_EXCEEDED,
                detail = "分组 ${groups.size} 个，超过上限 " +
                    "${GroupFoldLimits.MAX_GROUP_COUNT} 个；请拆分分组口径",
                stateBefore = null,
            )
        }

        val normalized = groups.map { it.groupKey.trim() to it.memberIds }

        // 闸门②：分组键空白。命中第一条即拒，不生成空键分组。
        val blank = normalized.firstOrNull { it.first.isEmpty() }
        if (blank != null) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.BLANK_GROUP_KEY,
                detail = "分组键 trim 后为空白（成员 ${blank.second.size} 条），无法按键稳定归簇与回填",
                stateBefore = null,
            )
        }

        // 闸门③：分组键超长。不截断、不归默认组，超长键回分组源修口径。
        val tooLong = normalized.firstOrNull {
            it.first.length > GroupFoldLimits.MAX_GROUP_KEY_LENGTH
        }
        if (tooLong != null) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.KEY_TOO_LONG,
                detail = "分组键「${tooLong.first}」长 ${tooLong.first.length} 字符，超过上限 " +
                    "${GroupFoldLimits.MAX_GROUP_KEY_LENGTH} 字符",
                stateBefore = null,
            )
        }

        // 闸门④：分组键重复。同键两组无法区分簇边界，整批拒绝。
        val duplicates = findDuplicates(normalized.map { it.first })
        if (duplicates.isNotEmpty()) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.DUPLICATE_GROUP_KEY,
                detail = "分组键重复：${duplicates.joinToString("、")}",
                stateBefore = null,
            )
        }

        val ordered = normalized.sortedBy { it.first }
        val summaries = ordered.map { (key, ids) -> FoldGroupSummary(key, ids.size) }
        val members = ordered.flatMap { (key, ids) ->
            ids.map { FoldMember(nodeId = it, groupKey = key) }
        }

        return GroupFoldState.Expanded(
            groups = summaries,
            members = members,
            expandedGroupKeys = summaries.map { it.groupKey },
            backfilledCount = members.size,
        )
    }

    /**
     * 折叠一批分组：目标组成员收进簇，簇清单按分组键字典序稳定输出；至少留一组展开。
     *
     * 闸门次序：① 目标键非空白；② 批内目标键不重复；③ 目标键均在册；④ 目标组非空；
     * ⑤ 折叠后可见成员数 > 0（全折叠致可见 0 拒绝）。已折叠分组重复折叠幂等不增量；
     * 空目标清单原样返回当前态。
     *
     * @param state 当前折叠状态。
     * @param groupKeys 待折叠分组键清单。
     * @return 已折叠态 / 已展开态（无新收簇时）或拒绝态；拒绝态保留前快照。
     */
    fun fold(
        state: GroupFoldState,
        groupKeys: List<String>,
    ): GroupFoldState {
        val base = unwrap(state)
        if (groupKeys.isEmpty()) return base

        val registry = registryOf(base)
        val trimmed = groupKeys.map { it.trim() }

        // 闸门①：目标键空白。
        val blank = trimmed.firstOrNull { it.isEmpty() }
        if (blank != null) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.BLANK_GROUP_KEY,
                detail = "折叠目标分组键为空白，无法定位在册分组",
                stateBefore = base,
            )
        }

        // 闸门②：批内目标键重复。同批重复折叠同一簇按重复键拒绝，不静默去重。
        val duplicates = findDuplicates(trimmed)
        if (duplicates.isNotEmpty()) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.DUPLICATE_GROUP_KEY,
                detail = "折叠批次内分组键重复：${duplicates.joinToString("、")}",
                stateBefore = base,
            )
        }

        // 闸门③：目标键在册。无底数可收簇，不按最近邻键靠拢。
        val unknown = trimmed.firstOrNull { it !in registry }
        if (unknown != null) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.UNREGISTERED_GROUP_KEY,
                detail = "分组键「$unknown」不在在册分组中（现存 ${registry.size} 组）",
                stateBefore = base,
            )
        }

        // 闸门④：空组折叠。成员数为 0 的组无可收簇成员，拒绝折叠。
        val empty = trimmed.firstOrNull { registry.getValue(it).isEmpty() }
        if (empty != null) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.EMPTY_GROUP_FOLD,
                detail = "分组「$empty」成员数为 0，空组不折叠成簇",
                stateBefore = base,
            )
        }

        val currentFolded = base.foldedGroupKeys
        val newFolded = (currentFolded + trimmed).distinct()
        val expandedKeys = registry.keys.filter { it !in newFolded }

        // 闸门⑤：折叠后可见成员数必须 > 0；全折叠把画布清空，至少留一组展开。
        val visibleCount = expandedKeys.sumOf { registry.getValue(it).size }
        if (visibleCount == 0) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.ALL_FOLDED_VISIBLE_EMPTY,
                detail = "折叠后可见成员为 0：${newFolded.size} 组全部收起，至少须留一组展开",
                stateBefore = base,
            )
        }

        val clusters = newFolded.sorted().map { key ->
            val ids = registry.getValue(key)
            FoldCluster(groupKey = key, memberIds = ids, memberCount = ids.size)
        }
        val foldedMemberCount = clusters.sumOf { it.memberCount }
        val orderedExpanded = expandedKeys.sorted()
        val expandedGroups = orderedExpanded.map { key ->
            FoldGroupSummary(key, registry.getValue(key).size)
        }
        val visibleMembers = orderedExpanded.flatMap { key ->
            registry.getValue(key).map { FoldMember(nodeId = it, groupKey = key) }
        }
        val foldedThisTurn = trimmed.count { it !in currentFolded }

        return GroupFoldState.Folded(
            clusters = clusters,
            foldedMemberCount = foldedMemberCount,
            expandedGroups = expandedGroups,
            expandedMemberCount = visibleMembers.size,
            visibleMembers = visibleMembers,
            foldedThisTurn = foldedThisTurn,
        )
    }

    /**
     * 展开单个分组：把目标簇成员回填回可见清单并报回填数；目标未在册 / 空白拒绝，
     * 已展开分组重复展开幂等无操作。
     *
     * @param state 当前折叠状态。
     * @param groupKey 待展开分组键。
     * @return 回填后的已展开态（末簇展开）或已折叠态（仍有其余簇），或拒绝态。
     */
    fun expand(
        state: GroupFoldState,
        groupKey: String,
    ): GroupFoldState {
        val base = unwrap(state)
        val registry = registryOf(base)
        val key = groupKey.trim()

        if (key.isEmpty()) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.BLANK_GROUP_KEY,
                detail = "展开目标分组键为空白，无法定位在册分组",
                stateBefore = base,
            )
        }
        if (key !in registry) {
            return GroupFoldState.Rejected(
                reason = GroupFoldRejectReason.UNREGISTERED_GROUP_KEY,
                detail = "分组键「$key」不在在册分组中（现存 ${registry.size} 组）",
                stateBefore = base,
            )
        }

        val folded = base.foldedGroupKeys
        // 幂等：目标本就展开，原样返回当前态，回填数不虚增。
        if (key !in folded) return base

        val newFolded = folded.filterNot { it == key }
        val backfilled = registry.getValue(key)
        val clusters = newFolded.sorted().map { clusterKey ->
            val ids = registry.getValue(clusterKey)
            FoldCluster(groupKey = clusterKey, memberIds = ids, memberCount = ids.size)
        }
        val foldedMemberCount = clusters.sumOf { it.memberCount }
        val expandedKeys = registry.keys.filter { it !in newFolded }
        val orderedExpanded = expandedKeys.sorted()
        val expandedGroups = orderedExpanded.map { groupKey ->
            FoldGroupSummary(groupKey, registry.getValue(groupKey).size)
        }
        val visibleMembers = orderedExpanded.flatMap { groupKey ->
            registry.getValue(groupKey).map { FoldMember(nodeId = it, groupKey = groupKey) }
        }

        if (newFolded.isEmpty()) {
            val allMembers = registry.keys.sorted().flatMap { groupKey ->
                registry.getValue(groupKey).map { FoldMember(nodeId = it, groupKey = groupKey) }
            }
            return GroupFoldState.Expanded(
                groups = expandedGroups,
                members = allMembers,
                expandedGroupKeys = orderedExpanded,
                backfilledCount = backfilled.size,
            )
        }

        return GroupFoldState.Folded(
            clusters = clusters,
            foldedMemberCount = foldedMemberCount,
            expandedGroups = expandedGroups,
            expandedMemberCount = visibleMembers.size,
            visibleMembers = visibleMembers,
            foldedThisTurn = 0,
        )
    }

    /**
     * 取拒绝前快照：拒绝态回退到 stateBefore 继续归约，无前快照时返回自身；其余态原样返回。
     */
    private fun unwrap(state: GroupFoldState): GroupFoldState =
        if (state is GroupFoldState.Rejected) state.stateBefore ?: state else state

    /**
     * 从状态快照还原在册分组注册表：键 → 成员身份清单；保持在册次序，不依赖 hash 序。
     * 已折叠态簇内成员与可见成员分别归位，拒绝态回退前快照还原。
     */
    private fun registryOf(state: GroupFoldState): LinkedHashMap<String, List<String>> {
        val registry = LinkedHashMap<String, List<String>>()
        when (state) {
            is GroupFoldState.Expanded -> state.groups.forEach { summary ->
                registry[summary.groupKey] = state.members
                    .filter { it.groupKey == summary.groupKey }
                    .map { it.nodeId }
            }
            is GroupFoldState.Folded -> {
                state.clusters.forEach { cluster ->
                    registry[cluster.groupKey] = cluster.memberIds
                }
                state.expandedGroups.forEach { summary ->
                    registry[summary.groupKey] = state.visibleMembers
                        .filter { it.groupKey == summary.groupKey }
                        .map { it.nodeId }
                }
            }
            is GroupFoldState.Rejected -> return registryOf(
                state.stateBefore ?: initial(),
            )
        }
        return registry
    }

    /**
     * 重复键留痕：同一键出现 ≥2 次即收入清单；保持首次出现次序，不依赖 hash 序。
     */
    private fun findDuplicates(keys: List<String>): List<String> {
        val seen = linkedSetOf<String>()
        val duplicates = linkedSetOf<String>()
        for (key in keys) {
            if (!seen.add(key)) duplicates.add(key)
        }
        return duplicates.toList()
    }
}
