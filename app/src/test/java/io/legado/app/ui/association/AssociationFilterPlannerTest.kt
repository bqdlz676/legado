package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB169 · 节点类型过滤状态机单测：单选一类、多选两类、全选全可见、全不选全隐、隐藏计数、
 * 未知类型键拒绝、空节点集拒绝、类型键空白拒绝、节点数超上限拒绝、类型数超上限拒绝、稳定序、
 * 幂等、确定序、单节点、边界恰为上限、大样本抽样、事件留痕、勾选空白键拒绝、reduce 回退前快照。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断可见标识清单、隐藏计数、全隐标记、
 * 勾选键快照与原因码。
 */
class AssociationFilterPlannerTest {

    private fun node(id: String, type: String): AssociationFilterNode =
        AssociationFilterNode(nodeId = id, typeKey = type)

    private fun selection(vararg keys: String): Set<String> = keys.toSet()

    private fun compute(
        nodes: List<AssociationFilterNode>,
        selected: Set<String>,
    ): AssociationFilterState = AssociationFilterPlanner.compute(nodes, selected)

    private fun computed(state: AssociationFilterState): AssociationFilterState.Computed =
        state as AssociationFilterState.Computed

    private fun rejected(state: AssociationFilterState): AssociationFilterState.Rejected =
        state as AssociationFilterState.Rejected

    // ── 主路径 ──

    @Test
    fun `单选一类只保留该类型节点`() {
        val nodes = listOf(
            node("a1", "主角"),
            node("a2", "配角"),
            node("a3", "反派"),
            node("a4", "主角"),
        )

        val result = computed(compute(nodes, selection("主角")))

        assertEquals(listOf("a1", "a4"), result.visibleNodeIds)
        assertEquals(2, result.hiddenCount)
        assertFalse(result.hiddenAll)
        assertEquals(listOf("主角"), result.selectedTypeKeys)
        assertEquals(4, result.totalCount)
    }

    @Test
    fun `多选两类保留两类节点`() {
        val nodes = listOf(
            node("b1", "主角"),
            node("b2", "配角"),
            node("b3", "反派"),
            node("b4", "配角"),
        )

        val result = computed(compute(nodes, selection("主角", "配角")))

        assertEquals(listOf("b1", "b2", "b4"), result.visibleNodeIds)
        assertEquals(1, result.hiddenCount)
        assertFalse(result.hiddenAll)
        assertEquals(listOf("主角", "配角"), result.selectedTypeKeys)
    }

    @Test
    fun `全选在册类型等于全可见`() {
        val nodes = listOf(
            node("c1", "主角"),
            node("c2", "配角"),
            node("c3", "反派"),
        )

        val result = computed(compute(nodes, selection("主角", "配角", "反派")))

        assertEquals(listOf("c1", "c2", "c3"), result.visibleNodeIds)
        assertEquals(0, result.hiddenCount)
        assertFalse(result.hiddenAll)
    }

    @Test
    fun `全不选空勾选集视为全隐显式态`() {
        val nodes = listOf(
            node("d1", "主角"),
            node("d2", "配角"),
        )

        val result = computed(compute(nodes, selection()))

        assertTrue(result.visibleNodeIds.isEmpty())
        assertEquals(2, result.hiddenCount)
        assertTrue(result.hiddenAll)
        assertTrue(result.selectedTypeKeys.isEmpty())
        assertEquals(2, result.totalCount)
    }

    @Test
    fun `隐藏计数等于总数减可见条数`() {
        val nodes = buildSample(size = 27)

        val result = computed(compute(nodes, selection("主角")))

        val expectedVisible = nodes.filter { it.typeKey == "主角" }.map { it.nodeId }.sorted()
        assertEquals(expectedVisible, result.visibleNodeIds)
        assertEquals(nodes.size - expectedVisible.size, result.hiddenCount)
        assertEquals(nodes.size, result.totalCount)
    }

