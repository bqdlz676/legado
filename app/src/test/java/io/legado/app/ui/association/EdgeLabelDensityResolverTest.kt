package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 关系图连线标签密度求解器单测：小图全显、中图抽稀、大图全隐、抽稀间隔与守恒计数、
 * 档位开关关闭隐藏、边界恰好等于阈值、未知档 / 负边数 / 负节点数 / 密度上限非正拒绝、
 * 幂等、确定序、单边、无边、间隔为 1、节点超上限降级、大样本抽样守恒。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断间隔、显示数、隐藏数与原因码。
 */
class EdgeLabelDensityResolverTest {

    private fun tier(index: Int): ZoomTier =
        GraphZoomLimits.DEFAULT_TIERS.first { it.index == index }

    private fun budget(
        fullMax: Int = EdgeLabelLimits.FULL_MAX_EDGES,
        sparseMax: Int = EdgeLabelLimits.SPARSE_MAX_EDGES,
        nodeMax: Int = EdgeLabelLimits.NODE_FULL_MAX,
        cap: Int = EdgeLabelLimits.DENSITY_CAP,
    ) = EdgeLabelBudget(fullMaxEdges = fullMax, sparseMaxEdges = sparseMax, nodeFullMax = nodeMax, densityCap = cap)

    private fun full(state: EdgeLabelState): EdgeLabelState.FullShown =
        state as EdgeLabelState.FullShown

    private fun sparse(state: EdgeLabelState): EdgeLabelState.Sparse =
        state as EdgeLabelState.Sparse

    private fun hidden(state: EdgeLabelState): EdgeLabelState.Hidden =
        state as EdgeLabelState.Hidden

    private fun rejected(state: EdgeLabelState): EdgeLabelState.Rejected =
        state as EdgeLabelState.Rejected

    // ── 三档分流 ──

