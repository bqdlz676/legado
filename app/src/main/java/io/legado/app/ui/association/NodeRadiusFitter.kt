package io.legado.app.ui.association

/**
 * 关系图节点半径档位与标签贴圆几何 · 纯函数拟合器与状态迁移 reducer（纯 JVM，不引平台 / Compose /
 * Canvas 类型）。
 *
 * 为什么存在：[NodeRadiusState] 钉出口形状；本件把「度数夹进上限 → 原始半径 → 上下限夹取 →
 * 标签宽与直径比对 → 贴圆锚点偏移」收成无状态纯函数。同一输入两次调用逐字段一致：不读时钟、不用
 * 随机数、不持有可变累积态；输出按节点 id 字典序固定，与输入顺序无关、不依赖 hash 序。
 *
 * 边界口径：节点数为零 / 度数为负 / 半径配置非正 / 上下限倒挂 / 标签宽超直径 / 宽高非有限或非正 /
 * 重复 id / 配置负值 → [NodeRadiusState.Rejected] 带原因码与肇事节点；度数超上限走确定序：
 * 有效度数夹回上限并留痕 [RadiusSaturation.DEGREE_CAPPED]，不静默改写原度数。
 *
 * 〔分工〕本件只算节点几何与标签相对节点圆的候选锚点；标签框之间相交试位归 [NodeLabelPlacer]，
 * 节点圆与连线重叠检测归 [AssociationOverlapResolver]，类型筛选归 [AssociationFilterPlanner]。
 */
object NodeRadiusFitter {

    /**
     * 跑一轮半径档位与贴圆锚点拟合。输入列表不可变，结果为纯数据快照；调用方不得回写返回的快照集。
     *
     * @param nodes 节点清单（id、度数、标签估算宽高、原文回显）。
     * @param config 半径档位与留白集中配置。
     * @return [NodeRadiusState.Fitted] 全部落定；[NodeRadiusState.Rejected] 输入或配置硬伤。
     */
    fun fit(
        nodes: List<NodeRadiusInput>,
        config: NodeRadiusConfig = NodeRadiusConfig.Default,
    ): NodeRadiusState {
        // 闸门①：节点数为零。无半径可算，显式落拒绝，不出空快照兜底成空白态。
        if (nodes.isEmpty()) {
            return NodeRadiusState.Rejected(
                NodeRadiusRejectReason.EMPTY_NODES,
                "节点清单为空，无半径可算",
            )
        }

        // 闸门②：半径配置非法。非正半径会让夹取区间退化；增量为负会让度数越大半径越小，方向反转。
        if (config.baseRadius <= 0.0 || config.minRadius <= 0.0 ||
            config.maxRadius <= 0.0 || config.perDegree < 0.0
        ) {
            return NodeRadiusState.Rejected(
                NodeRadiusRejectReason.RADIUS_NON_POSITIVE,
                "半径配置非正：base=${config.baseRadius}, min=${config.minRadius}, " +
                    "max=${config.maxRadius}, perDegree=${config.perDegree}",
            )
        }

        // 闸门③：上下限倒挂。夹取区间为空，任何原始半径都无落点。
        if (config.minRadius > config.maxRadius) {
            return NodeRadiusState.Rejected(
                NodeRadiusRejectReason.INVERTED_BOUNDS,
                "半径上下限倒挂：min=${config.minRadius} > max=${config.maxRadius}",
            )
        }

        // 闸门④：其余配置负值。度数上限 <0 无夹取口径；标签留白 <0 会让锚点穿进圆内。
        if (config.degreeCap < 0 || config.labelClearance < 0.0) {
            return NodeRadiusState.Rejected(
                NodeRadiusRejectReason.INVALID_CONFIG,
                "配置非法：degreeCap=${config.degreeCap}, " +
                    "labelClearance=${config.labelClearance}",
            )
        }

        // 闸门⑤：逐条合法性。宽高非有限 / 非正、度数为负任一硬伤整体拒入；
        // 为什么整体拒入而非跳过单条：边界不写进类型就一定会漏，单测逐分支钉死。
        nodes.forEachIndexed { index, node ->
            if (!node.labelWidth.isFinite() || !node.labelHeight.isFinite()) {
                return NodeRadiusState.Rejected(
                    NodeRadiusRejectReason.NON_FINITE_VALUE,
                    "第 $index 条节点「${node.id}」标签宽高非有限（NaN / 无穷）",
                    node.id,
                )
            }
            if (node.labelWidth <= 0.0 || node.labelHeight <= 0.0) {
                return NodeRadiusState.Rejected(
                    NodeRadiusRejectReason.SIZE_NON_POSITIVE,
                    "第 $index 条节点「${node.id}」标签估算宽高 ≤0：" +
                        "w=${node.labelWidth}, h=${node.labelHeight}",
                    node.id,
                )
            }
            if (node.degree < 0) {
                return NodeRadiusState.Rejected(
                    NodeRadiusRejectReason.NEGATIVE_DEGREE,
                    "节点「${node.id}」连接度数为负：degree=${node.degree}",
                    node.id,
                )
            }
        }

        // 闸门⑥：重复 id。身份消歧失败，半径快照会错位，入口即拒；哈希集合只判存在性，不依赖遍历顺序。
        val seenIds = HashSet<String>()
        for (node in nodes) {
            if (!seenIds.add(node.id)) {
                return NodeRadiusState.Rejected(
                    NodeRadiusRejectReason.DUPLICATE_ID,
                    "节点 id 重复：${node.id}",
                    node.id,
                )
            }
        }

        // ⑦ 确定序拟合：先按 id 字典序排队，同输入无论传入顺序如何，快照次序一致。
        val ordered = nodes.sortedBy { it.id }
        val fits = ordered.map { node ->
            val effectiveDegree = minOf(node.degree, config.degreeCap)
            val rawRadius = config.baseRadius + effectiveDegree * config.perDegree
            val (radius, saturation) = when {
                rawRadius < config.minRadius ->
                    config.minRadius to RadiusSaturation.FLOOR_CLAMPED
                rawRadius > config.maxRadius ->
                    config.maxRadius to RadiusSaturation.CEIL_CLAMPED
                node.degree > config.degreeCap ->
                    rawRadius to RadiusSaturation.DEGREE_CAPPED
                else -> rawRadius to RadiusSaturation.NORMAL
            }
            val diameter = radius * 2.0

            // 边界：标签宽超过节点直径，标准贴圆方位内无法容下，显式拒绝带肇事节点，不缩标签静默放过。
            if (node.labelWidth > diameter) {
                return NodeRadiusState.Rejected(
                    NodeRadiusRejectReason.LABEL_WIDER_THAN_DIAMETER,
                    "节点「${node.id}」标签宽 ${node.labelWidth} 超过直径 $diameter" +
                        "（radius=$radius）",
                    node.id,
                )
            }

            val anchor = labelAnchor(
                direction = DIRECTION_ORDER.first(),
                radius = radius,
                clearance = config.labelClearance,
                labelWidth = node.labelWidth,
                labelHeight = node.labelHeight,
            )
            NodeRadiusFit(
                id = node.id,
                degree = node.degree,
                effectiveDegree = effectiveDegree,
                radius = radius,
                diameter = diameter,
                labelWidth = node.labelWidth,
                labelHeight = node.labelHeight,
                saturation = saturation,
                labelAnchor = anchor,
            )
        }

        val saturatedCount = fits.count { it.saturation != RadiusSaturation.NORMAL }
        return NodeRadiusState.Fitted(fits = fits, saturatedCount = saturatedCount)
    }