    // ── 拒绝分支 ──

    @Test
    fun `未知类型键拒绝带原因码`() {
        val nodes = listOf(node("e1", "主角"), node("e2", "配角"))

        val result = rejected(compute(nodes, selection("主角", "幽灵")))

        assertEquals(AssociationFilterRejectReason.UNKNOWN_TYPE_KEY, result.reason)
        assertTrue(result.detail.contains("幽灵"))
    }

    @Test
    fun `空节点集拒绝`() {
        val result = rejected(compute(emptyList(), selection()))

        assertEquals(AssociationFilterRejectReason.EMPTY_NODE_SET, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `节点类型键空白拒绝`() {
        val nodes = listOf(node("f1", "主角"), node("f2", "  "))

        val result = rejected(compute(nodes, selection("主角")))

        assertEquals(AssociationFilterRejectReason.BLANK_TYPE_KEY, result.reason)
        assertTrue(result.detail.contains("f2"))
    }

    @Test
    fun `勾选集混入空白键拒绝`() {
        val nodes = listOf(node("g1", "主角"))

        val result = rejected(compute(nodes, selection("主角", " ")))

        assertEquals(AssociationFilterRejectReason.BLANK_TYPE_KEY, result.reason)
        assertTrue(result.detail.isNotEmpty())
    }

    @Test
    fun `节点数超上限拒绝`() {
        val nodes = buildSample(size = AssociationFilterLimits.MAX_NODE_COUNT + 1)

        val result = rejected(compute(nodes, selection("主角")))

        assertEquals(AssociationFilterRejectReason.NODE_COUNT_EXCEEDED, result.reason)
        assertTrue(result.detail.contains(AssociationFilterLimits.MAX_NODE_COUNT.toString()))
    }

    @Test
    fun `类型数超上限拒绝`() {
        val nodes = (1..AssociationFilterLimits.MAX_TYPE_COUNT + 1).map {
            node("t$it", "类型$it")
        }

        val result = rejected(compute(nodes, selection("类型1")))

        assertEquals(AssociationFilterRejectReason.TYPE_COUNT_EXCEEDED, result.reason)
        assertTrue(result.detail.contains(AssociationFilterLimits.MAX_TYPE_COUNT.toString()))
    }

    // ── 序与幂等 ──

    @Test
    fun `可见标识按节点标识字典序稳定输出`() {
        val nodes = listOf(
            node("z9", "主角"),
            node("m3", "主角"),
            node("a1", "主角"),
            node("k7", "配角"),
        )

        val result = computed(compute(nodes, selection("主角")))

        assertEquals(listOf("a1", "m3", "z9"), result.visibleNodeIds)
    }

    @Test
    fun `同一输入两次计算幂等逐字段一致`() {
        val nodes = listOf(
            node("h1", "主角"),
            node("h2", "配角"),
            node("h3", "主角"),
        )
        val first = computed(compute(nodes, selection("主角")))
        val second = computed(compute(nodes, selection("主角")))

        assertEquals(first.visibleNodeIds, second.visibleNodeIds)
        assertEquals(first.hiddenCount, second.hiddenCount)
        assertEquals(first.hiddenAll, second.hiddenAll)
        assertEquals(first.selectedTypeKeys, second.selectedTypeKeys)
        assertEquals(first.totalCount, second.totalCount)
    }

    @Test
    fun `不同插入序确定序一致不依赖集合hash序`() {
        val orderA = listOf(node("n3", "主角"), node("n1", "主角"), node("n2", "配角"))
        val orderB = listOf(node("n2", "配角"), node("n3", "主角"), node("n1", "主角"))

        val a = computed(compute(orderA, selection("主角")))
        val b = computed(compute(orderB, selection("主角")))

        assertEquals(a.visibleNodeIds, b.visibleNodeIds)
        assertEquals(a.hiddenCount, b.hiddenCount)
    }

    // ── 边界 ──

    @Test
    fun `单节点命中与未命中`() {
        val hit = computed(compute(listOf(node("s1", "主角")), selection("主角")))
        assertEquals(listOf("s1"), hit.visibleNodeIds)
        assertEquals(0, hit.hiddenCount)
        assertFalse(hit.hiddenAll)

        // 勾选到节点清单里不存在的类型键，按未知类型键拒绝（不静默退成全隐命中态）。
        val miss = rejected(compute(listOf(node("s2", "配角")), selection("主角")))
        assertEquals(AssociationFilterRejectReason.UNKNOWN_TYPE_KEY, miss.reason)
    }

    @Test
    fun `节点数恰为上限通过`() {
        val nodes = buildSample(size = AssociationFilterLimits.MAX_NODE_COUNT)

        val result = computed(compute(nodes, selection("主角")))

        assertEquals(nodes.size, result.totalCount)
        assertTrue(result.hiddenCount >= 0)
    }

    @Test
    fun `类型数恰为上限通过`() {
        val types = (1..AssociationFilterLimits.MAX_TYPE_COUNT).map { "类型$it" }
        val nodes = types.mapIndexed { index, type -> node("u${index + 1}", type) }

        val result = computed(compute(nodes, selection(*types.toTypedArray())))

        assertEquals(types.size, result.visibleNodeIds.size)
        assertEquals(0, result.hiddenCount)
    }

    @Test
    fun `大样本抽样可见与隐藏对账`() {
        val nodes = buildSample(size = 27)

        val result = computed(compute(nodes, selection("主角", "配角")))

        val expectedVisible = nodes
            .filter { it.typeKey == "主角" || it.typeKey == "配角" }
            .map { it.nodeId }
            .sorted()
        assertEquals(expectedVisible, result.visibleNodeIds)
        assertEquals(nodes.size - expectedVisible.size, result.hiddenCount)
        assertEquals(expectedVisible.isEmpty(), result.hiddenAll)
    }

    // ── 事件留痕 ──

    @Test
    fun `reduce 拒绝态回退前快照并留原因码`() {
        val base = AssociationFilterPlanner.reduce(
            AssociationFilterPlanner.compute(emptyList(), selection()),
            AssociationFilterEvent.Apply(
                listOf(node("v1", "主角"), node("v2", "配角")),
                selection("主角"),
            ),
        )
        val baseComputed = computed(base)
        assertEquals(listOf("v1"), baseComputed.visibleNodeIds)

        val rejected = AssociationFilterPlanner.reduce(
            base,
            AssociationFilterEvent.Apply(
                listOf(node("v1", "主角"), node("v2", "配角")),
                selection("主角", "未在册类型"),
            ),
        )
        val r = rejected(rejected)

        assertEquals(AssociationFilterRejectReason.UNKNOWN_TYPE_KEY, r.reason)
        assertTrue(r.stateBefore is AssociationFilterState.Computed)
        assertEquals(listOf("v1"), r.snapshotVisibleNodeIds)
    }

    @Test
    fun `拒绝态快照取值口径与无前快照回退`() {
        val first = rejected(compute(emptyList(), selection()))
        assertTrue(first.snapshotVisibleNodeIds.isEmpty())
        assertEquals(0, first.snapshotHiddenCount)

        val base = computed(compute(listOf(node("w1", "主角")), selection("主角")))
        val afterReject = AssociationFilterState.Rejected(
            reason = AssociationFilterRejectReason.UNKNOWN_TYPE_KEY,
            detail = "留痕",
            stateBefore = base,
        )
        assertEquals(listOf("w1"), afterReject.snapshotVisibleNodeIds)
        assertEquals(0, afterReject.snapshotHiddenCount)
    }

    private fun buildSample(size: Int): List<AssociationFilterNode> {
        val types = listOf("主角", "配角", "反派")
        return (1..size).map { index ->
            node("n${index.toString().padStart(2, '0')}", types[index % types.size])
        }
    }
}
