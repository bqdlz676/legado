package io.legado.app.ui.book.read.sheet.view

import io.legado.app.core.component.FPoint2
import io.legado.app.ui.book.read.sheet.RelationLink
import io.legado.app.ui.book.read.sheet.RelationNetState
import io.legado.app.ui.book.read.sheet.RelationNode
import io.legado.app.ui.book.read.sheet.RelationPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-265 [RelationNetVisualPlan] 单测：三态兜底（无关系 / 计算中 / 失败退化列表）、
 * 坐标只消费不迭代、节点与边保留、确定性。断言均给具体期望值。
 */
class RelationNetViewTest {

    private fun state(
        nodes: List<RelationNode> = emptyList(),
        links: List<RelationLink> = emptyList(),
        points: Map<String, FPoint2> = emptyMap(),
        phase: RelationPhase = RelationPhase.EMPTY,
        fallbackList: List<RelationNode> = emptyList(),
        error: String? = null,
    ): RelationNetState = RelationNetState(
        nodes = nodes,
        links = links,
        points = points,
        phase = phase,
        fallbackList = fallbackList,
        error = error,
    )

    @Test
    fun `无关系态渲染空文案 此人暂无关联`() {
        val plan = RelationNetVisualPlan.plan(state())
        assertEquals(RelationNetVisualPlan.RelationRender.EMPTY, plan.render)
        assertEquals(RelationNetVisualPlan.EMPTY_MESSAGE, plan.emptyMessage)
    }

    @Test
    fun `无关系态无退化行 无网络节点`() {
        val plan = RelationNetVisualPlan.plan(state())
        assertTrue(plan.nodes.isEmpty())
        assertTrue(plan.fallbackRows.isEmpty())
        assertEquals(0, plan.positionedCount)
    }

    @Test
    fun `计算中态中心点与骨架圆占位`() {
        val nodes = listOf(RelationNode("a", "甲"))
        val plan = RelationNetVisualPlan.plan(state(nodes = nodes, phase = RelationPhase.LOADING))
        assertEquals(RelationNetVisualPlan.RelationRender.LOADING, plan.render)
        assertTrue(plan.centerPresent)
        assertTrue(plan.skeletonCircle)
    }

    @Test
    fun `计算中态不要求坐标回填`() {
        val plan = RelationNetVisualPlan.plan(
            state(nodes = listOf(RelationNode("a", "甲")), phase = RelationPhase.LOADING),
        )
        assertEquals(0, plan.positionedCount)
        assertFalse(RelationNetVisualPlan.isFallbackList(plan))
    }

    @Test
    fun `失败态退化为列表落点`() {
        val nodes = listOf(RelationNode("x", "某人"), RelationNode("y", "关联者"))
        val plan = RelationNetVisualPlan.plan(
            state(nodes = nodes, phase = RelationPhase.ERROR, fallbackList = nodes, error = "超时"),
        )
        assertEquals(RelationNetVisualPlan.RelationRender.FALLBACK_LIST, plan.render)
        assertTrue(RelationNetVisualPlan.isFallbackList(plan))
    }

    @Test
    fun `退化行回读全部节点 不静默丢条目`() {
        val nodes = listOf(RelationNode("x", "某人"), RelationNode("y", "关联者"))
        val plan = RelationNetVisualPlan.plan(
            state(nodes = nodes, phase = RelationPhase.ERROR, fallbackList = nodes),
        )
        assertEquals(nodes.map { it.label }, plan.fallbackRows.map { it.label })
        assertEquals(2, RelationNetVisualPlan.fallbackCount(state(fallbackList = nodes)))
    }

    @Test
    fun `失败原因透传`() {
        val plan = RelationNetVisualPlan.plan(
            state(phase = RelationPhase.ERROR, error = "布局内核超时"),
        )
        assertEquals("布局内核超时", plan.errorMessage)
    }

    @Test
    fun `失败原因空白兜底为计算失败文案`() {
        val plan = RelationNetVisualPlan.plan(
            state(phase = RelationPhase.ERROR, error = "  "),
        )
        assertEquals(RelationNetVisualPlan.FALLBACK_ERROR, plan.errorMessage)
    }

    @Test
    fun `就绪态节点成行`() {
        val nodes = listOf(RelationNode("a", "甲"), RelationNode("b", "乙"))
        val points = mapOf("a" to FPoint2(1f, 2f), "b" to FPoint2(3f, 4f))
        val plan = RelationNetVisualPlan.plan(
            state(nodes = nodes, points = points, phase = RelationPhase.READY),
        )
        assertEquals(RelationNetVisualPlan.RelationRender.READY, plan.render)
        assertEquals(listOf("甲", "乙"), plan.nodes.map { it.label })
    }

    @Test
    fun `就绪定位节点数等于坐标表大小`() {
        val points = mapOf(
            "a" to FPoint2(1f, 2f),
            "b" to FPoint2(3f, 4f),
            "c" to FPoint2(5f, 6f),
        )
        val host = state(points = points, phase = RelationPhase.READY)
        assertEquals(3, RelationNetVisualPlan.positionedCount(host))
        assertEquals(3, RelationNetVisualPlan.plan(host).positionedCount)
    }

    @Test
    fun `关系边在方案中保留`() {
        val links = listOf(RelationLink("a", "b", 0.8f), RelationLink("b", "c", 1f))
        val plan = RelationNetVisualPlan.plan(state(links = links, phase = RelationPhase.READY))
        assertEquals(links.size, plan.links.size)
        assertEquals("a", plan.links.first().a)
        assertEquals(0.8f, plan.links.first().weight, 1e-6f)
    }

    @Test
    fun `退化列表条数等于节点数`() {
        val nodes = listOf(RelationNode("a", "甲"), RelationNode("b", "乙"), RelationNode("c", "丙"))
        val host = state(nodes = nodes, phase = RelationPhase.ERROR, fallbackList = nodes)
        assertEquals(3, RelationNetVisualPlan.fallbackCount(host))
        assertEquals(3, RelationNetVisualPlan.plan(host).fallbackRows.size)
    }

    @Test
    fun `节点行 id 与 label 透传`() {
        val rows = RelationNetVisualPlan.nodeRows(listOf(RelationNode("p1", "人物一")))
        assertEquals("p1", rows.first().id)
        assertEquals("人物一", rows.first().label)
    }

    @Test
    fun `同状态两次方案相等 纯函数确定性`() {
        val host = state(
            nodes = listOf(RelationNode("a", "甲")),
            points = mapOf("a" to FPoint2(1f, 1f)),
            phase = RelationPhase.READY,
        )
        assertEquals(RelationNetVisualPlan.plan(host), RelationNetVisualPlan.plan(host))
    }

    @Test
    fun `骨架圆仅计算中态出现`() {
        assertFalse(RelationNetVisualPlan.plan(state()).skeletonCircle)
        assertFalse(
            RelationNetVisualPlan.plan(
                state(phase = RelationPhase.READY, points = mapOf("a" to FPoint2(1f, 1f))),
            ).skeletonCircle,
        )
        assertFalse(
            RelationNetVisualPlan.plan(
                state(phase = RelationPhase.ERROR, fallbackList = listOf(RelationNode("a", "甲"))),
            ).skeletonCircle,
        )
        assertNull(RelationNetVisualPlan.plan(state()).errorMessage)
    }
}
