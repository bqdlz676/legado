package io.legado.app.core.host.reviewthread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 楼层还原单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯内存状态，不读系统时钟、不触碰持久化。
 */
class ReviewthreadHostTest {

    private val nowMs: Long = 1_700_000_000_000L

    @Test
    fun `fresh host starts empty`() {
        val h = ReviewthreadHost()
        assertEquals(ReviewthreadStage.Empty, h.stage)
        assertTrue(h.state.nodes.isEmpty())
        assertEquals(0, h.state.maxDepth)
        assertEquals(0, h.state.rootCount)
    }

    @Test
    fun `single root sits at depth zero`() {
        val h = ReviewthreadHost()
        h.dispatch(ReviewthreadEvent.Build(listOf(ThreadPost("r", "", "砚农", "首楼")), 1, nowMs))
        assertEquals(1, h.state.nodes.size)
        assertEquals(0, h.state.nodes[0].depth)
        assertEquals(1, h.state.rootCount)
        assertEquals(0, h.state.maxDepth)
        assertEquals(ReviewthreadStage.Ready, h.stage)
    }

    @Test
    fun `two level chain depths zero and one`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r", "", "甲", "主楼"),
                    ThreadPost("a", "r", "乙", "跟帖"),
                ),
                1,
                nowMs,
            ),
        )
        assertEquals(0, h.state.nodes[0].depth)
        assertEquals(1, h.state.nodes[1].depth)
        assertEquals(1, h.state.maxDepth)
    }

    @Test
    fun `three level chain reaches depth two`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r", "", "甲", "主楼"),
                    ThreadPost("a", "r", "乙", "二楼"),
                    ThreadPost("b", "a", "丙", "三楼"),
                ),
                1,
                nowMs,
            ),
        )
        assertEquals(2, h.state.nodes[2].depth)
        assertEquals(2, h.state.maxDepth)
    }

    @Test
    fun `unknown parent falls back to orphan root`() {
        val h = ReviewthreadHost()
        h.dispatch(ReviewthreadEvent.Build(listOf(ThreadPost("x", "ghost", "丁", "孤帖")), 1, nowMs))
        val node = h.state.nodes[0]
        assertEquals(0, node.depth)
        assertTrue(node.orphan)
        assertEquals(1, h.stats.orphanCount)
        assertEquals(ReviewthreadStage.Degraded, h.stage)
    }

    @Test
    fun `duplicate id keeps first and counts duplicate`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r", "", "甲", "首条"),
                    ThreadPost("r", "", "甲", "重复"),
                ),
                1,
                nowMs,
            ),
        )
        assertEquals(1, h.state.nodes.size)
        assertEquals(1, h.stats.duplicateCount)
        assertEquals(ThreadMark.DUPLICATE, h.lastMark)
    }

    @Test
    fun `depth above threshold is folded`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r", "", "甲", "主楼"),
                    ThreadPost("a", "r", "乙", "二楼"),
                    ThreadPost("b", "a", "丙", "三楼"),
                ),
                1,
                nowMs,
            ),
        )
        assertTrue(h.state.nodes[2].folded)
        assertEquals(1, h.state.foldedCount)
        assertFalse(h.state.nodes[1].folded)
    }

    @Test
    fun `depth equal threshold is not folded`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r", "", "甲", "主楼"),
                    ThreadPost("a", "r", "乙", "二楼"),
                ),
                1,
                nowMs,
            ),
        )
        assertFalse(h.state.nodes[1].folded)
        assertEquals(0, h.state.foldedCount)
    }

    @Test
    fun `cycle chain breaks without crash`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("a", "b", "甲", "环甲"),
                    ThreadPost("b", "a", "乙", "环乙"),
                ),
                1,
                nowMs,
            ),
        )
        assertEquals(2, h.state.nodes.size)
        val nodeA = h.state.nodes.first { it.id == "a" }
        val nodeB = h.state.nodes.first { it.id == "b" }
        assertEquals(2, nodeA.depth)
        assertEquals(2, nodeB.depth)
        assertTrue(h.stats.cycleCount > 0)
        assertEquals(ReviewthreadStage.Degraded, h.stage)
    }

    @Test
    fun `two separate roots both count as roots`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r1", "", "甲", "一楼"),
                    ThreadPost("r2", "", "乙", "二楼"),
                ),
                1,
                nowMs,
            ),
        )
        assertEquals(2, h.state.rootCount)
        assertEquals(0, h.state.maxDepth)
    }

    @Test
    fun `nodes keep input order`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("c", "", "丙", "末位"),
                    ThreadPost("a", "", "甲", "首位"),
                    ThreadPost("b", "", "乙", "中位"),
                ),
                1,
                nowMs,
            ),
        )
        assertEquals(listOf("c", "a", "b"), h.state.nodes.map { it.id })
    }

    @Test
    fun `negative threshold clamps to zero`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r", "", "甲", "主楼"),
                    ThreadPost("a", "r", "乙", "二楼"),
                ),
                -3,
                nowMs,
            ),
        )
        assertTrue(h.state.nodes[1].folded)
        assertEquals(1, h.state.foldedCount)
    }

    @Test
    fun `reset clears forest but keeps cumulative stats`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(ThreadPost("r", "", "甲", "主楼")),
                1,
                nowMs,
            ),
        )
        h.dispatch(ReviewthreadEvent.Reset)
        assertTrue(h.state.nodes.isEmpty())
        assertEquals(ReviewthreadStage.Empty, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.stats.resetCount)
    }

    @Test
    fun `empty build leaves empty forest`() {
        val h = ReviewthreadHost()
        h.dispatch(ReviewthreadEvent.Build(emptyList(), 1, nowMs))
        assertTrue(h.state.nodes.isEmpty())
        assertEquals(ReviewthreadStage.Empty, h.stage)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(ThreadPost("r", "", "甲", "主楼")),
                1,
                nowMs,
            ),
        )
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["successCount"])
        assertEquals(0, snap["orphanCount"])
        assertFalse(h.stats.snapshot().isEmpty())
    }

    @Test
    fun `threshold zero accepts root at depth zero without fold`() {
        val h = ReviewthreadHost()
        h.dispatch(ReviewthreadEvent.Build(listOf(ThreadPost("r", "", "甲", "主楼")), 0, nowMs))
        assertEquals(0, h.state.nodes[0].depth)
        assertEquals(false, h.state.nodes[0].folded)
        assertEquals(0, h.state.foldedCount)
        assertEquals(ThreadMark.PLAIN, h.lastMark)
        assertEquals(ReviewthreadStage.Ready, h.stage)
    }

    @Test
    fun `depth equal upper threshold stays unfolded`() {
        val h = ReviewthreadHost()
        h.dispatch(
            ReviewthreadEvent.Build(
                listOf(
                    ThreadPost("r", "", "甲", "主楼"),
                    ThreadPost("a", "r", "乙", "二楼"),
                    ThreadPost("b", "a", "丙", "三楼"),
                ),
                2,
                nowMs,
            ),
        )
        assertEquals(2, h.state.nodes[2].depth)
        assertEquals(false, h.state.nodes[2].folded)
        assertEquals(0, h.state.foldedCount)
        assertEquals(2, h.state.maxDepth)
    }
}
