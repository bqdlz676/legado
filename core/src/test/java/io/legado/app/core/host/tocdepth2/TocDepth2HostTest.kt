package io.legado.app.core.host.tocdepth2

import io.legado.app.core.host.tocdepth2.Depth2Event
import io.legado.app.core.host.tocdepth2.Depth2Stage
import io.legado.app.core.host.tocdepth2.Depth2Row
import io.legado.app.core.host.tocdepth2.TocDepth2Host
import io.legado.app.core.host.tocdepth2.TocDepth2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 层级归一化（tocdepth2）单测：断言归一化层级、缩进、修补与异常标记的具体值。
 */
class TocDepth2HostTest {

    private fun host() = TocDepth2Host()

    private fun rows(vararg levels: Int): List<Depth2Row> =
        levels.mapIndexed { i, lv -> Depth2Row("n$i", "标题$i", lv) }

    @Test
    fun `flat level one rows normalize to level one indent zero`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 1, 1), 1000L))
        assertEquals(Depth2Stage.Ready, h.stage)
        assertEquals(listOf(1, 1, 1), h.state.normalized.map { it.level })
        assertTrue(h.state.normalized.all { it.indent == 0 })
    }

    @Test
    fun `nested levels one to four map indent zero to three`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 2, 3, 4), 1000L))
        assertEquals(listOf(0, 1, 2, 3), h.state.normalized.map { it.indent })
        assertEquals(listOf(1, 2, 3, 4), h.state.normalized.map { it.level })
    }

    @Test
    fun `level five clamps to four and counts abnormal`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(5), 1000L))
        // 5 先夹到 4；首行 upper=prev0+1=1，超父级修补下压到 1。
        assertEquals(1, h.state.normalized.first().level)
        assertEquals(1, h.stats.abnormalCount)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.normalized.first().abnormal)
    }

    @Test
    fun `level zero clamps to one and abnormal`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(0), 1000L))
        assertEquals(1, h.state.normalized.first().level)
        assertTrue(h.state.normalized.first().abnormal)
    }

    @Test
    fun `negative level counts abnormal`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(-3), 1000L))
        assertEquals(1, h.stats.abnormalCount)
        assertEquals(1, h.state.normalized.first().level)
    }

    @Test
    fun `jump from one to three repairs to two`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 3), 1000L))
        assertEquals(2, h.state.normalized[1].level)
        assertTrue(h.state.normalized[1].repaired)
        assertEquals(1, h.stats.repairedCount)
    }

    @Test
    fun `jump from one to four repairs to two not three`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 4), 1000L))
        assertEquals(2, h.state.normalized[1].level)
        assertTrue(h.state.normalized[1].repaired)
    }

    @Test
    fun `first row level three repairs to one`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(3), 1000L))
        assertEquals(1, h.state.normalized.first().level)
        assertTrue(h.state.normalized.first().repaired)
    }

    @Test
    fun `consecutive step marks repaired false`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 2, 2, 3), 1000L))
        assertTrue(h.state.normalized.all { !it.repaired })
    }

    @Test
    fun `abnormal flag stays false for valid levels`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 2, 3), 1000L))
        assertTrue(h.state.normalized.all { !it.abnormal })
    }

    @Test
    fun `indent matches normalized level`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(2, 3, 4), 1000L))
        h.state.normalized.forEach { assertEquals(it.level - 1, it.indent) }
    }

    @Test
    fun `mixed sequence produces expected normalized levels`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 4, 2, 5, 1), 1000L))
        // 第4个 5 夹到 4，上一行 level2 → upper=3，修补下压到 3。
        assertEquals(listOf(1, 2, 2, 3, 1), h.state.normalized.map { it.level })
    }

    @Test
    fun `empty ready settles empty`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(emptyList(), 1000L))
        assertEquals(Depth2Stage.Empty, h.stage)
        assertEquals(0, h.normalizedCount)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(Depth2Event.DataMissing("parse fail", 1000L))
        assertEquals(Depth2Stage.Failed, h.stage)
        assertEquals("parse fail", h.reason)
    }

    @Test
    fun `reset returns to empty`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 2), 1000L))
        h.dispatch(Depth2Event.Reset)
        assertEquals(Depth2Stage.Empty, h.stage)
        assertTrue(h.state.normalized.isEmpty())
    }

    @Test
    fun `degraded stage when any repair happens`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(1, 4), 1000L))
        assertEquals(Depth2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val snap: Map<String, Int> = TocDepth2Stats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("repairedCount"))
        assertTrue(snap.containsKey("abnormalCount"))
        assertTrue(snap.containsKey("clampedCount"))
    }

    @Test
    fun `clamp then repair keeps level four under upper bound`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(3, 6), 1000L))
        // 6 夹到 4；上一行修补后 level1 → upper=2，再修补下压到 2，记 repaired。
        assertEquals(2, h.state.normalized[1].level)
        assertTrue(h.state.normalized[1].repaired)
    }

    @Test
    fun `repair never exceeds four at top level`() {
        val h = host()
        h.dispatch(Depth2Event.DataReady(rows(4, 6), 1000L))
        // 4 首行修补到 1；6 夹到 4 后 upper=2，修补下压到 2，level6>4 记 abnormal。
        assertEquals(2, h.state.normalized[1].level)
        assertTrue(h.state.normalized[1].abnormal)
    }
}
