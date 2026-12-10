package io.legado.app.core.host.omenmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 星图标注单测：正例（投影坐标、邻近不重叠）/ 边界（空序列、越界夹紧）/
 * 非法（星图缺失、复位）三类齐，断言均为具体值。
 */
class OmenmarkHostTest {

    private fun hostWith(vararg points: SkyMark): OmenmarkHost {
        val h = OmenmarkHost()
        h.dispatch(OmenmarkEvent.MarkReady(points.toList(), 1796619104000L))
        return h
    }

    @Test
    fun `single point projects to canvas position`() {
        val h = hostWith(SkyMark(ra = 10, dec = 20, label = "彗星"))
        assertEquals(MarkStage.Ready, h.stage)
        val entry = h.state.entries.first()
        assertEquals(10, entry.box.x)
        assertEquals(70, entry.box.y)
        assertFalse(entry.box.displaced)
        assertEquals(10, entry.ra)
        assertEquals(20, entry.dec)
    }

    @Test
    fun `overlapping second mark shifts right and records displacement`() {
        val h = hostWith(
            SkyMark(ra = 0, dec = 0, label = "甲"),
            SkyMark(ra = 0, dec = 0, label = "乙"),
        )
        assertEquals(MarkStage.Degraded, h.stage)
        val second = h.state.entries[1].box
        assertTrue(second.displaced)
        assertEquals(48, second.dx)
        assertEquals(0, second.dy)
        assertEquals(1, h.stats.displacedCount)
    }

    @Test
    fun `out of range coordinates clamp and degrade`() {
        val h = hostWith(SkyMark(ra = 500, dec = -120, label = "妖星"))
        assertEquals(MarkStage.Degraded, h.stage)
        assertEquals(364, h.state.entries.first().ra)
        assertEquals(-90, h.state.entries.first().dec)
    }

    @Test
    fun `empty point list settles empty`() {
        val h = OmenmarkHost()
        h.dispatch(OmenmarkEvent.MarkReady(emptyList(), 1L))
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `mark missing fails with reason`() {
        val h = hostWith(SkyMark(ra = 1, dec = 1, label = "彗星"))
        h.dispatch(OmenmarkEvent.MarkMissing("星图断了"))
        assertEquals(MarkStage.Failed, h.stage)
        assertEquals("星图断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears entries back to empty`() {
        val h = hostWith(SkyMark(ra = 5, dec = 5, label = "彗星"))
        h.dispatch(OmenmarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0, h.state.markedCount)
    }

    @Test
    fun `label survives on entry`() {
        val h = hostWith(SkyMark(ra = 30, dec = -30, label = "太白昼见"))
        assertEquals("太白昼见", h.state.entries.first().source.label)
    }

    @Test
    fun `box keeps fixed dimensions`() {
        val h = hostWith(SkyMark(ra = 0, dec = 0, label = "框"))
        val box = h.state.entries.first().box
        assertEquals(OmenmarkHost.BOX_WIDTH, box.width)
        assertEquals(OmenmarkHost.BOX_HEIGHT, box.height)
    }

    @Test
    fun `two separated marks keep original spots`() {
        val h = hostWith(
            SkyMark(ra = 0, dec = 0, label = "甲"),
            SkyMark(ra = 100, dec = 0, label = "乙"),
        )
        assertEquals(MarkStage.Ready, h.stage)
        assertFalse(h.state.entries[0].box.displaced)
        assertFalse(h.state.entries[1].box.displaced)
        assertEquals(100, h.state.entries[1].box.x)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(
            SkyMark(ra = 0, dec = 0, label = "甲"),
            SkyMark(ra = 0, dec = 0, label = "乙"),
        )
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["markedCount"])
        assertEquals(1, snap["displacedCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["dedupedCount"])
        assertFalse(snap.values.any { it < 0 })
        val empty = OmenmarkStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `marked at retains now ms`() {
        val h = hostWith(SkyMark(ra = 2, dec = 2, label = "星"))
        h.dispatch(OmenmarkEvent.MarkReady(listOf(SkyMark(ra = 3, dec = 3, label = "辰")), 4242L))
        assertEquals(4242L, h.state.markedAt)
    }

    @Test
    fun `four marks on same spot displace three beyond first`() {
        val points = buildList {
            repeat(4) { add(SkyMark(ra = 0, dec = 0, label = "聚")) }
        }
        val h = hostWith(*points.toTypedArray())
        val last = h.state.entries.last().box
        assertTrue(last.displaced)
        assertEquals(0, last.dy)
        assertEquals(3, h.stats.displacedCount)
    }

    @Test
    fun `reset retains marked displaced invalid counters`() {
        val h = hostWith(
            SkyMark(ra = 0, dec = 0, label = "甲"),
            SkyMark(ra = 0, dec = 0, label = "乙"),
        )
        h.dispatch(OmenmarkEvent.MarkMissing("星图断了"))
        h.dispatch(OmenmarkEvent.Reset)
        assertEquals(2, h.stats.markedCount)
        assertEquals(1, h.stats.displacedCount)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `mixed batch tallies event marked displaced invalid`() {
        val h = OmenmarkHost()
        h.dispatch(OmenmarkEvent.MarkReady(listOf(SkyMark(ra = 1, dec = 1, label = "星")), 1L))
        h.dispatch(OmenmarkEvent.MarkReady(listOf(SkyMark(ra = 500, dec = -120, label = "妖")), 2L))
        h.dispatch(OmenmarkEvent.MarkMissing("断了"))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(2, snap["markedCount"])
        assertEquals(0, snap["displacedCount"])
        assertEquals(1, snap["invalidCount"])
    }

    @Test
    fun `ra clamps lower zero and dec clamps upper ninety`() {
        val h = hostWith(SkyMark(ra = -10, dec = 120, label = "界"))
        assertEquals(0, h.state.entries.first().ra)
        assertEquals(90, h.state.entries.first().dec)
        assertEquals(MarkStage.Degraded, h.stage)
    }

    @Test
    fun `failed missing state recovers to ready on later ready`() {
        val h = hostWith(SkyMark(ra = 1, dec = 1, label = "彗星"))
        h.dispatch(OmenmarkEvent.MarkMissing("星图断了"))
        h.dispatch(OmenmarkEvent.MarkReady(listOf(SkyMark(ra = 2, dec = 2, label = "辰")), 4242L))
        assertEquals(MarkStage.Ready, h.stage)
        assertEquals(1, h.state.entries.size)
    }

    @Test
    fun `fresh host empty with zero marked at`() {
        val h = OmenmarkHost()
        assertEquals(MarkStage.Empty, h.stage)
        assertEquals(0L, h.state.markedAt)
    }
}
