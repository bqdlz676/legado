package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB94 · 节点分组色档分配器单测：单组一档、两组两档、超档复用回报、空白键默认档、
 * 重复 id 拒绝、空调色板拒绝、图例计数、字典序稳定、幂等、单节点、全未分组、复用累计、
 * 乱序同果、正好用满、色档键在册、大节点集抽样，外加默认档越册、重着色空白与重置边界。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型，也断档位键、图例条数、节点数与原因码。
 */
class NodeColorAssignerTest {

    private fun node(id: String, groupKey: String) = ColorNode(id, groupKey)

    private val palette: List<String> = NodeColorLimits.DEFAULT_PALETTE_SLOTS

    private fun asColored(state: NodeColorState) = state as NodeColorState.Colored

    private fun asUngrouped(state: NodeColorState) = state as NodeColorState.Ungrouped

    private fun asRejected(state: NodeColorState) = state as NodeColorState.Rejected

    private fun assignmentsById(state: NodeColorState): Map<String, ColorAssignment> =
        asColored(state).assignments.associateBy { it.id }

    // ── 主路径：分组取档 ──

    @Test
    fun `单组一档`() {
        val result = NodeColorAssigner.assign(
            listOf(node("n1", "主角"), node("n2", "主角")),
        )

        val colored = asColored(result)
        assertEquals(1, colored.legend.size)
        assertEquals(palette.first(), colored.legend.first().slotKey)
        assertEquals(0, colored.reuseCount)
        assertTrue(colored.assignments.all { it.slotKey == palette.first() })
    }

    @Test
    fun `两组两档`() {
        val result = NodeColorAssigner.assign(
            listOf(node("n1", "配角"), node("n2", "路人")),
        )

        val legend = asColored(result).legend
        assertEquals(2, legend.size)
        assertEquals(palette[0], legend[0].slotKey)
        assertEquals(palette[1], legend[1].slotKey)
        assertFalse(legend[0].slotKey == legend[1].slotKey)
    }

    @Test
    fun `超档数复用并回报`() {
        val groups = (1..7).map { "g$it" }
        val nodes = groups.map { node("n-$it", it) }

        val colored = asColored(NodeColorAssigner.assign(nodes))

        assertEquals(1, colored.reuseCount)
        val seventh = colored.assignments.first { it.groupKey == "g7" }
        assertEquals(palette.first(), seventh.slotKey)
        val reused = colored.legend.filter { it.slotKey == palette.first() }
        assertEquals(2, reused.size)
    }

    @Test
    fun `空白键归默认档`() {
        val result = NodeColorAssigner.assign(
            listOf(node("n1", "主角"), node("n2", "   ")),
        )

        val colored = asColored(result)
        val blank = colored.assignments.first { it.id == "n2" }
        assertEquals(NodeColorLimits.DEFAULT_SLOT_KEY, blank.slotKey)
        val defaultEntry = colored.legend.first { it.groupKey == NodeColorLimits.DEFAULT_GROUP_KEY }
        assertEquals(1, defaultEntry.nodeCount)
        assertEquals(NodeColorLimits.DEFAULT_SLOT_KEY, defaultEntry.slotKey)
    }

    @Test
    fun `单节点`() {
        val result = NodeColorAssigner.assign(listOf(node("only", "主角")))

        val colored = asColored(result)
        assertEquals(1, colored.assignments.size)
        assertEquals(1, colored.legend.size)
        assertEquals(palette.first(), colored.assignments.first().slotKey)
    }

    @Test
    fun `图例节点计数`() {
        val result = NodeColorAssigner.assign(
            listOf(
                node("a1", "主角"), node("a2", "主角"), node("a3", "主角"),
                node("b1", "配角"), node("b2", "配角"),
            ),
        )

        val colored = asColored(result)
        val legend = colored.legend.associateBy { it.groupKey }
        assertEquals(3, legend.getValue("主角").nodeCount)
        assertEquals(2, legend.getValue("配角").nodeCount)
        assertEquals(5, colored.assignments.size)
    }

    @Test
    fun `字典序稳定`() {
        val result = NodeColorAssigner.assign(
            listOf(node("c", "b"), node("a", "a"), node("b", "c")),
        )

        val keys = asColored(result).legend.map { it.groupKey }
        assertEquals(listOf("a", "b", "c"), keys)
    }

    @Test
    fun `幂等同输入两次一致`() {
        val nodes = listOf(node("x1", "主角"), node("x2", "配角"), node("x3", "路人"))

        val first = NodeColorAssigner.assign(nodes)
        val second = NodeColorAssigner.assign(nodes)

        assertEquals(assignmentsById(first), assignmentsById(second))
        assertEquals(asColored(first).legend, asColored(second).legend)
        assertEquals(asColored(first).reuseCount, asColored(second).reuseCount)
    }

