package io.legado.app.core.host.bookcovermosaic

import io.legado.app.core.host.bookcovermosaic.BookCoverMosaicHost
import io.legado.app.core.host.bookcovermosaic.CoverCell
import io.legado.app.core.host.bookcovermosaic.MosaicEvent
import io.legado.app.core.host.bookcovermosaic.MosaicMark
import io.legado.app.core.host.bookcovermosaic.MosaicStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 封面马赛克状态机单测：逐条对照派单 §2 判据，断言均为具体值——改坏行为即变红。
 */
class BookCoverMosaicHostTest {

    private fun host() = BookCoverMosaicHost()

    @Test
    fun `data ready empty list lands empty stage`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(emptyList()))
        assertEquals(MosaicStage.Empty, h.stage)
        assertTrue(h.state.cells.isEmpty())
    }

    @Test
    fun `set columns within range accepted`() {
        val h = host()
        h.dispatch(MosaicEvent.SetColumns(5))
        assertEquals(5, h.state.columns)
        assertEquals(MosaicMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.invalidCount)
    }

    @Test
    fun `set columns out of range falls back to three and counts invalid`() {
        val h = host()
        h.dispatch(MosaicEvent.SetColumns(9))
        assertEquals(3, h.state.columns)
        assertEquals(MosaicMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `set gap in range accepted`() {
        val h = host()
        h.dispatch(MosaicEvent.SetGap(7.5f))
        assertEquals(7.5f, h.state.gapDp, 0.0001f)
        assertEquals(MosaicMark.PLAIN, h.lastMark)
    }

    @Test
    fun `set gap below zero clamped to zero`() {
        val h = host()
        h.dispatch(MosaicEvent.SetGap(-2f))
        assertEquals(0f, h.state.gapDp, 0.0001f)
        assertEquals(MosaicMark.CLAMPED, h.lastMark)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `set gap above sixteen clamped to sixteen`() {
        val h = host()
        h.dispatch(MosaicEvent.SetGap(20f))
        assertEquals(16f, h.state.gapDp, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `non positive weight normalized to one and counts invalid`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("a", "/p.jpg", -3f))))
        assertEquals(1.0f, h.state.cells.first().weight, 0.0001f)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `null cover path kept as placeholder cell`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("a", null, 2f))))
        assertEquals(1, h.state.cells.size)
        assertEquals(1, h.stats.placeholderCount)
        assertNull(h.state.cells.first().coverPath)
    }

    @Test
    fun `blank cover path also treated as placeholder`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("a", "   ", 2f))))
        assertEquals(1, h.state.cells.size)
        assertEquals(1, h.stats.placeholderCount)
    }

    @Test
    fun `cells sorted by weight descending`() {
        val h = host()
        h.dispatch(
            MosaicEvent.DataReady(
                listOf(
                    CoverCell("a", "/a.jpg", 5f),
                    CoverCell("b", "/b.jpg", 9f),
                    CoverCell("c", "/c.jpg", 3f),
                )
            )
        )
        assertEquals(listOf("b", "a", "c"), h.state.cells.map { it.id })
    }

    @Test
    fun `same weight tie broken by id ascending`() {
        val h = host()
        h.dispatch(
            MosaicEvent.DataReady(
                listOf(
                    CoverCell("b", "/b.jpg", 4f),
                    CoverCell("a", "/a.jpg", 4f),
                    CoverCell("c", "/c.jpg", 4f),
                )
            )
        )
        assertEquals(listOf("a", "b", "c"), h.state.cells.map { it.id })
    }

    @Test
    fun `data missing enters failed stage`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("a", "/a.jpg", 1f))))
        h.dispatch(MosaicEvent.DataMissing("封面源不可用"))
        assertEquals(MosaicStage.Failed, h.stage)
        assertEquals(MosaicMark.FAILED, h.lastMark)
        assertEquals("封面源不可用", h.lastHint)
    }

    @Test
    fun `reset returns to empty snapshot`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("a", "/a.jpg", 1f))))
        h.dispatch(MosaicEvent.Reset)
        assertEquals(MosaicStage.Empty, h.stage)
        assertTrue(h.state.cells.isEmpty())
        assertEquals(3, h.state.columns)
    }

    @Test
    fun `degraded stage after invalid or placeholder`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("a", null, 0f))))
        assertEquals(MosaicStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(MosaicEvent.SetGap(-1f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(0, snap["placeholderCount"])
        assertEquals(0, snap["invalidCount"])
    }

    @Test
    fun `boundary columns and gap accepted`() {
        val h = host()
        h.dispatch(MosaicEvent.SetColumns(2))
        assertEquals(2, h.state.columns)
        h.dispatch(MosaicEvent.SetColumns(6))
        assertEquals(6, h.state.columns)
        h.dispatch(MosaicEvent.SetGap(0f))
        assertEquals(0f, h.state.gapDp, 0.0001f)
        h.dispatch(MosaicEvent.SetGap(16f))
        assertEquals(16f, h.state.gapDp, 0.0001f)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `mixed batch splits invalid and placeholder`() {
        val h = host()
        h.dispatch(
            MosaicEvent.DataReady(
                listOf(
                    CoverCell("a", "/a.jpg", -1f),
                    CoverCell("b", null, 2f),
                    CoverCell("c", "/c.jpg", 4f)
                )
            )
        )
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.stats.placeholderCount)
        assertEquals(3, h.state.cells.size)
        assertEquals(listOf("c", "b", "a"), h.state.cells.map { it.id })
        val snap = h.stats.snapshot()
        assertEquals(1, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `data ready recovers after missing and reset keeps stats`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("a", "/a.jpg", 1f))))
        h.dispatch(MosaicEvent.DataMissing("封面源不可用"))
        h.dispatch(MosaicEvent.DataReady(listOf(CoverCell("b", "/b.jpg", 2f))))
        assertEquals(MosaicStage.Ready, h.stage)
        assertEquals(1, h.state.cells.size)
        h.dispatch(MosaicEvent.Reset)
        assertEquals(MosaicStage.Empty, h.stage)
        assertEquals(4, h.stats.eventTotal)
    }

    @Test
    fun `empty data ready still counts success`() {
        val h = host()
        h.dispatch(MosaicEvent.DataReady(emptyList()))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        assertEquals(0, snap["placeholderCount"])
    }
}
