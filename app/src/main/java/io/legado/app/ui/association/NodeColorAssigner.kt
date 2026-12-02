package io.legado.app.ui.association

/**
 * WB94 · 节点分组色档分配器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 分组键 trim 归一；空白分组归入默认档，不建立独立图例分组；
 *  - 非空分组按分组键字典序（Unicode 自然序，非输入序、非 hash 序）依次取色档；
 *  - 分组数超调色板档数时循环复用既有档位，复用次数随 [NodeColorState.Colored.reuseCount]
 *    显式回报，不静默截断；
 *  - 色档键必须落在传入调色板清单内，禁自造色值键；
 *  - 节点 id 重复、调色板为空、默认档键不在调色板内 → [NodeColorState.Rejected]；
 *  - 图例按分组键字典序稳定输出，同组节点合并计数；同一输入两次分配结论逐字段一致。
 *
 * 本件不联网、不读时钟、不持有可变状态；入参列表不被修改，输出快照不可变。
 */
object NodeColorAssigner {

    /**
     * 整批着色：节点清单 + 调色板 + 默认档键 → 着色状态快照。
     *
     * @param nodes 待着色节点；输入次序保留在归属快照中，不参与档位次序。
     * @param palette 在册色档键有序清单；空清单直接拒绝，键重复按在册清单原样取用。
     * @param defaultSlotKey 空白分组归属档键；必须落在 [palette] 内，否则拒绝。
     * @return [NodeColorState.Colored] / [NodeColorState.Ungrouped] / [NodeColorState.Rejected]。
     */
    fun assign(
        nodes: List<ColorNode>,
        palette: List<String> = NodeColorLimits.DEFAULT_PALETTE_SLOTS,
        defaultSlotKey: String = NodeColorLimits.DEFAULT_SLOT_KEY,
    ): NodeColorState {
        if (palette.isEmpty()) {
            return NodeColorState.Rejected(
                reason = ColorRejectReason.EMPTY_PALETTE,
                detail = "调色板为空，无可分配色档",
            )
        }
        if (defaultSlotKey !in palette) {
            return NodeColorState.Rejected(
                reason = ColorRejectReason.EMPTY_PALETTE,
                detail = "默认档键「$defaultSlotKey」不在调色板内",
            )
        }

        val duplicateIds = findDuplicateIds(nodes)
        if (duplicateIds.isNotEmpty()) {
            return NodeColorState.Rejected(
                reason = ColorRejectReason.DUPLICATE_NODE_ID,
                detail = "节点 id 重复：${duplicateIds.joinToString("、")}",
                duplicateIds = duplicateIds,
            )
        }

        val normalized = nodes.map { node ->
            node.id to node.groupKey.trim()
        }
        val nonBlankGroups = normalized
            .map { it.second }
            .filter { it.isNotEmpty() }
            .toSortedSet()
        val groupSlot = nonBlankGroups
            .withIndex()
            .associate { (index, group) -> group to palette[index % palette.size] }

        val assignments = normalized.map { (id, groupKey) ->
            val slotKey = if (groupKey.isEmpty()) defaultSlotKey else groupSlot.getValue(groupKey)
            ColorAssignment(id = id, groupKey = groupKey, slotKey = slotKey)
        }

        val blankCount = normalized.count { it.second.isEmpty() }
        if (nonBlankGroups.isEmpty()) {
            return NodeColorState.Ungrouped(
                assignments = assignments,
                defaultSlotKey = defaultSlotKey,
                nodeCount = assignments.size,
            )
        }

        val legend = buildLegend(nonBlankGroups, groupSlot, assignments, blankCount, defaultSlotKey)
        val reuseCount = (nonBlankGroups.size - palette.size).coerceAtLeast(0)
        return NodeColorState.Colored(
            assignments = assignments,
            legend = legend,
            reuseCount = reuseCount,
        )
    }

    /**
     * 事件归约：当前快照 + 事件 → 新快照；不修改入参状态对象，不抛业务异常。
     *
     * @param state 当前着色快照。
     * @param event 待处理事件。
     * @return 归约后状态；非法事件落 [NodeColorState.Rejected]，不改写已生效归属。
     */
    fun reduce(state: NodeColorState, event: NodeColorEvent): NodeColorState = when (event) {
        is NodeColorEvent.ColorNodes -> assign(event.nodes)
        is NodeColorEvent.RecolorNode -> onRecolor(state, event)
        NodeColorEvent.Reset -> NodeColorState.Idle
    }

    /**
     * 单节点重着色：在既有快照上把目标节点改挂到新分组，再整批重新分配。
     *
     * 显式录入口径：分组键空白直接拒绝（[ColorRejectReason.BLANK_GROUP_KEY]），不归默认档，
     * 防空标签静默挂色；目标节点不在既有快照中时无可改写底数，同样拒绝留痕。
     */
    private fun onRecolor(state: NodeColorState, event: NodeColorEvent.RecolorNode): NodeColorState {
        val targetId = event.nodeId.trim()
        val targetGroup = event.groupKey.trim()
        if (targetId.isEmpty() || targetGroup.isEmpty()) {
            return NodeColorState.Rejected(
                reason = ColorRejectReason.BLANK_GROUP_KEY,
                detail = "重着色节点身份或分组键空白",
            )
        }
        val priorAssignments = when (state) {
            is NodeColorState.Colored -> state.assignments
            is NodeColorState.Ungrouped -> state.assignments
            else -> emptyList()
        }
        if (priorAssignments.none { it.id == targetId }) {
            return NodeColorState.Rejected(
                reason = ColorRejectReason.BLANK_GROUP_KEY,
                detail = "节点「$targetId」不在既有着色快照中，无可重着色底数",
            )
        }
        val nodes = priorAssignments.map { prior ->
            ColorNode(
                id = prior.id,
                groupKey = if (prior.id == targetId) targetGroup else prior.groupKey,
            )
        }
        return assign(nodes)
    }

    /**
     * 重复 id 留痕：同一 id 出现 ≥2 次即收入集合；保持首次出现次序，不依赖 hash 序。
     */
    private fun findDuplicateIds(nodes: List<ColorNode>): Set<String> {
        val seen = linkedSetOf<String>()
        val duplicates = linkedSetOf<String>()
        for (node in nodes) {
            if (!seen.add(node.id)) {
                duplicates.add(node.id)
            }
        }
        return duplicates
    }

    /**
     * 图例组装：非空分组按字典序逐条计数；存在默认档节点时补一条默认档条目，分组键为空串，
     * 字典序排首。条目节点数与归属快照逐条对账。
     */
    private fun buildLegend(
        nonBlankGroups: Set<String>,
        groupSlot: Map<String, String>,
        assignments: List<ColorAssignment>,
        blankCount: Int,
        defaultSlotKey: String,
    ): List<LegendEntry> {
        val byGroup = assignments.groupingBy { it.groupKey }.eachCount()
        val entries = nonBlankGroups.map { group ->
            LegendEntry(
                groupKey = group,
                slotKey = groupSlot.getValue(group),
                nodeCount = byGroup.getValue(group),
            )
        }.toMutableList()
        if (blankCount > 0) {
            entries.add(
                0,
                LegendEntry(
                    groupKey = NodeColorLimits.DEFAULT_GROUP_KEY,
                    slotKey = defaultSlotKey,
                    nodeCount = blankCount,
                ),
            )
        }
        return entries
    }
}
