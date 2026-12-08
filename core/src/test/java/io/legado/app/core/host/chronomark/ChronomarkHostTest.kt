package io.legado.app.core.host.chronomark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 纪元标注状态机单测：逐条对照派单主题判据，断言均为具体值——改坏行为即变红。
 */
class ChronomarkHostTest {

    private fun seg(
        name: String,
        start: Int,
        end: Int,
        eraName: String,
        eraStart: Int,
    ): EraSegment = EraSegment(
        name = name,
        startYear = start,
        endYear = end,
        eraName = eraName,
        eraStartYear = eraStart,
    )

    private fun hostedWith(vararg segments: EraSegment): ChronomarkHost {
        val h = ChronomarkHost()
        h.dispatch(ChronomarkEvent.Register(segments.toList()))
        return h
    }

    private fun sampleSegments(): List<EraSegment> = listOf(
        seg("zhenguan", 627, 649, "贞观", 627),
        seg("yonghui", 649, 655, "永徽", 649),
    )

    @Test
    fun `first year of era renders era yuan year`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(627)))
        assertEquals("贞观元年", h.state.entries.first().primary)
        assertFalse(h.state.entries.first().dual)
    }

    @Test
    fun `mid era year renders era plus local number`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(628)))
        assertEquals("贞观2年", h.state.entries.first().primary)
    }

    @Test
    fun `boundary year marked dual with secondary era`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(649)))
        val entry = h.state.entries.first()
        assertTrue(entry.dual)
        assertNotNull(entry.secondary)
        assertEquals(1, h.state.dualCount)
    }

    @Test
    fun `outside year falls back to ad direct label`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(300)))
        assertEquals("公元300年", h.state.entries.first().primary)
        assertNull(h.state.entries.first().secondary)
        assertEquals(1, h.state.fallbackCount)
        assertEquals(MarkStage.Degraded, h.stage)
    }

    @Test
    fun `outside negative year renders before christ fallback`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(-221)))
        assertEquals("公元前221年", h.state.entries.first().primary)
    }

    @Test
    fun `inverted segment rejected and excluded`() {
        val h = hostedWith(seg("bad", 700, 600, "贞元", 700))
        h.dispatch(ChronomarkEvent.Annotate(listOf(650)))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals("公元650年", h.state.entries.first().primary)
    }

    @Test
    fun `blank segment name rejected`() {
        val h = hostedWith(seg("  ", 627, 649, "贞观", 627))
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `duplicate segment name keeps first`() {
        val h = hostedWith(
            seg("dup", 627, 649, "贞观", 627),
            seg("dup", 700, 750, "贞元", 700),
        )
        h.dispatch(ChronomarkEvent.Annotate(listOf(720)))
        assertEquals(1, h.stats.dedupedCount)
        assertEquals("公元720年", h.state.entries.first().primary)
    }

    @Test
    fun `empty annotation lands empty stage`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(emptyList()))
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `data missing fails with reason`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.DataMissing("纪年表断了"))
        assertEquals(MarkStage.Failed, h.stage)
        assertEquals("纪年表断了", h.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears segments so later annotate falls back`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Reset)
        h.dispatch(ChronomarkEvent.Annotate(listOf(628)))
        assertEquals(MarkStage.Degraded, h.stage)
        assertEquals("公元628年", h.state.entries.first().primary)
    }

    @Test
    fun `annotate before register falls back for every year`() {
        val h = ChronomarkHost()
        h.dispatch(ChronomarkEvent.Annotate(listOf(100, 200)))
        assertEquals(2, h.state.fallbackCount)
        assertEquals(MarkStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(649, 300)))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["dualCount"])
        assertEquals(1, snap["fallbackCount"])
        val empty = ChronomarkStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `reset retains rejected and invalid counters`() {
        val h = hostedWith(seg("bad", 700, 600, "贞元", 700))
        h.dispatch(ChronomarkEvent.DataMissing("纪年表断了"))
        h.dispatch(ChronomarkEvent.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(MarkStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `clean registered annotation lands ready`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(628)))
        assertEquals(MarkStage.Ready, h.stage)
        assertEquals(0, h.state.dualCount)
        assertEquals(0, h.state.fallbackCount)
    }

    @Test
    fun `dual entry secondary renders next era yuan year`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.Annotate(listOf(649)))
        assertEquals("永徽元年", h.state.entries.first().secondary)
    }

    @Test
    fun `data missing snapshot invalid count`() {
        val h = hostedWith(*sampleSegments().toTypedArray())
        h.dispatch(ChronomarkEvent.DataMissing("纪年表断了"))
        assertEquals(1, h.stats.snapshot()["invalidCount"])
    }
}