    /**
     * 算标签框左上角相对节点圆心的偏移：方位分量给出相对圆心的方向，框沿该方向把轮廓外推 [clearance]；
     * 水平 / 垂直居中方位把框回推半个宽（或半高）。候选方位次序复用同包标签排布的固定次序，
     * 框与框之间的相交试位不在本件口径内。
     */
    private fun labelAnchor(
        direction: LabelDirection,
        radius: Double,
        clearance: Double,
        labelWidth: Double,
        labelHeight: Double,
    ): NodeRadiusLabelAnchor {
        val outward = radius + clearance
        val offsetX = when (direction.dx) {
            1.0 -> outward
            -1.0 -> -outward - labelWidth
            else -> -labelWidth / 2.0
        }
        val offsetY = when (direction.dy) {
            1.0 -> outward
            -1.0 -> -outward - labelHeight
            else -> -labelHeight / 2.0
        }
        return NodeRadiusLabelAnchor(direction, offsetX, offsetY)
    }
}

/**
 * 半径拟合状态迁移纯函数：[NodeRadiusEvent] × [NodeRadiusState] → 新状态。
 * 同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态。
 */
object NodeRadiusReducer {

    /**
     * 迁移入口：返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前状态。
     * @param event 待处理事件。
     * @return 迁移后的状态；复位事件回到未起步拒绝态。
     */
    fun reduce(
        state: NodeRadiusState,
        event: NodeRadiusEvent,
    ): NodeRadiusState = when (event) {
        is NodeRadiusEvent.Fit -> NodeRadiusFitter.fit(event.nodes, event.config)
        NodeRadiusEvent.Reset -> NodeRadiusState.Rejected(
            NodeRadiusRejectReason.NOT_STARTED,
            "已复位，等待新的拟合请求",
        )
    }
}
