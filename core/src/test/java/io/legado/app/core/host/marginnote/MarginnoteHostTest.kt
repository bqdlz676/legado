package io.legado.app.core.host.marginnote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 批注摆放契约：下置/上翻/降级三类坐标、空态与非法入参逐条断言具体值。
 */
class MarginnoteHostTest {

    private val host = MarginnoteHost()

    private fun input(
        anchorY: Int,
        pageHeight: Int,
        noteHeight: Int,
        topReserve: Int = 20,
        bottomReserve: Int = 20
    ) = MarginnoteInput(
        anchorY = anchorY,
        pageHeight = pageHeight,
        noteHeight = noteHeight,
        topReserve = topReserve,
        bottomReserve = bottomReserve,
        nowMs = 1000L
    )

    @Test
    fun belowRoomyPlacesUnderAnchor() {
        val r = host.place(input(anchorY = 100, pageHeight = 400, noteHeight = 80)) as MarginnoteResult.Ready
        assertEquals(124, r.noteTopY)
        assertEquals(204, r.noteBottomY)
        assertEquals(256, r.availMaxHeight)
        assertEquals(false, r.flipped)
    }

    @Test
    fun aboveRoomyFlipsOverAnchor() {
        val r = host.place(input(anchorY = 300, pageHeight = 400, noteHeight = 80)) as MarginnoteResult.Ready
        assertEquals(196, r.noteTopY)
        assertEquals(276, r.noteBottomY)
        assertEquals(256, r.availMaxHeight)
        assertEquals(true, r.flipped)
    }

    @Test
    fun bothSidesShortDegradesWithClampedHeight() {
        val r = host.place(input(anchorY = 200, pageHeight = 400, noteHeight = 300)) as MarginnoteResult.Degraded
        assertEquals(156, r.clampedHeight)
        assertEquals(true, r.preferredBelow)
        assertEquals(224, r.noteTopY)
        assertEquals(380, r.noteBottomY)
    }

    @Test
    fun degradePrefersAboveWhenAboveAvailLarger() {
        val r = host.place(input(anchorY = 280, pageHeight = 400, noteHeight = 300)) as MarginnoteResult.Degraded
        assertEquals(236, r.clampedHeight)
        assertEquals(false, r.preferredBelow)
        assertEquals(20, r.noteTopY)
        assertEquals(256, r.noteBottomY)
    }

    @Test
    fun zeroNoteHeightIsEmpty() {
        val r = host.place(input(anchorY = 100, pageHeight = 400, noteHeight = 0))
        assertTrue(r is MarginnoteResult.Empty)
        assertEquals(MarginnoteKey.KEY_NOTE_ZERO, (r as MarginnoteResult.Empty).reasonKey)
    }

    @Test
    fun negativeNoteHeightFails() {
        val r = host.place(input(anchorY = 100, pageHeight = 400, noteHeight = -1))
        assertTrue(r is MarginnoteResult.Failed)
        assertEquals(MarginnoteKey.CODE_NEGATIVE, (r as MarginnoteResult.Failed).code)
    }

    @Test
    fun zeroPageHeightFails() {
        val r = host.place(input(anchorY = 0, pageHeight = 0, noteHeight = 80))
        assertTrue(r is MarginnoteResult.Failed)
        assertEquals(MarginnoteKey.CODE_PAGE_ZERO, (r as MarginnoteResult.Failed).code)
    }

    @Test
    fun negativePageHeightFails() {
        val r = host.place(input(anchorY = 0, pageHeight = -12, noteHeight = 80))
        assertTrue(r is MarginnoteResult.Failed)
        assertEquals(MarginnoteKey.CODE_PAGE_ZERO, (r as MarginnoteResult.Failed).code)
    }

    @Test
    fun reservesConsumingWholePageFails() {
        val r = host.place(
            input(anchorY = 10, pageHeight = 40, noteHeight = 80, topReserve = 20, bottomReserve = 20)
        )
        assertTrue(r is MarginnoteResult.Failed)
        assertEquals(MarginnoteKey.CODE_RESERVE_OVER, (r as MarginnoteResult.Failed).code)
    }

    @Test
    fun negativeTopReserveFails() {
        val r = host.place(
            input(anchorY = 10, pageHeight = 400, noteHeight = 80, topReserve = -5, bottomReserve = 20)
        )
        assertTrue(r is MarginnoteResult.Failed)
        assertEquals(MarginnoteKey.CODE_NEGATIVE, (r as MarginnoteResult.Failed).code)
    }

    @Test
    fun negativeAnchorYFails() {
        val r = host.place(input(anchorY = -1, pageHeight = 400, noteHeight = 80))
        assertTrue(r is MarginnoteResult.Failed)
        assertEquals(MarginnoteKey.CODE_ANCHOR_OOB, (r as MarginnoteResult.Failed).code)
    }

    @Test
    fun anchorYAtPageHeightFails() {
        val r = host.place(input(anchorY = 400, pageHeight = 400, noteHeight = 80))
        assertTrue(r is MarginnoteResult.Failed)
        assertEquals(MarginnoteKey.CODE_ANCHOR_OOB, (r as MarginnoteResult.Failed).code)
    }

    @Test
    fun anchorAtLastRowIsValid() {
        val r = host.place(input(anchorY = 399, pageHeight = 400, noteHeight = 20))
        assertTrue(r is MarginnoteResult.Ready)
    }

    @Test
    fun flipOfReportsReadyDirection() {
        val below = host.place(input(anchorY = 100, pageHeight = 400, noteHeight = 80))
        val above = host.place(input(anchorY = 300, pageHeight = 400, noteHeight = 80))
        assertEquals(false, host.flipOf(below))
        assertEquals(true, host.flipOf(above))
    }

    @Test
    fun spanOfMatchesNoteHeight() {
        val ready = host.place(input(anchorY = 100, pageHeight = 400, noteHeight = 80))
        assertEquals(80, host.spanOf(ready))
        assertEquals(0, host.spanOf(host.place(input(anchorY = 100, pageHeight = 400, noteHeight = 0))))
    }

    @Test
    fun statsClassifyReadyDegradedEmptyFailed() {
        val below = host.place(input(anchorY = 100, pageHeight = 400, noteHeight = 80))
        val above = host.place(input(anchorY = 300, pageHeight = 400, noteHeight = 80))
        val empty = host.place(input(anchorY = 100, pageHeight = 400, noteHeight = 0))
        val failed = host.place(input(anchorY = -1, pageHeight = 400, noteHeight = 80))
        val merged = MarginnoteStats.merge(
            MarginnoteStats.of(below),
            MarginnoteStats.merge(MarginnoteStats.of(above), MarginnoteStats.merge(MarginnoteStats.of(empty), MarginnoteStats.of(failed)))
        )
        assertEquals(2, merged.readyCount)
        assertEquals(1, merged.flippedCount)
        assertEquals(1, merged.emptyCount)
        assertEquals(1, merged.failedCount)
        assertEquals(4, merged.total)
    }
}
