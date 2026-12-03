package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 连线标签密度决策表回归 pin（AssocPin 前缀，本单专属）。
 *
 * 只钉既有行为，不引入新语义；既有 [EdgeLabelDensityResolverTest] 已覆盖三档主路径与多数拒绝分支，
 * 本件只补既有测试未钉的缺口：默认预算回源常量、节点规模边界等值、闸门先后次序、
 * 档位关闭优先于抽稀上限、无边短路先于节点规模降级。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/association/EdgeLabelState.kt
 *  - app/src/main/java/io/legado/app/ui/association/EdgeLabelDensityResolver.kt
 *
 * 纯 JVM，不引平台 / 视图类型；每条断言注释注明被 pin 的源码行号。
 */
class AssocPinEdgeLabelContractTest {

    private fun tier(index: Int): ZoomTier =
        GraphZoomLimits.DEFAULT_TIERS.first { it.index == index }

    private fun rejected(state: EdgeLabelState): EdgeLabelState.Rejected =
        state as EdgeLabelState.Rejected

    private fun sparse(state: EdgeLabelState): EdgeLabelState.Sparse =
        state as EdgeLabelState.Sparse

    private fun hidden(state: EdgeLabelState): EdgeLabelState.Hidden =
        state as EdgeLabelState.Hidden

    @Test
    fun `默认预算四项回源集中阈值常量`() {
        val budget = EdgeLabelBudget.Default

        // EdgeLabelState.kt:84-87 默认字段回源 EdgeLabelLimits；常量取值见 :50 / :57 / :64 / :71。
        assertEquals(EdgeLabelLimits.FULL_MAX_EDGES, budget.fullMaxEdges)
        assertEquals(EdgeLabelLimits.SPARSE_MAX_EDGES, budget.sparseMaxEdges)
        assertEquals(EdgeLabelLimits.NODE_FULL_MAX, budget.nodeFullMax)
        assertEquals(EdgeLabelLimits.DENSITY_CAP, budget.densityCap)
    }

    @Test
    fun `节点数恰为全显上限且边数少全显`() {
        // Resolver L81 全显条件为 ≤ 双侧上限；节点数取 NODE_FULL_MAX 等值边界仍应全显。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = EdgeLabelLimits.NODE_FULL_MAX,
            edgeCount = 6,
            tier = tier(2),
        )

        assertTrue(state is EdgeLabelState.FullShown)
        assertEquals(6, (state as EdgeLabelState.FullShown).edgeCount)
    }

    @Test
    fun `节点数超全显上限一条降级抽稀且守恒`() {
        // Resolver L81 节点数 > nodeFullMax 不进全显；L86 未超抽稀上限，落抽稀分支 L91-98。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = EdgeLabelLimits.NODE_FULL_MAX + 1,
            edgeCount = 6,
            tier = tier(2),
        )

        val sparse = sparse(state)
        // 6 / 12 上取整间隔 1，显示 6、隐藏 0；守恒式见 L93。
        assertEquals(1, sparse.interval)
        assertEquals(6, sparse.shownCount + sparse.hiddenCount)
    }

    @Test
    fun `闸门序档位未知先于边数负`() {
        // Resolver L39 闸门①（档位未知）先于 L47 闸门②（边数负）；两者同犯时应归档位未知。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = -3,
            tier = null,
        )

        assertEquals(EdgeLabelRejectReason.UNKNOWN_ZOOM_TIER, rejected(state).reason)
    }

    @Test
    fun `闸门序边数负先于节点数负`() {
        // Resolver L47 闸门②（边数负）先于 L55 闸门③（节点数负）；两者同犯时应归边数负。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = -2,
            edgeCount = -1,
            tier = tier(2),
        )

        assertEquals(EdgeLabelRejectReason.EDGE_COUNT_NEGATIVE, rejected(state).reason)
    }

    @Test
    fun `闸门序节点数负先于密度上限非正`() {
        // Resolver L55 闸门③（节点数负）先于 L63 闸门④（密度上限非正）；两者同犯时应归节点数负。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = -1,
            edgeCount = 6,
            tier = tier(2),
            budget = EdgeLabelBudget(densityCap = 0),
        )

        assertEquals(EdgeLabelRejectReason.NODE_COUNT_NEGATIVE, rejected(state).reason)
    }

    @Test
    fun `档位关闭即便边数超抽稀上限仍整层隐藏`() {
        // Resolver L76 档位开关关闭先于 L86 抽稀上限判定；远观档不露边标签，整层隐藏并回报全部边数。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 30,
            edgeCount = EdgeLabelLimits.SPARSE_MAX_EDGES + 10,
            tier = tier(1),
        )

        assertEquals(EdgeLabelLimits.SPARSE_MAX_EDGES + 10, hidden(state).hiddenCount)
    }

    @Test
    fun `无边即便节点超全显上限直接全显空态`() {
        // Resolver L71 无边短路先于 L81 节点规模降级；无边不进抽稀与节点规模分支。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = EdgeLabelLimits.NODE_FULL_MAX + 10,
            edgeCount = 0,
            tier = tier(2),
        )

        assertTrue(state is EdgeLabelState.FullShown)
        assertEquals(0, (state as EdgeLabelState.FullShown).edgeCount)
    }
}
