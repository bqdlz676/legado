package io.legado.app.ui.association

/**
 * WB169 · 关系图节点类型过滤归约器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[AssociationFilterState] 只钉出口形状与阈值；本件把可计算规则收成一组无状态纯
 * 函数——在册节点按勾选类型键归出可见集、显式回报隐藏数量与全隐标记、空勾选集视为全隐（显式
 * [AssociationFilterState.Computed.hiddenAll] 态，而非空列表歧义）、全选等于全可见、未知类型
 * 键拒绝。同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态；可见标识按
 * [AssociationFilterNode.nodeId] 字典序固定，勾选键快照按字典序固定，不依赖集合 hash 序。
 *
 * 边界口径：隐藏数量 = 在册总数 − 可见条数，不允许静默丢节点；拒绝态保留拒绝前快照，改输入后
 * 可直接重试，不静默改写输入、不出降级默认空态。
 *
 * 〔分工〕本件只做类型勾选可见集计算；配色 / 缩放 / 连线标签密度 / 分组簇归属分别归
 * [NodeColorAssigner] / [GraphZoomResolver] / [EdgeLabelDensityResolver] /
 * [GroupFoldMachine]，本件不引用、不改写。
 */
object AssociationFilterPlanner {

    /**
     * 纯函数计算：在册节点 + 类型勾选集 → 已计算态或拒绝态；不碰平台 / 网络 / Compose，不抛业务异常。
     *
     * 闸门次序：① 节点集非空；② 节点数 ≤ [AssociationFilterLimits.MAX_NODE_COUNT]；
     * ③ 节点类型键 trim 后非空白；④ 去重类型数 ≤ [AssociationFilterLimits.MAX_TYPE_COUNT]；
     * ⑤ 勾选键 trim 后非空白；⑥ 勾选键均在册。任一闸门不过整批拒绝、不落半批。
     *
     * @param nodes 在册节点清单。
     * @param selectedTypeKeys 类型勾选集；空集视为全隐，走已计算态并置全隐标记。
     * @return 已计算态或拒绝态；拒绝态无前快照（首帧前）。
     */
    fun compute(
        nodes: List<AssociationFilterNode>,
        selectedTypeKeys: Set<String>,
    ): AssociationFilterState {
        // 闸门①：节点集为空。无底数可计算可见集，显式拒绝，不生成空可见集默认态。
        if (nodes.isEmpty()) {
            return AssociationFilterState.Rejected(
                reason = AssociationFilterRejectReason.EMPTY_NODE_SET,
                detail = "在册节点集为空：无节点可计算可见集，空勾选全隐须先载入节点",
                stateBefore = null,
            )
        }

        // 闸门②：节点数超上限。超限整批退回，不逐条部分写入。
        if (nodes.size > AssociationFilterLimits.MAX_NODE_COUNT) {
            return AssociationFilterState.Rejected(
                reason = AssociationFilterRejectReason.NODE_COUNT_EXCEEDED,
                detail = "节点 ${nodes.size} 个，超过上限 " +
                    "${AssociationFilterLimits.MAX_NODE_COUNT} 个；请先按分层口径收敛节点",
                stateBefore = null,
            )
        }

        // 闸门③：节点类型键空白。命中第一条即拒，不生成空键归组。
        val blankNode = nodes.firstOrNull { it.typeKey.trim().isEmpty() }
        if (blankNode != null) {
            return AssociationFilterState.Rejected(
                reason = AssociationFilterRejectReason.BLANK_TYPE_KEY,
                detail = "节点「${blankNode.nodeId}」类型键 trim 后为空白，无法按键稳定归组与匹配",
                stateBefore = null,
            )
        }

        val normalized = nodes.map { it.nodeId to it.typeKey.trim() }
        val knownTypes = normalized.map { it.second }.distinct()
        val knownTypeSet = knownTypes.toSet()

        // 闸门④：类型数超上限。去重类型条数超限整批拒绝，不落半批。
        if (knownTypes.size > AssociationFilterLimits.MAX_TYPE_COUNT) {
            return AssociationFilterState.Rejected(
                reason = AssociationFilterRejectReason.TYPE_COUNT_EXCEEDED,
                detail = "类型键 ${knownTypes.size} 种，超过上限 " +
                    "${AssociationFilterLimits.MAX_TYPE_COUNT} 种；请合并相近类型口径",
                stateBefore = null,
            )
        }

        // 闸门⑤：勾选键空白。空勾选集合法（全隐）；集内混入空白键则拒绝。
        val trimmedSelection = selectedTypeKeys.map { it.trim() }
        val blankSelection = trimmedSelection.firstOrNull { it.isEmpty() }
        if (blankSelection != null) {
            return AssociationFilterState.Rejected(
                reason = AssociationFilterRejectReason.BLANK_TYPE_KEY,
                detail = "勾选集内含空白类型键；空勾选集应传空集，不要混入空白串",
                stateBefore = null,
            )
        }
        val selectedSet = trimmedSelection.toSet()

        // 闸门⑥：未知类型键。勾选到不在册类型，不静默忽略、不按最近邻键靠拢。
        val unknown = selectedSet.firstOrNull { it !in knownTypeSet }
        if (unknown != null) {
            return AssociationFilterState.Rejected(
                reason = AssociationFilterRejectReason.UNKNOWN_TYPE_KEY,
                detail = "勾选类型键「$unknown」不在在册类型 ${knownTypes.joinToString("、")} 内",
                stateBefore = null,
            )
        }

        // 归约：可见节点按类型键命中；标识按字典序稳定输出，不依赖输入序或 hash 序。
        val visibleIds = normalized
            .filter { it.second in selectedSet }
            .map { it.first }
            .sorted()
        val hiddenCount = normalized.size - visibleIds.size

        return AssociationFilterState.Computed(
            visibleNodeIds = visibleIds,
            hiddenCount = hiddenCount,
            hiddenAll = visibleIds.isEmpty(),
            selectedTypeKeys = selectedSet.sorted(),
            totalCount = normalized.size,
        )
    }

    /**
     * 纯函数归约：[state] + [event] → 新快照；不碰平台 / 网络 / Compose，不抛业务异常。
     *
     * 拒绝分支把拒绝前快照挂到结果上，供上层回退重试；已计算分支不保留旧快照。
     *
     * @param state 当前过滤状态。
     * @param event 应用一轮类型勾选事件。
     * @return 归约后的已计算态或拒绝态。
     */
    fun reduce(
        state: AssociationFilterState,
        event: AssociationFilterEvent,
    ): AssociationFilterState = when (event) {
        is AssociationFilterEvent.Apply -> {
            val result = compute(event.nodes, event.selectedTypeKeys)
            if (result is AssociationFilterState.Rejected) result.copy(stateBefore = state) else result
        }
    }
}