    @Test
    fun `小图节点边数都在上限内全显`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = tier(2),
        )

        assertEquals(6, full(state).edgeCount)
    }

    @Test
    fun `中图边数超全显上限走抽稀`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = 20,
            tier = tier(2),
        )

        val sparse = sparse(state)
        assertTrue(sparse.interval >= 1)
        assertTrue(sparse.shownCount in 1..20)
        assertEquals(20, sparse.shownCount + sparse.hiddenCount)
    }

    @Test
    fun `大图边数超抽稀上限全隐并报隐藏数`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 30,
            edgeCount = 50,
            tier = tier(2),
        )

        assertEquals(50, hidden(state).hiddenCount)
    }

    @Test
    fun `档位开关关闭整层隐藏并回报全部边数`() {
        val offByTier = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = tier(1),
        )

        assertEquals(6, hidden(offByTier).hiddenCount)
    }

    // ── 抽稀算术 ──

    @Test
    fun `抽稀间隔按边数除密度上限向上取整`() {
        // 20 / 12 上取整 = 2。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = 20,
            tier = tier(2),
        )

        assertEquals(2, sparse(state).interval)
    }

    @Test
    fun `抽稀显示数与隐藏数守恒`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = 20,
            tier = tier(2),
        )

        val sparse = sparse(state)
        // 间隔 2：显示 ceil(20/2)=10，隐藏 20−10=10。
        assertEquals(10, sparse.shownCount)
        assertEquals(10, sparse.hiddenCount)
        assertEquals(20, sparse.shownCount + sparse.hiddenCount)
    }

    @Test
    fun `间隔为1时全部边标签保留隐藏为0`() {
        // 自定义全显上限压到 6，逼 12 条进抽稀；12/12 上取整间隔 1。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = 12,
            tier = tier(2),
            budget = budget(fullMax = 6),
        )

        val sparse = sparse(state)
        assertEquals(1, sparse.interval)
        assertEquals(12, sparse.shownCount)
        assertEquals(0, sparse.hiddenCount)
    }

    @Test
    fun `节点数超全显上限边数少也降级抽稀`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 30,
            edgeCount = 6,
            tier = tier(2),
        )

        val sparse = sparse(state)
        assertEquals(1, sparse.interval)
        assertEquals(6, sparse.shownCount + sparse.hiddenCount)
    }

    // ── 边界等于阈值 ──

    @Test
    fun `边数恰好等于全显阈值全显`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = EdgeLabelLimits.FULL_MAX_EDGES,
            tier = tier(2),
        )

        assertEquals(EdgeLabelLimits.FULL_MAX_EDGES, full(state).edgeCount)
    }

    @Test
    fun `边数恰好等于抽稀上限走抽稀`() {
        val atLimit = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = EdgeLabelLimits.SPARSE_MAX_EDGES,
            tier = tier(2),
        )
        val overLimit = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = EdgeLabelLimits.SPARSE_MAX_EDGES + 1,
            tier = tier(2),
        )

        assertTrue(atLimit is EdgeLabelState.Sparse)
        assertEquals(EdgeLabelLimits.SPARSE_MAX_EDGES + 1, hidden(overLimit).hiddenCount)
    }

    // ── 拒绝分支 ──

    @Test
    fun `缩放档为null拒绝`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = null,
        )

        assertEquals(EdgeLabelRejectReason.UNKNOWN_ZOOM_TIER, rejected(state).reason)
    }

    @Test
    fun `野档序号拒绝`() {
        val wild = ZoomTier(index = 9, lowerBound = 3.0, showNodeLabel = true, showEdgeLabel = true)
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = wild,
        )

        assertEquals(EdgeLabelRejectReason.UNKNOWN_ZOOM_TIER, rejected(state).reason)
    }

    @Test
    fun `边数为负拒绝`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = -3,
            tier = tier(2),
        )

        assertEquals(EdgeLabelRejectReason.EDGE_COUNT_NEGATIVE, rejected(state).reason)
    }

    @Test
    fun `节点数为负拒绝`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = -2,
            edgeCount = 6,
            tier = tier(2),
        )

        assertEquals(EdgeLabelRejectReason.NODE_COUNT_NEGATIVE, rejected(state).reason)
    }

    @Test
    fun `密度上限为0拒绝`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = tier(2),
            budget = budget(cap = 0),
        )

        assertEquals(EdgeLabelRejectReason.INVALID_DENSITY_CAP, rejected(state).reason)
    }

    @Test
    fun `密度上限为负拒绝`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = tier(2),
            budget = budget(cap = -1),
        )

        assertEquals(EdgeLabelRejectReason.INVALID_DENSITY_CAP, rejected(state).reason)
    }

    @Test
    fun `拒绝详情带回非法输入说明`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = -2,
            edgeCount = 6,
            tier = tier(2),
        )

        assertTrue(rejected(state).detail.contains("-2"))
    }

    // ── 小规模与幂等 / 确定序 ──

    @Test
    fun `单边全显`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 2,
            edgeCount = 1,
            tier = tier(2),
        )

        assertEquals(1, full(state).edgeCount)
    }

    @Test
    fun `无边全显空态`() {
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 5,
            edgeCount = 0,
            tier = tier(2),
        )

        assertEquals(0, full(state).edgeCount)
    }

    @Test
    fun `两次求解幂等逐字段一致`() {
        val first = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = 24,
            tier = tier(2),
        )
        val second = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = 24,
            tier = tier(2),
        )

        assertEquals(first, second)
    }

    @Test
    fun `多组输入按固定序重复求解结果稳定`() {
        val samples = listOf(13, 17, 24, 31, 40)

        val firstPass = samples.map {
            EdgeLabelDensityResolver.resolve(nodeCount = 10, edgeCount = it, tier = tier(2))
        }
        val secondPass = samples.map {
            EdgeLabelDensityResolver.resolve(nodeCount = 10, edgeCount = it, tier = tier(2))
        }

        assertEquals(firstPass, secondPass)
    }

    @Test
    fun `大样本抽样抽稀守恒且间隔不小于1`() {
        val samples = listOf(13, 17, 24, 31, 40)

        for (edges in samples) {
            val state = EdgeLabelDensityResolver.resolve(
                nodeCount = 10,
                edgeCount = edges,
                tier = tier(2),
            )
            val sparse = sparse(state)
            assertTrue(sparse.interval >= 1)
            assertTrue(sparse.shownCount >= 0)
            assertEquals(edges, sparse.shownCount + sparse.hiddenCount)
        }
    }
}