    @Test
    fun `输入顺序打乱结果一致`() {
        val base = (0..5).map { node("n$it", "g$it") }
        val shuffled = base.reversed()

        val first = assignmentsById(NodeColorAssigner.assign(base))
        val second = assignmentsById(NodeColorAssigner.assign(shuffled))

        assertEquals(first.keys, second.keys)
        first.forEach { (id, assignment) ->
            assertEquals(assignment.slotKey, second.getValue(id).slotKey)
            assertEquals(assignment.groupKey, second.getValue(id).groupKey)
        }
    }

    @Test
    fun `调色板正好用满不复用`() {
        val nodes = (0..5).map { node("n$it", "g$it") }

        val colored = asColored(NodeColorAssigner.assign(nodes))

        assertEquals(0, colored.reuseCount)
        val usedSlots = colored.legend.map { it.slotKey }.toSet()
        assertEquals(6, usedSlots.size)
        assertEquals(palette.toSet(), usedSlots)
    }

    @Test
    fun `色档键均来自调色板`() {
        val custom = listOf("k1", "k2")
        val result = NodeColorAssigner.assign(
            listOf(node("n1", "甲"), node("n2", "乙"), node("n3", "丙")),
            palette = custom,
            defaultSlotKey = "k1",
        )

        asColored(result).assignments.forEach {
            assertTrue("档键 ${it.slotKey} 不在调色板内", it.slotKey in custom)
        }
    }

    @Test
    fun `大节点集抽样计数与复用`() {
        val nodes = (0 until 300).map { node("n$it", "g${it % 12}") }

        val colored = asColored(NodeColorAssigner.assign(nodes))

        assertEquals(300, colored.assignments.size)
        assertEquals(12, colored.legend.size)
        assertEquals(6, colored.reuseCount)
        colored.legend.forEach { entry ->
            assertEquals(25, entry.nodeCount)
            assertTrue(entry.slotKey in palette)
        }
        val total = colored.legend.sumOf { it.nodeCount }
        assertEquals(300, total)
    }

    // ── 边界：未分组与拒绝 ──

    @Test
    fun `全未分组归默认档`() {
        val result = NodeColorAssigner.assign(
            listOf(node("n1", ""), node("n2", "　"), node("n3", " ")),
        )

        val ungrouped = asUngrouped(result)
        assertEquals(3, ungrouped.nodeCount)
        assertEquals(NodeColorLimits.DEFAULT_SLOT_KEY, ungrouped.defaultSlotKey)
        assertTrue(ungrouped.assignments.all { it.slotKey == NodeColorLimits.DEFAULT_SLOT_KEY })
    }

    @Test
    fun `重复节点 id 拒绝并留痕`() {
        val result = NodeColorAssigner.assign(
            listOf(node("dup", "甲"), node("dup", "乙"), node("ok", "丙")),
        )

        val rejected = asRejected(result)
        assertEquals(ColorRejectReason.DUPLICATE_NODE_ID, rejected.reason)
        assertEquals(setOf("dup"), rejected.duplicateIds)
    }

    @Test
    fun `空调色板拒绝`() {
        val result = NodeColorAssigner.assign(
            listOf(node("n1", "甲")),
            palette = emptyList(),
        )

        val rejected = asRejected(result)
        assertEquals(ColorRejectReason.EMPTY_PALETTE, rejected.reason)
        assertTrue(rejected.detail.contains("调色板为空"))
    }

    @Test
    fun `默认档键不在调色板拒绝`() {
        val result = NodeColorAssigner.assign(
            listOf(node("n1", "甲")),
            palette = listOf("k1"),
            defaultSlotKey = "k2",
        )

        val rejected = asRejected(result)
        assertEquals(ColorRejectReason.EMPTY_PALETTE, rejected.reason)
        assertTrue(rejected.duplicateIds.isEmpty())
    }

    @Test
    fun `复用次数累计超两档`() {
        val nodes = (0 until 10).map { node("n$it", "g$it") }

        val colored = asColored(NodeColorAssigner.assign(nodes))

        assertEquals(4, colored.reuseCount)
        assertEquals(10, colored.legend.size)
    }

    // ── 事件归约边界 ──

    @Test
    fun `重着色空白分组键拒绝`() {
        val seeded = NodeColorAssigner.assign(listOf(node("n1", "甲")))

        val rejected = asRejected(
            NodeColorAssigner.reduce(seeded, NodeColorEvent.RecolorNode("n1", "  ")),
        )

        assertEquals(ColorRejectReason.BLANK_GROUP_KEY, rejected.reason)
    }

    @Test
    fun `重着色未在册节点拒绝`() {
        val rejected = asRejected(
            NodeColorAssigner.reduce(NodeColorState.Idle, NodeColorEvent.RecolorNode("ghost", "甲")),
        )

        assertEquals(ColorRejectReason.BLANK_GROUP_KEY, rejected.reason)
    }

    @Test
    fun `重置回到空闲态`() {
        val seeded = NodeColorAssigner.assign(listOf(node("n1", "甲")))

        val state = NodeColorAssigner.reduce(seeded, NodeColorEvent.Reset)

        assertTrue(state is NodeColorState.Idle)
    }
}
