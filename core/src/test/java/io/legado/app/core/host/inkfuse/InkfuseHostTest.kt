package io.legado.app.core.host.inkfuse

import io.legado.app.core.host.inkfuse.FuseEvent
import io.legado.app.core.host.inkfuse.FuseMark
import io.legado.app.core.host.inkfuse.FuseStage
import io.legado.app.core.host.inkfuse.FuseStroke
import io.legado.app.core.host.inkfuse.InkPoint
import io.legado.app.core.host.inkfuse.InkfuseHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 叠墨合并单测：断言均为具体值——改坏行为即变红。
 */
class InkfuseHostTest {

    private fun p(x: Int, y: Int): InkPoint = InkPoint(x, y)

    private fun fuse(id: String, layer: Int, vararg pts: InkPoint): FuseStroke =
        FuseStroke(id, layer, pts.toList())

    private fun hostReady(strokes: List<FuseStroke>): InkfuseHost {
        val h = InkfuseHost()
        h.dispatch(FuseEvent.FuseReady(strokes))
        return h
    }

    @Test
    fun `two overlapping same layer first kept second dropped`() {
        val h = hostReady(
            listOf(
                fuse("a", 0, p(0, 0), p(10, 10)),
                fuse("b", 0, p(5, 5), p(15, 15)),
            ),
        )
        assertEquals(listOf("a"), h.state.kept)
        assertEquals(listOf("b"), h.state.dropped)
        assertEquals(FuseStage.Degraded, h.stage)
    }

    @Test
    fun `non overlapping same layer both kept`() {
        val h = hostReady(
            listOf(
                fuse("a", 0, p(0, 0), p(10, 10)),
                fuse("b", 0, p(50, 50), p(60, 60)),
            ),
        )
        assertEquals(listOf("a", "b"), h.state.kept)
        assertTrue(h.state.dropped.isEmpty())
        assertEquals(FuseStage.Ready, h.stage)
    }

    @Test
    fun `overlap across layers both kept`() {
        val h = hostReady(
            listOf(
                fuse("a", 0, p(0, 0), p(10, 10)),
                fuse("b", 1, p(5, 5), p(15, 15)),
            ),
        )
        assertEquals(listOf("a", "b"), h.state.kept)
        assertTrue(h.state.dropped.isEmpty())
    }

    @Test
    fun `third stroke disjoint from kept stays kept`() {
        val h = hostReady(
            listOf(
                fuse("a", 0, p(0, 0), p(10, 10)),
                fuse("b", 0, p(5, 5), p(15, 15)),
                fuse("c", 0, p(50, 50), p(60, 60)),
            ),
        )
        assertEquals(listOf("a", "c"), h.state.kept)
        assertEquals(listOf("b"), h.state.dropped)
    }

    @Test
    fun `layers listed ascending and deduplicated`() {
        val h = hostReady(
            listOf(
                fuse("a", 2, p(0, 0), p(5, 5)),
                fuse("b", 0, p(20, 20), p(25, 25)),
                fuse("c", 2, p(40, 0), p(45, 5)),
            ),
        )
        assertEquals(listOf(0, 2), h.state.layers)
        assertEquals(2, h.stats.layerCount)
    }

    @Test
    fun `edge touching counts as intersection`() {
        val h = hostReady(
            listOf(
                fuse("a", 0, p(0, 0), p(10, 10)),
                fuse("b", 0, p(10, 0), p(20, 10)),
            ),
        )
        assertEquals(listOf("a"), h.state.kept)
        assertEquals(listOf("b"), h.state.dropped)
    }

    @Test
    fun `disjoint y band does not intersect`() {
        val h = hostReady(
            listOf(
                fuse("a", 0, p(0, 0), p(10, 10)),
                fuse("b", 0, p(0, 20), p(10, 30)),
            ),
        )
        assertEquals(listOf("a", "b"), h.state.kept)
        assertTrue(h.state.dropped.isEmpty())
    }

    @Test
    fun `empty input lands Empty`() {
        val h = hostReady(emptyList())
        assertEquals(FuseStage.Empty, h.stage)
        assertTrue(h.state.kept.isEmpty())
    }

    @Test
    fun `empty point stroke rejected and others kept`() {
        val h = hostReady(
            listOf(
                fuse("bad", 0),
                fuse("a", 0, p(0, 0), p(10, 10)),
            ),
        )
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(listOf("a"), h.state.kept)
        assertEquals(FuseStage.Degraded, h.stage)
    }

    @Test
    fun `dropped list carries absorbed ids in order`() {
        val h = hostReady(
            listOf(
                fuse("a", 0, p(0, 0), p(10, 10)),
                fuse("b", 0, p(2, 2), p(12, 12)),
                fuse("c", 0, p(3, 3), p(13, 13)),
            ),
        )
        assertEquals(listOf("b", "c"), h.state.dropped)
        assertEquals(2, h.stats.droppedCount)
    }

    @Test
    fun `lower layer kept before higher layer in kept order`() {
        val h = hostReady(
            listOf(
                fuse("b", 1, p(30, 30), p(35, 35)),
                fuse("a", 0, p(0, 0), p(5, 5)),
            ),
        )
        assertEquals(listOf("a", "b"), h.state.kept)
    }

    @Test
    fun `data missing lands Failed`() {
        val h = InkfuseHost()
        h.dispatch(FuseEvent.DataMissing("LOAD_FAIL"))
        assertEquals(FuseStage.Failed, h.stage)
        assertEquals("LOAD_FAIL", h.reason)
    }

    @Test
    fun `reset returns to Empty`() {
        val h = hostReady(
            listOf(fuse("a", 0, p(0, 0), p(10, 10)), fuse("b", 0, p(5, 5), p(15, 15))),
        )
        h.dispatch(FuseEvent.Reset)
        assertEquals(FuseStage.Empty, h.stage)
        assertTrue(h.state.kept.isEmpty())
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkfuseHost()
        h.dispatch(FuseEvent.DataMissing("LOAD_FAIL"))
        h.dispatch(FuseEvent.Reset)
        assertEquals(FuseStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(FuseMark.PLAIN, h.lastMark)
    }
}
