package io.legado.app.ui.association

/**
 * 关系图连线标签密度求解器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[EdgeLabelState] 只钉出口形状与阈值；本件把可迁移规则收成一组无状态纯函数——
 * 按缩放档开关与可见边数落「全显 / 抽稀 / 全隐」三档，抽稀间隔 = 向上取整(边数 / 密度上限)，
 * 显示数 = 向上取整(边数 / 间隔)，隐藏数 = 边数 − 显示数。同一输入两次调用逐字段一致：
 * 不读时钟、不用随机数、不持有可变累积态；只做整数算术与固定分支比较，不依赖集合 hash 序。
 *
 * 边界口径：边数负 / 节点数负 / 缩放档未知 / 密度上限非正 → [EdgeLabelState.Rejected] 带原因码；
 * 档位开关关闭或边数超抽稀上限 → [EdgeLabelState.Hidden] 报隐藏数；其余按全显 / 抽稀出口分流，
 * 不静默改写输入、不出降级默认空态。
 */
object EdgeLabelDensityResolver {

    /** 已定档表内的合法档序号（回源 [GraphZoomLimits.DEFAULT_TIERS]，不另立一套序号）。 */
    private val knownTierIndices: Set<Int> =
        GraphZoomLimits.DEFAULT_TIERS.map { it.index }.toSet()

    /**
     * 求解一轮连线标签应落的密度档。输入为纯数值快照，结果为纯数据；调用方不得回写返回状态。
     *
     * @param nodeCount 本轮可见节点数；<0 走 [EdgeLabelRejectReason.NODE_COUNT_NEGATIVE]。
     * @param edgeCount 本轮可见边数；<0 走 [EdgeLabelRejectReason.EDGE_COUNT_NEGATIVE]。
     * @param tier 当前缩放档；null 或档序号不在档表内走 [EdgeLabelRejectReason.UNKNOWN_ZOOM_TIER]。
     * @param budget 密度阈值配置，默认 [EdgeLabelBudget.Default]；[EdgeLabelBudget.densityCap] ≤0
     *   走 [EdgeLabelRejectReason.INVALID_DENSITY_CAP]。
     * @return [EdgeLabelState.FullShown] 全显；[EdgeLabelState.Sparse] 抽稀（间隔 / 显示数 / 隐藏数）；
     *   [EdgeLabelState.Hidden] 全隐（隐藏数）；[EdgeLabelState.Rejected] 输入硬伤。
     */
    fun resolve(
        nodeCount: Int,
        edgeCount: Int,
        tier: ZoomTier?,
        budget: EdgeLabelBudget = EdgeLabelBudget.Default,
    ): EdgeLabelState {
        // 闸门①：缩放档未知。null 与野档序号都无档可依，不猜默认档。
        if (tier == null || tier.index !in knownTierIndices) {
            return EdgeLabelState.Rejected(
                EdgeLabelRejectReason.UNKNOWN_ZOOM_TIER,
                "缩放档未知：tier=$tier（须为档表内已定档序号）",
            )
        }

        // 闸门②：边数为负。计数方向无定义，不钳成 0 进分流。
        if (edgeCount < 0) {
            return EdgeLabelState.Rejected(
                EdgeLabelRejectReason.EDGE_COUNT_NEGATIVE,
                "可见边数为负：edgeCount=$edgeCount（须 ≥0）",
            )
        }

        // 闸门③：节点数为负。同上，不静默改写。
        if (nodeCount < 0) {
            return EdgeLabelState.Rejected(
                EdgeLabelRejectReason.NODE_COUNT_NEGATIVE,
                "节点数为负：nodeCount=$nodeCount（须 ≥0）",
            )
        }

        // 闸门④：密度上限非正。≤0 时抽稀间隔无定义，入口即拒。
        if (budget.densityCap <= 0) {
            return EdgeLabelState.Rejected(
                EdgeLabelRejectReason.INVALID_DENSITY_CAP,
                "密度上限非正：densityCap=${budget.densityCap}（须 >0）",
            )
        }

        // 无边：没有可显可藏的边标签，直接全显空态，不进节点规模降级与除法分支。
        if (edgeCount == 0) {
            return EdgeLabelState.FullShown(edgeCount = 0)
        }

        // 分流①：档位开关关闭（远观档不露关系类型词），整层隐藏并回报全部边数。
        if (!tier.showEdgeLabel) {
            return EdgeLabelState.Hidden(hiddenCount = edgeCount)
        }

        // 分流②：边数与节点数都在全显上限内，全部边标签绘制。
        if (edgeCount <= budget.fullMaxEdges && nodeCount <= budget.nodeFullMax) {
            return EdgeLabelState.FullShown(edgeCount = edgeCount)
        }

        // 分流③：边数超抽稀上限，整层隐藏并回报全部边数。
        if (edgeCount > budget.sparseMaxEdges) {
            return EdgeLabelState.Hidden(hiddenCount = edgeCount)
        }

        // 分流④：抽稀。间隔与显示数都按向上取整除法；隐藏数 = 边数 − 显示数，守恒不漏条。
        val interval = ceilDiv(edgeCount, budget.densityCap)
        val shownCount = ceilDiv(edgeCount, interval)
        val hiddenCount = edgeCount - shownCount
        return EdgeLabelState.Sparse(
            interval = interval,
            shownCount = shownCount,
            hiddenCount = hiddenCount,
        )
    }

    /**
     * 向上取整除法：a / b 上取整；调用方已保证 a ≥0、b >0。
     */
    private fun ceilDiv(a: Int, b: Int): Int = (a + b - 1) / b
}
