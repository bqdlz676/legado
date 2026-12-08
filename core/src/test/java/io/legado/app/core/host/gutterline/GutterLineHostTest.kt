package io.legado.app.core.host.gutterline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 每页行数测算单测：正例（整步排满、无段距、大段距）/ 边界（单步超限收缩、
 * 余量取整、恰好一步）/ 非法（版心高非正、间距为负、行数为负）三类齐，
 * 断言均为具体值。
 */
class GutterLineHostTest {

    private fun host() = GutterLineHost()

    private fun model(
        areaHeight: Long,
        lineHeight: Int,
        paraSpacing: Int,
        contentLines: Int
    ) = GutterLineModel(areaHeight, lineHeight, paraSpacing, contentLines, 1700000000000L)

    @Test
    fun `ready computes capacity and remainder`() {
        val state = host().resolve(model(1600L, 40, 8, 30))
        assertTrue(state is GutterLineState.Ready)
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(33, stats.linesPerPage)
        assertEquals(16L, stats.lastLineRemainder)
        assertFalse(stats.overflow)
    }

    @Test
    fun `overflow flags when content exceeds capacity`() {
        val state = host().resolve(model(1600L, 40, 8, 34))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(33, stats.linesPerPage)
        assertEquals(16L, stats.lastLineRemainder)
        assertTrue(stats.overflow)
    }

    @Test
    fun `zero spacing packs lines by line height`() {
        val state = host().resolve(model(1600L, 40, 0, 40))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(40, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
        assertFalse(stats.overflow)
    }

    @Test
    fun `remainder keeps leftover pixels after full lines`() {
        val state = host().resolve(model(1610L, 40, 0, 40))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(40, stats.linesPerPage)
        assertEquals(10L, stats.lastLineRemainder)
    }

    @Test
    fun `degraded keeps single line when pitch exceeds height`() {
        val state = host().resolve(model(45L, 40, 8, 1))
        assertTrue(state is GutterLineState.Degraded)
        val stats = (state as GutterLineState.Degraded).stats
        assertEquals(1, stats.linesPerPage)
        assertEquals(5L, stats.lastLineRemainder)
        assertFalse(stats.overflow)
    }

    @Test
    fun `degraded drops to zero lines when line height too tall`() {
        val state = host().resolve(model(30L, 40, 0, 1))
        val stats = (state as GutterLineState.Degraded).stats
        assertEquals(0, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
        assertTrue(stats.overflow)
    }

    @Test
    fun `zero line height is empty`() {
        val state = host().resolve(model(1600L, 0, 8, 1))
        assertTrue(state is GutterLineState.Empty)
    }

    @Test
    fun `negative line height is empty`() {
        val state = host().resolve(model(1600L, -4, 8, 1))
        assertTrue(state is GutterLineState.Empty)
    }

    @Test
    fun `zero area height is failed`() {
        val state = host().resolve(model(0L, 40, 8, 1))
        assertTrue(state is GutterLineState.Failed)
    }

    @Test
    fun `negative para spacing is failed`() {
        val state = host().resolve(model(1600L, 40, -1, 1))
        assertTrue(state is GutterLineState.Failed)
    }

    @Test
    fun `negative content lines is failed`() {
        val state = host().resolve(model(1600L, 40, 8, -2))
        assertTrue(state is GutterLineState.Failed)
    }

    @Test
    fun `exact pitch fills area with zero remainder`() {
        val state = host().resolve(model(48L, 40, 8, 1))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(1, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
    }

    @Test
    fun `large spacing reduces capacity`() {
        val state = host().resolve(model(200L, 30, 20, 4))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(4, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
        assertFalse(stats.overflow)
    }

    @Test
    fun `degraded zero capacity does not overflow empty content`() {
        val state = host().resolve(model(30L, 40, 0, 0))
        val stats = (state as GutterLineState.Degraded).stats
        assertEquals(0, stats.linesPerPage)
        assertFalse(stats.overflow)
    }

    @Test
    fun `capacity drops to zero under tall line height`() {
        val state = host().resolve(model(39L, 40, 0, 1))
        val stats = (state as GutterLineState.Degraded).stats
        assertEquals(0, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
        assertTrue(stats.overflow)
    }

    @Test
    fun `empty content never overflows a ready page`() {
        val state = host().resolve(model(1600L, 40, 8, 0))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(33, stats.linesPerPage)
        assertFalse(stats.overflow)
    }

    @Test
    fun `degraded remainder stays zero under oversized line`() {
        val state = host().resolve(model(10L, 40, 0, 0))
        val stats = (state as GutterLineState.Degraded).stats
        assertEquals(0, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
    }

    @Test
    fun `spacing alone lifts pitch above area height`() {
        val state = host().resolve(model(47L, 40, 8, 1))
        val stats = (state as GutterLineState.Degraded).stats
        assertEquals(1, stats.linesPerPage)
        assertEquals(7L, stats.lastLineRemainder)
        assertFalse(stats.overflow)
    }

    @Test
    fun `content beyond capacity flags overflow`() {
        val state = host().resolve(model(480L, 40, 8, 11))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(10, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
        assertTrue(stats.overflow)
    }

    @Test
    fun `exact multiple of pitch fills area`() {
        val state = host().resolve(model(240L, 40, 8, 5))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(5, stats.linesPerPage)
        assertEquals(0L, stats.lastLineRemainder)
    }

    @Test
    fun `single line fits leaving small remainder`() {
        val state = host().resolve(model(44L, 40, 0, 1))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(1, stats.linesPerPage)
        assertEquals(4L, stats.lastLineRemainder)
        assertFalse(stats.overflow)
    }

    @Test
    fun `content exactly at capacity does not overflow`() {
        val state = host().resolve(model(1600L, 40, 8, 33))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(33, stats.linesPerPage)
        assertFalse(stats.overflow)
    }

    // 边界 · 降级单行容量下，正文两行仍判溢出。
    @Test
    fun `degraded single capacity overflows second line`() {
        val state = host().resolve(model(45L, 40, 8, 2))
        val stats = (state as GutterLineState.Degraded).stats
        assertEquals(1, stats.linesPerPage)
        assertTrue(stats.overflow)
    }

    // 对账 · 无段距双行容量，余量为版心高减两倍行高。
    @Test
    fun `two lines without spacing leave leftover`() {
        val state = host().resolve(model(88L, 40, 0, 2))
        val stats = (state as GutterLineState.Ready).stats
        assertEquals(2, stats.linesPerPage)
        assertEquals(8L, stats.lastLineRemainder)
        assertFalse(stats.overflow)
    }
}
