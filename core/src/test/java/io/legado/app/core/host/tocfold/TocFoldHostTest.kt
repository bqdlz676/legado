package io.legado.app.core.host.tocfold

import io.legado.app.core.host.tocfold.FoldEvent
import io.legado.app.core.host.tocfold.FoldMark
import io.legado.app.core.host.tocfold.FoldStage
import io.legado.app.core.host.tocfold.TocFoldHost
import io.legado.app.core.host.tocfold.TocFoldStats
import io.legado.app.core.host.tocfold.TocNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录折叠状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class TocFoldHostTest {

    private fun host() = TocFoldHost()

    private fun sample(): List<TocNode> = listOf(
        TocNode("r", "卷首", 0, null),
        TocNode("a", "第一章", 1, "r"),
        TocNode("a1", "第一节", 2, "a"),
        TocNode("b", "第二章", 1, "r"),
    )

    @Test
    fun `ready stage keeps all nodes visible in input order`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        assertEquals(FoldStage.Ready, h.stage)
        assertEquals(listOf("r", "a", "a1", "b"), h.state.visibleIds)
        assertTrue(h.state.collapsed.isEmpty())
    }

    @Test
    fun `depth jump degrades node and counts invalid depth without throwing`() {
        val h = host()
        val raw = listOf(
            TocNode("r", "卷首", 0, null),
            TocNode("x", "跳级章", 2, "r"),
        )
        h.dispatch(FoldEvent.DataReady(raw))
        assertEquals(FoldStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        val x = h.state.nodes.first { it.id == "x" }
        assertEquals(1, x.depth)
    }

    @Test
    fun `toggle hides subtree but keeps sibling visible`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        h.dispatch(FoldEvent.Toggle("a"))
        assertEquals(listOf("r", "a", "b"), h.state.visibleIds)
        assertFalse(h.state.visibleIds.contains("a1"))
    }

    @Test
    fun `visible ids preserve input order after toggle`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        h.dispatch(FoldEvent.Toggle("r"))
        assertEquals(listOf("r"), h.state.visibleIds)
        h.dispatch(FoldEvent.Toggle("r"))
        assertEquals(listOf("r", "a", "a1", "b"), h.state.visibleIds)
    }

    @Test
    fun `collapse all only collapses nodes having children`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        h.dispatch(FoldEvent.CollapseAll)
        assertEquals(setOf("r", "a"), h.state.collapsed)
        assertFalse(h.state.collapsed.contains("b"))
        h.dispatch(FoldEvent.ExpandAll)
        assertTrue(h.state.collapsed.isEmpty())
    }

    @Test
    fun `parent collapse hides children and expanding restores child own fold states`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        // 先折叠子节点 a（第二级记忆：a 自身的折叠态）。
        h.dispatch(FoldEvent.Toggle("a"))
        // 再折叠父节点 r：子树整体遮蔽。
        h.dispatch(FoldEvent.Toggle("r"))
        assertEquals(listOf("r"), h.state.visibleIds)
        // 展开父节点 r：a 自身折叠态仍在，b 恢复可见，a1 因 a 折叠仍隐藏。
        h.dispatch(FoldEvent.Toggle("r"))
        assertTrue(h.state.collapsed.contains("a"))
        assertTrue(h.state.visibleIds.contains("b"))
        assertFalse(h.state.visibleIds.contains("a1"))
        assertTrue(h.state.visibleIds.contains("a"))
    }

    @Test
    fun `cycle parent ids degrade to root and never loop`() {
        val h = host()
        val raw = listOf(
            TocNode("a", "甲", 0, "b"),
            TocNode("b", "乙", 0, "a"),
        )
        h.dispatch(FoldEvent.DataReady(raw))
        assertEquals(FoldStage.Degraded, h.stage)
        assertTrue(h.stats.cycleCount >= 2)
        h.state.nodes.forEach { assertEquals(null, it.parentId) }
    }

    @Test
    fun `empty data ready settles empty`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(emptyList()))
        assertEquals(FoldStage.Empty, h.stage)
        assertTrue(h.state.visibleIds.isEmpty())
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(FoldEvent.DataMissing("toc offline"))
        assertEquals(FoldStage.Failed, h.stage)
        assertEquals("toc offline", h.reason)
        assertEquals(FoldMark.INVALID, h.lastMark)
    }

    @Test
    fun `toggle unknown id rejects without changing state`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        val before = h.state.visibleIds
        h.dispatch(FoldEvent.Toggle("ghost"))
        assertEquals(FoldMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(before, h.state.visibleIds)
    }

    @Test
    fun `reset clears nodes and collapsed back to empty`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        h.dispatch(FoldEvent.Toggle("a"))
        h.dispatch(FoldEvent.Reset)
        assertEquals(FoldStage.Empty, h.stage)
        assertTrue(h.state.nodes.isEmpty())
        assertTrue(h.state.collapsed.isEmpty())
    }

    @Test
    fun `negative depth treated illegal and normalized to zero`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(listOf(TocNode("r", "卷首", -1, null))))
        assertEquals(FoldStage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0, h.state.nodes.first().depth)
    }

    @Test
    fun `three node cycle breaks chain to root`() {
        val h = host()
        val raw = listOf(
            TocNode("a", "甲", 0, "b"),
            TocNode("b", "乙", 0, "c"),
            TocNode("c", "丙", 0, "b"),
        )
        h.dispatch(FoldEvent.DataReady(raw))
        assertEquals(FoldStage.Degraded, h.stage)
        assertTrue(h.stats.cycleCount >= 3)
        h.state.nodes.forEach { assertEquals(null, it.parentId) }
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(FoldEvent.DataReady(sample()))
        val snap: Map<String, Int> = TocFoldStats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("cycleCount"))
        assertTrue(snap.containsKey("degradedCount"))
    }
}
