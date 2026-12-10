package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 节点标签避让排布器决策表回归 pin（AssocPin 前缀，本单专属）。
 *
 * 只钉既有行为，不引入新语义；既有 [NodeLabelPlacerTest] 已覆盖六方位落位 / 全撞降级 /
 * 多数拒绝分支与确定性迁移，本件只补既有测试未钉的缺口：默认配置回源常量、方位固定次序、
 * 负预算 / X 向无穷 / 负宽度分支、重复 id 文案回显、预算耗尽关阀后续节点归属、降级与排布账实相符。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/association/NodeLabelPlacer.kt
 *  - app/src/main/java/io/legado/app/ui/association/NodeLabelLayoutState.kt
 *
 * 纯 JVM，不引平台 / 视图类型；每条断言注释注明被 pin 的源码行号。
 */
class AssocPinNodeLabelContractTest {

    private fun node(
        id: String,
        x: Double,
        y: Double,
        w: Double = 40.0,
        h: Double = 16.0,
    ) = LabelNodeInput(id, x, y, w, h, id)

    private fun rejectedOf(state: LabelLayoutState) = state as LabelLayoutState.Rejected

    private fun degradedOf(state: LabelLayoutState) = state as LabelLayoutState.Degraded

    @Test
    fun `默认配置回源避让集中常量`() {
        val config = LabelLayoutConfig.Default

        // NodeLabelLayoutState.kt:137 / :143 常量；:153-154 默认字段回源。
        assertEquals(LabelLayoutLimits.DEFAULT_GAP_PX, config.gapPx, 1e-12)
        assertEquals(LabelLayoutLimits.DEFAULT_MAX_OCCLUSIONS, config.maxOcclusionCount)
    }

    @Test
    fun `候选方位固定试位次序钉死`() {
        // NodeLabelLayoutState.kt:82-89 试位次序写死，不依赖 hash 序；同输入两次运行逐位一致。
        assertEquals(
            listOf(
                LabelDirection.RIGHT,
                LabelDirection.LEFT,
                LabelDirection.TOP,
                LabelDirection.BOTTOM,
                LabelDirection.TOP_RIGHT,
                LabelDirection.BOTTOM_RIGHT,
            ),
            DIRECTION_ORDER,
        )
    }

    @Test
    fun `遮挡预算为负拒绝 INVALID_CONFIG`() {
        // Placer.kt:38 预算 ≤0 即拒；既有测试钉过预算为 0，本件补负值分支。
        val state = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0)),
            LabelLayoutConfig(maxOcclusionCount = -1),
        )

        assertEquals(LabelRejectReason.INVALID_CONFIG, rejectedOf(state).reason)
    }

    @Test
    fun `圆心 X 坐标无穷拒绝 NON_FINITE_COORD`() {
        // Placer.kt:48 圆心坐标有限性校验；既有测试钉过 Y 向无穷与 NaN，本件补 X 向无穷分支。
        val state = NodeLabelPlacer.place(
            listOf(node("a", Double.POSITIVE_INFINITY, 0.0)),
            LabelLayoutConfig.Default,
        )

        assertEquals(LabelRejectReason.NON_FINITE_COORD, rejectedOf(state).reason)
    }

    @Test
    fun `标签宽为负拒绝 SIZE_NON_POSITIVE`() {
        // Placer.kt:54 宽高 ≤0 矩形无内缩口径；既有测试钉过零宽与负高，本件补负宽分支。
        val state = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0, w = -1.0, h = 16.0)),
            LabelLayoutConfig.Default,
        )

        assertEquals(LabelRejectReason.SIZE_NON_POSITIVE, rejectedOf(state).reason)
    }

    @Test
    fun `重复 id 拒绝详情回显重复标识`() {
        // Placer.kt:67-71 身份消歧失败入口即拒，detail 回显重复 id；既有测试只钉原因码，本件补文案留痕。
        val state = NodeLabelPlacer.place(
            listOf(node("dup", 0.0, 0.0), node("dup", 120.0, 0.0)),
            LabelLayoutConfig.Default,
        )

        assertEquals(LabelRejectReason.DUPLICATE_ID, rejectedOf(state).reason)
        assertTrue(rejectedOf(state).detail.contains("dup"))
    }

    @Test
    fun `预算耗尽后后续节点一并隐藏且归预算耗尽`() {
        // Placer.kt:84 关阀后后续节点不再试位；L96 达预算关阀；L123 原因码归 OCCLUSION_BUDGET_EXHAUSTED。
        val state = NodeLabelPlacer.place(
            listOf(node("a", 30.0, 0.0), node("b", 0.0, 0.0), node("c", 60.0, 0.0)),
            LabelLayoutConfig(maxOcclusionCount = 1),
        )
        val degraded = degradedOf(state)

        assertEquals(setOf("b", "c"), degraded.hiddenIds)
        assertEquals(setOf("a"), degraded.boxes.map { it.id }.toSet())
        assertEquals(LabelDegradeReason.OCCLUSION_BUDGET_EXHAUSTED, degraded.reason)
    }

    @Test
    fun `降级集与排布集合计覆盖全部输入节点`() {
        // Placer.kt:106 全撞隐藏、L109 落位入账；隐藏 + 落位守恒，不静默丢条。
        val state = NodeLabelPlacer.place(
            listOf(
                node("t", 0.0, 0.0),
                node("l", -28.0, 0.0),
                node("r", 28.0, 0.0),
            ),
            LabelLayoutConfig.Default,
        )
        val degraded = degradedOf(state)

        assertEquals(3, degraded.boxes.size + degraded.hiddenIds.size)
    }
}
