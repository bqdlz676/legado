package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 连线标签密度决策表回归 pin2（AssocPin2 前缀，本单专属；与 WB215 的 AssocPinEdgeLabel 系列区分）。
 *
 * 只钉既有行为，不引入新语义（W22）；既有 [EdgeLabelDensityResolverTest] 与 WB215
 * [AssocPinEdgeLabelContractTest] 已覆盖三档主路径、默认预算回源与部分闸门序，本件只补其未钉的
 * 决策表角：剩余闸门先后次序、奇数边数抽稀算术精确值、双等值边界、拒绝详情取值、零档关闭、拒绝态幂等。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/association/EdgeLabelState.kt
 *  - app/src/main/java/io/legado/app/ui/association/EdgeLabelDensityResolver.kt
 *
 * 纯 JVM，不引平台 / 视图类型；每条断言注释注明被 pin 的源码行号；常量沿用既有实现，不新增口径。
 */
class AssocPin2DensityContractTest {

    private fun tier(index: Int): ZoomTier =
        GraphZoomLimits.DEFAULT_TIERS.first { it.index == index }

    private fun rejected(state: EdgeLabelState): EdgeLabelState.Rejected =
        state as EdgeLabelState.Rejected

    private fun sparse(state: EdgeLabelState): EdgeLabelState.Sparse =
        state as EdgeLabelState.Sparse

    private fun hidden(state: EdgeLabelState): EdgeLabelState.Hidden =
        state as EdgeLabelState.Hidden

    @Test
    fun `闸门序边数负先于密度上限非正`() {
        // Resolver L47 闸门②（边数负）先于 L63 闸门④（密度上限非正）；两者同犯时应归边数负。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = -1,
            tier = tier(2),
            budget = EdgeLabelBudget(densityCap = 0),
        )

        assertEquals(EdgeLabelRejectReason.EDGE_COUNT_NEGATIVE, rejected(state).reason)
    }

    @Test
    fun `闸门序档位未知先于节点数负`() {
        // Resolver L39 闸门①（档位未知）先于 L55 闸门③（节点数负）；两者同犯时应归档位未知。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = -2,
            edgeCount = 6,
            tier = null,
        )

        assertEquals(EdgeLabelRejectReason.UNKNOWN_ZOOM_TIER, rejected(state).reason)
    }

    @Test
    fun `抽稀奇数边数间隔显示隐藏精确守恒`() {
        // Resolver L91 间隔 = ceil(13/12)=2；L92 显示 = ceil(13/2)=7；L93 隐藏 = 13−7=6。
        // 沿用既有 DENSITY_CAP=12（EdgeLabelState.kt:71），不新增口径。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 10,
            edgeCount = 13,
            tier = tier(2),
        )

        val sparse = sparse(state)
        assertEquals(2, sparse.interval)
        assertEquals(7, sparse.shownCount)
        assertEquals(6, sparse.hiddenCount)
        assertEquals(13, sparse.shownCount + sparse.hiddenCount)
    }

    @Test
    fun `节点数恰为全显上限边数超全显上限落抽稀`() {
        // Resolver L81 全显要求双侧 ≤；节点数取 NODE_FULL_MAX 等值、边数超 FULL_MAX_EDGES，
        // L86 未超抽稀上限，落 L91-98 抽稀分支。常量见 EdgeLabelState.kt:50 / :64。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = EdgeLabelLimits.NODE_FULL_MAX,
            edgeCount = 20,
            tier = tier(2),
        )

        val sparse = sparse(state)
        // 20 / 12 上取整间隔 2，显示 10、隐藏 10；守恒式见 L93。
        assertEquals(2, sparse.interval)
        assertEquals(10, sparse.shownCount)
        assertEquals(10, sparse.hiddenCount)
    }

    @Test
    fun `密度上限非正拒绝详情带回上限取值`() {
        // Resolver L63-67 闸门④：densityCap=0 入口即拒，detail 须带回非法上限取值。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = tier(2),
            budget = EdgeLabelBudget(densityCap = 0),
        )

        val rejected = rejected(state)
        assertEquals(EdgeLabelRejectReason.INVALID_DENSITY_CAP, rejected.reason)
        assertTrue(rejected.detail.contains("0"))
    }

    @Test
    fun `零档边标签关闭整层隐藏回报全部边数`() {
        // Resolver L76-78：档位开关关闭（0 档 showEdgeLabel=false，见 GraphZoomState.kt:73），
        // 整层隐藏并回报全部边数，不进抽稀分支。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = tier(0),
        )

        assertEquals(6, hidden(state).hiddenCount)
    }

    @Test
    fun `双等值边界节点边数均达全显上限全显`() {
        // Resolver L81 全显条件为 ≤ 双侧上限；节点数 = NODE_FULL_MAX、边数 = FULL_MAX_EDGES
        // 两条等值同时成立，仍应全显。常量见 EdgeLabelState.kt:50 / :64。
        val state = EdgeLabelDensityResolver.resolve(
            nodeCount = EdgeLabelLimits.NODE_FULL_MAX,
            edgeCount = EdgeLabelLimits.FULL_MAX_EDGES,
            tier = tier(2),
        )

        assertTrue(state is EdgeLabelState.FullShown)
        assertEquals(EdgeLabelLimits.FULL_MAX_EDGES, (state as EdgeLabelState.FullShown).edgeCount)
    }

    @Test
    fun `拒绝态同输入两次求解逐字段一致`() {
        // Resolver L39-43 纯函数出口：不读时钟、不用随机数，同一拒绝输入两次调用逐字段一致。
        val first = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = null,
        )
        val second = EdgeLabelDensityResolver.resolve(
            nodeCount = 8,
            edgeCount = 6,
            tier = null,
        )

        assertEquals(first, second)
    }
}
