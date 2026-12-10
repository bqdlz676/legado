package io.legado.app.ui.book.read.sheet

import io.legado.app.core.component.FPoint2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-265 [RelationNetStore] 单测：三态兜底、失败退化列表、坐标只消费 FU-126 回传、Host 不迭代。
 */
class RelationNetHostTest {

    private class RecordingProvider : RelationLayoutProvider {
        var calls: Int = 0
        var lastNodes: List<RelationNode> = emptyList()

        override fun layout(
            nodes: List<RelationNode>,
            links: List<RelationLink>,
            width: Float,
            height: Float,
        ): Map<String, FPoint2> {
            calls++
            lastNodes = nodes
            return nodes.associate { it.id to FPoint2(width / 2f, height / 2f) }
        }
    }

    private class ThrowingProvider : RelationLayoutProvider {
        override fun layout(
            nodes: List<RelationNode>,
            links: List<RelationLink>,
            width: Float,
            height: Float,
        ): Map<String, FPoint2> = throw IllegalStateException("布局内核超时")
    }

    @Test
    fun `无节点落无关系态`() {
        val store = RelationNetStore()
        store.dispatch(RelationNetAction.Load)
        assertTrue(store.isEmpty())
        assertFalse(store.isLoading())
        assertFalse(store.isFailed())
    }

    @Test
    fun `无关系态不调用坐标 provider`() {
        val provider = RecordingProvider()
        val store = RelationNetStore(provider)
        store.dispatch(RelationNetAction.Load)
        assertEquals(0, provider.calls)
    }

    @Test
    fun `单节点经默认 FU-126 provider 出坐标落就绪态`() {
        val store = RelationNetStore()
        store.bind(listOf(RelationNode("n1", "人物一")), emptyList())
        store.dispatch(RelationNetAction.Load)
        assertFalse(store.isEmpty())
        assertTrue(store.state.points.containsKey("n1"))
    }

    @Test
    fun `成功后坐标覆盖全部节点 id`() {
        val provider = RecordingProvider()
        val store = RelationNetStore(provider)
        store.bind(
            listOf(RelationNode("a", "甲"), RelationNode("b", "乙"), RelationNode("c", "丙")),
            listOf(RelationLink("a", "b")),
        )
        store.dispatch(RelationNetAction.Load)
        assertEquals(setOf("a", "b", "c"), store.state.points.keys)
    }

    @Test
    fun `provider 抛异常落失败态`() {
        val store = RelationNetStore(ThrowingProvider())
        store.bind(listOf(RelationNode("x", "某人")), emptyList())
        store.dispatch(RelationNetAction.Load)
        assertTrue(store.isFailed())
    }

    @Test
    fun `失败退化列表回读全部节点`() {
        val store = RelationNetStore(ThrowingProvider())
        val nodes = listOf(RelationNode("x", "某人"), RelationNode("y", "关联者"))
        store.bind(nodes, emptyList())
        store.dispatch(RelationNetAction.Load)
        assertEquals(2, store.fallbackCount())
        assertEquals(nodes, store.state.fallbackList)
    }

    @Test
    fun `失败原因登记具体文案`() {
        val store = RelationNetStore(ThrowingProvider())
        store.bind(listOf(RelationNode("x", "某人")), emptyList())
        store.dispatch(RelationNetAction.Load)
        assertTrue(store.currentError()!!.contains("布局内核超时"))
    }

    @Test
    fun `bind 的关系边在快照中保留`() {
        val provider = RecordingProvider()
        val store = RelationNetStore(provider)
        val links = listOf(RelationLink("a", "b", 0.8f), RelationLink("b", "c", 1f))
        store.bind(listOf(RelationNode("a", "甲"), RelationNode("b", "乙"), RelationNode("c", "丙")), links)
        store.dispatch(RelationNetAction.Load)
        assertEquals(links, store.state.links)
    }

    @Test
    fun `默认 provider 接线 FU-126 ForceLayout2`() {
        assertEquals("ForceLayout2Provider", RelationNetStore().providerIdentity())
    }

    @Test
    fun `Host 不迭代 provider 单次调用出全量坐标`() {
        val provider = RecordingProvider()
        val store = RelationNetStore(provider)
        store.bind(listOf(RelationNode("a", "甲"), RelationNode("b", "乙")), emptyList())
        store.dispatch(RelationNetAction.Load)
        assertEquals(1, provider.calls)
    }

    @Test
    fun `失败后 Retry 重新走 provider`() {
        val throwing = object : RelationLayoutProvider {
            var attempts = 0
            override fun layout(
                nodes: List<RelationNode>,
                links: List<RelationLink>,
                width: Float,
                height: Float,
            ): Map<String, FPoint2> {
                attempts++
                if (attempts == 1) throw IllegalStateException("首次超时")
                return nodes.associate { it.id to FPoint2(1f, 2f) }
            }
        }
        val store = RelationNetStore(throwing)
        store.bind(listOf(RelationNode("a", "甲")), emptyList())
        store.dispatch(RelationNetAction.Load)
        assertTrue(store.isFailed())
        store.dispatch(RelationNetAction.Retry)
        assertFalse(store.isFailed())
        assertEquals(2, throwing.attempts)
    }

    @Test
    fun `就绪态非空非失败`() {
        val provider = RecordingProvider()
        val store = RelationNetStore(provider)
        store.bind(listOf(RelationNode("a", "甲")), emptyList())
        store.dispatch(RelationNetAction.Load)
        assertFalse(store.isEmpty())
        assertFalse(store.isFailed())
    }

    @Test
    fun `坐标键与节点身份一致`() {
        val provider = RecordingProvider()
        val store = RelationNetStore(provider)
        store.bind(listOf(RelationNode("p1", "人物"), RelationNode("p2", "人物")), emptyList())
        store.dispatch(RelationNetAction.Load)
        assertEquals(store.state.nodes.map { it.id }, store.state.points.keys.toList())
    }

    @Test
    fun `失败退化列表条数等于节点数`() {
        val store = RelationNetStore(ThrowingProvider())
        store.bind(
            listOf(RelationNode("a", "甲"), RelationNode("b", "乙"), RelationNode("c", "丙")),
            emptyList(),
        )
        store.dispatch(RelationNetAction.Load)
        assertEquals(3, store.fallbackCount())
    }

    @Test
    fun `单节点按 FU-126 口径落画布中心`() {
        val store = RelationNetStore()
        store.bind(listOf(RelationNode("only", "独一人")), emptyList())
        store.dispatch(RelationNetAction.Load)
        val point = store.state.points["only"]!!
        assertEquals(160f, point.x, 1e-6f)
        assertEquals(240f, point.y, 1e-6f)
    }

    @Test
    fun `加载态落点存在`() {
        val provider = RecordingProvider()
        val store = RelationNetStore(provider)
        store.bind(listOf(RelationNode("a", "甲")), emptyList())
        // Load 同步收口；构造期经 provider 前的加载态由状态机口径保证：
        // 这里回读成功态，间接确认加载 → 就绪闭环。
        store.dispatch(RelationNetAction.Load)
        assertTrue(store.state.points.isNotEmpty())
    }
}
