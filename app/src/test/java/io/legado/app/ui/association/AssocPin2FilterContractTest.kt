package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 节点类型过滤决策表回归 pin2（AssocPin2 前缀，本单专属；与 WB215 既有 Pin 系列区分）。
 *
 * 只钉既有行为，不引入新语义（W22）；既有 [AssociationFilterPlannerTest] 已覆盖单选 / 多选 /
 * 全选 / 全隐主路径与多数拒绝分支，本件只补其未钉的闸门先后次序、trim 归一、勾选快照回带、
 * 归约已计算分支透传、类型去重计数等决策表角。
 *
 * 被 pin 源码：
 *  - app/src/main/java/io/legado/app/ui/association/AssociationFilterState.kt
 *  - app/src/main/java/io/legado/app/ui/association/AssociationFilterPlanner.kt
 *
 * 纯 JVM，不引平台 / 视图类型；每条断言注释注明被 pin 的源码行号；阈值沿用既有实现，不新增口径。
 */
class AssocPin2FilterContractTest {

    private fun node(id: String, type: String): AssociationFilterNode =
        AssociationFilterNode(nodeId = id, typeKey = type)

    private fun selection(vararg keys: String): Set<String> = keys.toSet()

    private fun computed(state: AssociationFilterState): AssociationFilterState.Computed =
        state as AssociationFilterState.Computed

    private fun rejected(state: AssociationFilterState): AssociationFilterState.Rejected =
        state as AssociationFilterState.Rejected

    @Test
    fun `闸门序空节点集先于勾选空白键`() {
        // Planner L37 闸门①（节点集为空）先于 L82 闸门⑤（勾选键空白）；两者同犯时应归空节点集。
        val state = AssociationFilterPlanner.compute(emptyList(), selection(" "))

        assertEquals(AssociationFilterRejectReason.EMPTY_NODE_SET, rejected(state).reason)
    }

    @Test
    fun `闸门序节点数超限先于节点类型空白`() {
        // Planner L46 闸门②（节点数超上限）先于 L56 闸门③（节点类型键空白）；两者同犯时应归超上限。
        val nodes = buildSample(AssociationFilterLimits.MAX_NODE_COUNT + 1)
            .toMutableList()
            .also { it[it.lastIndex] = node("blank", "  ") }

        val state = AssociationFilterPlanner.compute(nodes, selection("主角"))

        assertEquals(AssociationFilterRejectReason.NODE_COUNT_EXCEEDED, rejected(state).reason)
    }

    @Test
    fun `闸门序节点类型空白先于类型数超限`() {
        // Planner L56 闸门③（节点类型键空白）先于 L70 闸门④（类型数超上限）；两者同犯时应归空白键。
        val nodes = buildList {
            add(node("blank", "  "))
            for (index in 1..AssociationFilterLimits.MAX_TYPE_COUNT + 1) {
                add(node("t$index", "类型$index"))
            }
        }

        val state = AssociationFilterPlanner.compute(nodes, selection("类型1"))

        assertEquals(AssociationFilterRejectReason.BLANK_TYPE_KEY, rejected(state).reason)
    }

    @Test
    fun `闸门序勾选空白键先于未知类型键`() {
        // Planner L82 闸门⑤（勾选集空白键）先于 L92 闸门⑥（未知类型键）；两者同犯时应归空白键。
        val nodes = listOf(node("g1", "主角"))

        val state = AssociationFilterPlanner.compute(nodes, selection(" ", "幽灵"))

        assertEquals(AssociationFilterRejectReason.BLANK_TYPE_KEY, rejected(state).reason)
    }

    @Test
    fun `节点类型键trim归一后命中勾选`() {
        // Planner L65：在册类型键先 trim 归一再与勾选键匹配；两侧空白不影响命中。
        val nodes = listOf(node("x1", " 主角 "))

        val state = computed(AssociationFilterPlanner.compute(nodes, selection("主角")))

        assertEquals(listOf("x1"), state.visibleNodeIds)
        assertEquals(0, state.hiddenCount)
    }

    @Test
    fun `勾选键快照trim归一且字典序回带`() {
        // Planner L80 勾选键 trim 归一；L112 生效勾选键快照按字典序稳定输出。
        val nodes = listOf(node("k1", "主角"), node("k2", "配角"))

        val state = computed(
            AssociationFilterPlanner.compute(nodes, selection(" 配角 ", "主角")),
        )

        assertEquals(listOf("主角", "配角"), state.selectedTypeKeys)
    }

    @Test
    fun `归约已计算分支透传本轮结果不挂旧快照`() {
        // Planner L131-132：Apply 计算通过时直接回已计算态，不保留旧快照；拒绝分支才 copy stateBefore。
        val base = computed(
            AssociationFilterPlanner.compute(
                listOf(node("b1", "主角"), node("b2", "配角")),
                selection("主角"),
            ),
        )
        val afterApply = AssociationFilterPlanner.reduce(
            base,
            AssociationFilterEvent.Apply(
                listOf(node("n1", "配角"), node("n2", "配角")),
                selection("配角"),
            ),
        )

        val result = computed(afterApply)
        assertEquals(listOf("n1", "n2"), result.visibleNodeIds)
        assertEquals(2, result.totalCount)
    }

    @Test
    fun `同类型重复节点不重复计入类型上限`() {
        // Planner L66 去重类型条数；L70 类型数上限按 distinct 计数，同类型多节点不重复占额。
        // 沿用既有 MAX_TYPE_COUNT=8（AssociationFilterState.kt:65），不新增口径。
        val types = (1..AssociationFilterLimits.MAX_TYPE_COUNT).map { "类型$it" }
        val nodes = buildList {
            add(node("d1", types[0]))
            add(node("d2", types[0]))
            types.drop(1).forEachIndexed { index, type -> add(node("d${index + 3}", type)) }
        }

        val state = computed(AssociationFilterPlanner.compute(nodes, selection(*types.toTypedArray())))

        assertEquals(nodes.size, state.visibleNodeIds.size)
        assertEquals(0, state.hiddenCount)
    }

    private fun buildSample(size: Int): List<AssociationFilterNode> {
        val types = listOf("主角", "配角", "反派")
        return (1..size).map { index ->
            node("n${index.toString().padStart(2, '0')}", types[index % types.size])
        }
    }
}
