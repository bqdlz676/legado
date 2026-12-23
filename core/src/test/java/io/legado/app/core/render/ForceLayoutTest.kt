package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * [layout] 力导向布局单测（纯 JVM，只用 org.junit，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：同输入两次调用逐点相等（确定性，无随机无时钟）；单节点居中；零边圆周均布且
 * 不进迭代；重复边按权重汇总后与单条汇总边等价；坐标钳制在画布内；重边定性拉近两端；
 * 空节点表返回空 Map。浮点断言容差 0.001f。
 */
class ForceLayoutTest {

    /** 浮点比对容差：坐标位移类断言统一口径。 */
    private val tol = 0.001f

    private fun node(id: String) = FNode(id)

    private fun edge(a: String, b: String, weight: Float = 1f) = FEdge(a, b, weight)

    /** 两节点画布距离。 */
    private fun dist(a: FPoint, b: FPoint): Float = hypot(a.x - b.x, a.y - b.y).toFloat()

    /** 四次元小图：A 连 B、A 连 C、B 连 C，供边界 / 汇总类用例复用。 */
    private fun triangleNodes() = listOf(node("A"), node("B"), node("C"))

    @Test
    fun `两次调用同输入逐点相等 确定性成立`() {
        val nodes = triangleNodes()
        val edges = listOf(edge("A", "B"), edge("A", "C"), edge("B", "C"))

        val first = layout(nodes, edges, 400f, 300f, iterations = 120)
        val second = layout(nodes, edges, 400f, 300f, iterations = 120)

        assertEquals("节点集合应一致", first.keys, second.keys)
        for (id in first.keys) {
            assertEquals("节点 $id x 两次相等", first.getValue(id).x, second.getValue(id).x, tol)
            assertEquals("节点 $id y 两次相等", first.getValue(id).y, second.getValue(id).y, tol)
        }
    }

    @Test
    fun `单节点落在画布正中心`() {
        val out = layout(listOf(node("only")), emptyList(), 300f, 200f)

        assertEquals(1, out.size)
        val p = out.getValue("only")
        assertEquals("中心 x", 150f, p.x, tol)
        assertEquals("中心 y", 100f, p.y, tol)
    }

    @Test
    fun `零边只做圆周均布 坐标落在同一圆周上`() {
        val out = layout(triangleNodes(), emptyList(), 400f, 300f)

        assertEquals(3, out.size)
        val cx = 200f
        val cy = 150f
        val radius = 75f // 短边 300 / 4
        for ((_, p) in out) {
            val onCircle = hypot(p.x - cx, p.y - cy)
            assertEquals("应落在半径 $radius 的圆周上", radius, onCircle, tol)
            assertTrue("x 在画布内", p.x in 0f..400f)
            assertTrue("y 在画布内", p.y in 0f..300f)
        }
    }

    @Test
    fun `重复边按权重汇总 与单条汇总边结果逐点等价`() {
        val edgesSplit = listOf(
            edge("A", "B", 1f),
            edge("A", "B", 2f),
            edge("A", "C"),
            edge("B", "C"),
        )
        val edgesMerged = listOf(
            edge("A", "B", 3f),
            edge("A", "C"),
            edge("B", "C"),
        )

        val split = layout(triangleNodes(), edgesSplit, 400f, 300f, iterations = 120)
        val merged = layout(triangleNodes(), edgesMerged, 400f, 300f, iterations = 120)

        assertEquals(split.keys, merged.keys)
        for (id in split.keys) {
            assertEquals("节点 $id x 汇总前后一致", split.getValue(id).x, merged.getValue(id).x, tol)
            assertEquals("节点 $id y 汇总前后一致", split.getValue(id).y, merged.getValue(id).y, tol)
        }
    }

    @Test
    fun `坐标全部钳制在画布矩形内`() {
        val nodes = (1..6).map { node("N$it") }
        val edges = listOf(
            edge("N1", "N2"), edge("N2", "N3"), edge("N3", "N4"),
            edge("N4", "N5"), edge("N5", "N6"), edge("N6", "N1"),
            edge("N1", "N4"), edge("N2", "N5"),
        )

        val out = layout(nodes, edges, 100f, 80f, iterations = 120)

        assertEquals(6, out.size)
        for ((_, p) in out) {
            assertTrue("x ≥ 0，实得 ${p.x}", p.x >= 0f - tol)
            assertTrue("x ≤ 100，实得 ${p.x}", p.x <= 100f + tol)
            assertTrue("y ≥ 0，实得 ${p.y}", p.y >= 0f - tol)
            assertTrue("y ≤ 80，实得 ${p.y}", p.y <= 80f + tol)
        }
    }

    @Test
    fun `权重越大 两端节点被拉得越近 定性断言`() {
        val two = listOf(node("A"), node("B"))

        val light = layout(two, listOf(edge("A", "B", 1f)), 400f, 300f, iterations = 200)
        val heavy = layout(two, listOf(edge("A", "B", 10f)), 400f, 300f, iterations = 200)

        val lightDist = dist(light.getValue("A"), light.getValue("B"))
        val heavyDist = dist(heavy.getValue("A"), heavy.getValue("B"))

        assertTrue("重边两端距离 $heavyDist 应小于轻边 $lightDist", heavyDist < lightDist)
    }

    @Test
    fun `空节点表返回空图`() {
        val out = layout(emptyList(), listOf(edge("A", "B")), 400f, 300f)
        assertTrue(out.isEmpty())
    }
}
