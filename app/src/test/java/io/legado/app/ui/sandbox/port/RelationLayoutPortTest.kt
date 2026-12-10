package io.legado.app.ui.sandbox.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-126 [RelationLayoutPort] 单测：坐标产出、画布边界、确定性、坏画布回落、桩口替换。
 */
class RelationLayoutPortTest {

    private class FixedStub : RelationLayoutPort {
        override fun layout(
            nodes: List<String>,
            edges: List<Pair<String, String>>,
            w: Int,
            h: Int,
        ): Map<String, Float2> = nodes.associateWith { Float2(10f, 20f) }
    }

    @Test
    fun `空节点返回空坐标表`() {
        val result = RingRelationLayoutPort.layout(emptyList(), emptyList(), 320, 320)
        assertTrue(result.isEmpty())
    }

    @Test
    fun `单节点坐标落在画布中心`() {
        val result = RingRelationLayoutPort.layout(listOf("a"), emptyList(), 320, 320)
        assertEquals(1, result.size)
        assertEquals(Float2(160f, 160f), result["a"])
    }

    @Test
    fun `两个节点各产出坐标`() {
        val result = RingRelationLayoutPort.layout(listOf("a", "b"), emptyList(), 320, 320)
        assertEquals(2, result.size)
        assertTrue(result.containsKey("a"))
        assertTrue(result.containsKey("b"))
    }

    @Test
    fun `返回键集合与去重后节点清单一致`() {
        val result = RingRelationLayoutPort.layout(listOf("a", "b", "a"), emptyList(), 320, 320)
        assertEquals(setOf("a", "b"), result.keys)
    }

    @Test
    fun `坐标 x 不越出画布宽度`() {
        val result = RingRelationLayoutPort.layout(listOf("a", "b", "c", "d"), emptyList(), 320, 200)
        result.values.forEach { point ->
            assertTrue(point.x >= 0f)
            assertTrue(point.x <= 320f)
        }
    }

    @Test
    fun `坐标 y 不越出画布高度`() {
        val result = RingRelationLayoutPort.layout(listOf("a", "b", "c", "d"), emptyList(), 320, 200)
        result.values.forEach { point ->
            assertTrue(point.y >= 0f)
            assertTrue(point.y <= 200f)
        }
    }

    @Test
    fun `边端未知节点不影响节点坐标产出`() {
        val edges = listOf("a" to "ghost", "ghost" to "b")
        val result = RingRelationLayoutPort.layout(listOf("a", "b"), edges, 320, 320)
        assertEquals(2, result.size)
        assertTrue(result.containsKey("a"))
        assertTrue(result.containsKey("b"))
        assertFalse(result.containsKey("ghost"))
    }

    @Test
    fun `边表为空仍产出全部节点坐标`() {
        val result = RingRelationLayoutPort.layout(listOf("a", "b", "c"), emptyList(), 320, 320)
        assertEquals(3, result.size)
    }

    @Test
    fun `相同输入两次布局结果逐元素相等`() {
        val nodes = listOf("a", "b", "c")
        val first = RingRelationLayoutPort.layout(nodes, emptyList(), 320, 320)
        val second = RingRelationLayoutPort.layout(nodes, emptyList(), 320, 320)
        assertEquals(first, second)
    }

    @Test
    fun `零宽画布回落到默认尺寸不抛穿透`() {
        val result = RingRelationLayoutPort.layout(listOf("a"), emptyList(), 0, 320)
        assertEquals(1, result.size)
        assertTrue(result.getValue("a").x >= 0f)
    }

    @Test
    fun `负高画布回落到默认尺寸不抛穿透`() {
        val result = RingRelationLayoutPort.layout(listOf("a"), emptyList(), 320, -40)
        assertEquals(1, result.size)
        assertTrue(result.getValue("a").y >= 0f)
    }

    @Test
    fun `首节点位于椭圆右侧水平位置`() {
        val result = RingRelationLayoutPort.layout(listOf("a", "b"), emptyList(), 320, 320)
        val point = result.getValue("a")
        assertEquals(160f + 160f, point.x, 0.01f)
        assertEquals(160f, point.y, 0.01f)
    }

    @Test
    fun `Float2 坐标可回读 x 与 y 具体值`() {
        val point = Float2(12.5f, 34.5f)
        assertEquals(12.5f, point.x, 0.01f)
        assertEquals(34.5f, point.y, 0.01f)
    }

    @Test
    fun `端口桩可替换为固定坐标实现`() {
        val stub: RelationLayoutPort = FixedStub()
        val result = stub.layout(listOf("a"), emptyList(), 320, 320)
        assertEquals(Float2(10f, 20f), result["a"])
    }

    @Test
    fun `Host 只消费坐标不触碰边迭代字段`() {
        val result = RingRelationLayoutPort.layout(
            listOf("a", "b"),
            listOf("a" to "b"),
            320,
            320,
        )
        result.values.forEach { point ->
            assertTrue(point.x.isFinite())
            assertTrue(point.y.isFinite())
        }
    }
}
