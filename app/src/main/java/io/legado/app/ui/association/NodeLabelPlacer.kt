package io.legado.app.ui.association

/**
 * 关系图节点标签避让排布 · 纯函数排布器与状态迁移 reducer（纯 JVM，不引平台 / Compose / Canvas 类型）。
 *
 * 为什么存在：[NodeLabelPlacer] 把「候选位试位 + 矩形相交判定 + 全撞降级 + 入口拒绝」收成无状态
 * 纯函数；同一输入两次调用逐框一致（不读时钟、不用随机数、不持有可变累积态），遍历按节点 id
 * 字典序固定，与输入顺序无关、不依赖 hash 序。[LabelLayoutReducer] 把 [LabelLayoutEvent] 迁到
 * [LabelLayoutState]，复位事件显式落未起步拒绝态，不覆盖在途快照。
 *
 * 边界口径：空表 / 配置非法 / 坐标非有限 / 宽高非正 / 重复 id → [LabelLayoutState.Rejected]
 * 带原因码；六方位全撞或遮挡预算耗尽 → [LabelLayoutState.Degraded]，被隐藏节点必须进降级集
 * 回报；其余正常落位 → [LabelLayoutState.Placed]。
 */
object NodeLabelPlacer {

    /**
     * 跑一轮标签避让排布。输入列表不可变，结果为纯数据快照；调用方不得回写返回的标签框清单。
     *
     * @param nodes 节点清单（id、圆心坐标、标签估算宽高、原文回显）。
     * @param config 避让间距与遮挡预算集中配置。
     * @return [LabelLayoutState.Placed] 全部落位；[LabelLayoutState.Degraded] 部分隐藏；
     *   [LabelLayoutState.Rejected] 输入或配置硬伤。
     */
    fun place(
        nodes: List<LabelNodeInput>,
        config: LabelLayoutConfig = LabelLayoutConfig.Default,
    ): LabelLayoutState {
        // 闸门①：空表。无候选可排布，显式落拒绝，不出空标签层兜底成空白态。
        if (nodes.isEmpty()) {
            return LabelLayoutState.Rejected(
                LabelRejectReason.EMPTY_INPUT,
                "节点清单为空，无标签可布",
            )
        }

        // 闸门②：配置非法。负间距会让相交判定方向反转；预算 ≤0 一条都不准试，区别于设计内降级。
        if (config.gapPx < 0.0 || config.maxOcclusionCount <= 0) {
            return LabelLayoutState.Rejected(
                LabelRejectReason.INVALID_CONFIG,
                "配置非法：gapPx=${config.gapPx}, maxOcclusionCount=${config.maxOcclusionCount}",
            )
        }

        // 闸门③：逐条合法性。坐标非有限、宽高非正任一硬伤整体拒入；
        // 为什么整体拒入而非跳过单条：边界不写进类型就一定会漏，单测逐分支钉死。
        nodes.forEachIndexed { index, node ->
            if (!node.centerX.isFinite() || !node.centerY.isFinite()) {
                return LabelLayoutState.Rejected(
                    LabelRejectReason.NON_FINITE_COORD,
                    "第 $index 条节点「${node.id}」圆心坐标非有限（NaN / 无穷）",
                )
            }
            if (node.labelWidth <= 0.0 || node.labelHeight <= 0.0) {
                return LabelLayoutState.Rejected(
                    LabelRejectReason.SIZE_NON_POSITIVE,
                    "第 $index 条节点「${node.id}」标签估算宽高 ≤0：" +
                        "w=${node.labelWidth}, h=${node.labelHeight}",
                )
            }
        }

        // 闸门④：重复 id。身份消歧失败，回显标签会错位，入口即拒；用哈希集合只判存在性，
        // 不依赖遍历顺序。
        val seenIds = HashSet<String>()
        for (node in nodes) {
            if (!seenIds.add(node.id)) {
                return LabelLayoutState.Rejected(
                    LabelRejectReason.DUPLICATE_ID,
                    "节点 id 重复：${node.id}",
                )
            }
        }

        // ⑤ 确定序排队：按 id 字典序升序试位；同输入无论传入顺序如何，先占好位的节点一致。
        val ordered = nodes.sortedBy { it.id }
        val placed = mutableListOf<LabelBox>()
        val hidden = mutableListOf<String>()
        var occlusionCount = 0
        var budgetExhausted = false

        for (node in ordered) {
            // 预算阀门：累计遮挡计数耗尽后，后续节点不再试位，一并隐藏进降级集。
            if (budgetExhausted) {
                hidden += node.id
                continue
            }

            var landed: LabelBox? = null
            for (direction in DIRECTION_ORDER) {
                val candidate = rectOf(node, direction, config.gapPx)
                val clash = placed.any { it.overlaps(candidate, config.gapPx) }
                if (clash) {
                    occlusionCount += 1
                    // 达到预算即关阀：当前节点停止试位，与后续节点一并按预算耗尽口径降级。
                    if (occlusionCount >= config.maxOcclusionCount) {
                        budgetExhausted = true
                        break
                    }
                } else {
                    landed = candidate
                    break
                }
            }

            if (landed == null) {
                hidden += node.id
            } else {
                placed += landed
            }
        }

        // ⑥ 出口分流：无隐藏 → Placed；有隐藏 → Degraded，原因按关阀类别归并。
        return when {
            hidden.isEmpty() -> LabelLayoutState.Placed(
                boxes = placed,
                occlusionCount = occlusionCount,
            )
            else -> LabelLayoutState.Degraded(
                hiddenIds = hidden.toSet(),
                boxes = placed,
                occlusionCount = occlusionCount,
                reason = if (budgetExhausted) {
                    LabelDegradeReason.OCCLUSION_BUDGET_EXHAUSTED
                } else {
                    LabelDegradeReason.SLOTS_EXHAUSTED
                },
            )
        }
    }

    /**
     * 按候选方位算标签框：方位分量给出相对圆心的偏移，框沿该方向平移半个宽（或半高）加避让间距；
     * 斜角位同时外推水平与垂直间距，不与节点圆体重叠。
     */
    private fun rectOf(
        node: LabelNodeInput,
        direction: LabelDirection,
        gapPx: Double,
    ): LabelBox {
        val w = node.labelWidth
        val h = node.labelHeight
        val x0 = when (direction.dx) {
            1.0 -> node.centerX + gapPx
            -1.0 -> node.centerX - gapPx - w
            else -> node.centerX - w / 2.0
        }
        val y0 = when (direction.dy) {
            1.0 -> node.centerY + gapPx
            -1.0 -> node.centerY - gapPx - h
            else -> node.centerY - h / 2.0
        }
        return LabelBox(
            id = node.id,
            x0 = x0,
            y0 = y0,
            width = w,
            height = h,
            direction = direction,
        )
    }
}

/**
 * 标签排布状态迁移纯函数：[LabelLayoutEvent] × [LabelLayoutState] → 新状态。
 * 同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态。
 */
object LabelLayoutReducer {

    /**
     * 迁移入口：返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态。
     * @param event 待处理事件。
     * @return 迁移后的状态；复位事件回到未起步拒绝态。
     */
    fun reduce(
        state: LabelLayoutState,
        event: LabelLayoutEvent,
    ): LabelLayoutState = when (event) {
        is LabelLayoutEvent.Layout -> NodeLabelPlacer.place(event.nodes, event.config)
        LabelLayoutEvent.Reset -> LabelLayoutState.Rejected(
            LabelRejectReason.NOT_STARTED,
            "已复位，等待新的排布请求",
        )
    }
}
