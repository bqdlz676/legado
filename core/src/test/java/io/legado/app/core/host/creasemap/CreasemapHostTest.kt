package io.legado.app.core.host.creasemap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 折痕画布纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CreasemapHostTest {

    private fun host() = CreasemapHost()

    private fun layout(h: CreasemapHost, width: Int, height: Int, count: Int) {
        h.dispatch(MapEvent.Layout(width = width, height = height, count = count))
    }

    @Test
    fun `initial state empty with no lines`() {
        val h = host()
        assertEquals(0, h.state.count)
        assertEquals(0, h.state.lines.size)
        assertEquals(0, h.state.intersections)
        assertEquals(MapStage.Empty, h.stage)
    }

    @Test
    fun `single crease is horizontal at middle height`() {
        val h = host()
        layout(h, 100, 100, 1)
        assertEquals(1, h.state.count)
        assertEquals(0, h.state.intersections)
        val line = h.state.lines.first()
        assertTrue(line.horizontal)
        assertEquals(0, line.x1)
        assertEquals(50, line.y1)
        assertEquals(100, line.x2)
        assertEquals(50, line.y2)
        assertEquals(MapMark.HORIZONTAL, h.lastMark)
    }

    @Test
    fun `two creases cross once`() {
        val h = host()
        layout(h, 100, 100, 2)
        assertEquals(1, h.state.intersections)
        val hLine = h.state.lines[0]
        val vLine = h.state.lines[1]
        assertTrue(hLine.horizontal)
        assertTrue(!vLine.horizontal)
        assertEquals(33, hLine.y1)
        assertEquals(66, vLine.x1)
    }

    @Test
    fun `three creases give two crossings`() {
        val h = host()
        layout(h, 100, 100, 3)
        assertEquals(2, h.state.intersections)
        assertEquals(2, h.stats.horizontalCount)
        assertEquals(1, h.stats.verticalCount)
    }

    @Test
    fun `four creases give four crossings`() {
        val h = host()
        layout(h, 100, 100, 4)
        assertEquals(4, h.state.intersections)
    }

    @Test
    fun `five creases give six crossings`() {
        val h = host()
        layout(h, 100, 100, 5)
        assertEquals(6, h.state.intersections)
    }

    @Test
    fun `vertical line spans full height`() {
        val h = host()
        layout(h, 90, 60, 2)
        val vLine = h.state.lines[1]
        assertTrue(!vLine.horizontal)
        assertEquals(0, vLine.y1)
        assertEquals(60, vLine.y2)
    }

    @Test
    fun `small canvas degrades but still lays out`() {
        val h = host()
        layout(h, 4, 4, 1)
        assertEquals(1, h.state.count)
        assertEquals(1, h.stats.smallCount)
        assertEquals(MapMark.SMALL, h.lastMark)
        assertEquals(MapStage.Degraded, h.stage)
    }

    @Test
    fun `over max count clamps to sixty four`() {
        val h = host()
        layout(h, 100, 100, 100)
        assertEquals(64, h.state.count)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(MapMark.COUNT_CLAMP, h.lastMark)
        assertEquals(MapStage.Degraded, h.stage)
    }

    @Test
    fun `zero count lays out nothing`() {
        val h = host()
        layout(h, 100, 100, 0)
        assertEquals(0, h.state.lines.size)
        assertEquals(0, h.state.intersections)
        assertEquals(MapMark.PLAIN, h.lastMark)
        assertEquals(MapStage.Ready, h.stage)
    }

    @Test
    fun `zero width fails`() {
        val h = host()
        layout(h, 0, 100, 1)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(MapMark.INVALID, h.lastMark)
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        layout(h, 100, -1, 1)
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative count fails`() {
        val h = host()
        layout(h, 100, 100, -3)
        assertEquals(MapStage.Failed, h.stage)
        assertEquals(MapMark.INVALID, h.lastMark)
    }

    @Test
    fun `reset clears lines and restores empty`() {
        val h = host()
        layout(h, 100, 100, 3)
        h.dispatch(MapEvent.Reset)
        assertEquals(0, h.state.count)
        assertEquals(0, h.state.lines.size)
        assertEquals(MapStage.Empty, h.stage)
    }

    @Test
    fun `all line coordinates stay inside canvas`() {
        val h = host()
        layout(h, 77, 59, 6)
        for (line in h.state.lines) {
            assertTrue(line.x1 in 0..77)
            assertTrue(line.x2 in 0..77)
            assertTrue(line.y1 in 0..59)
            assertTrue(line.y2 in 0..59)
        }
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        layout(h, 100, 100, 2)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["horizontalCount"])
        assertEquals(1, snap["verticalCount"])
        assertEquals(0, snap["invalidCount"])
    }
}
