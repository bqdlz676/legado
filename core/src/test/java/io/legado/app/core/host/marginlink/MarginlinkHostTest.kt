package io.legado.app.core.host.marginlink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引线布线契约：折点、附着点、长度、避让折次与非法入参逐条断言具体值。
 */
class MarginlinkHostTest {

    private val host = MarginlinkHost()

    private fun input(
        anchorX: Int,
        anchorY: Int,
        noteX: Int,
        noteY: Int,
        noteW: Int = 40,
        noteH: Int = 40,
        side: Int = MarginlinkKey.SIDE_RIGHT,
        blockedY: Int = -1,
        blockedH: Int = 0
    ) = MarginlinkInput(
        anchorX = anchorX,
        anchorY = anchorY,
        noteX = noteX,
        noteY = noteY,
        noteW = noteW,
        noteH = noteH,
        side = side,
        blockedY = blockedY,
        blockedH = blockedH,
        nowMs = 2000L
    )

    @Test
    fun rightSideRouteHasRightElbowAndLength() {
        val r = host.route(input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80)) as MarginlinkResult.Ready
        assertEquals(200, r.elbowX)
        assertEquals(100, r.elbowY)
        assertEquals(200, r.attachX)
        assertEquals(100, r.attachY)
        assertEquals(190, r.length)
        assertEquals(2, r.segmentCount)
        assertEquals(false, r.needsDetour)
    }

    @Test
    fun leftSideRouteAttachesToLeftEdge() {
        val r = host.route(
            input(anchorX = 300, anchorY = 100, noteX = 0, noteY = 80, side = MarginlinkKey.SIDE_LEFT)
        ) as MarginlinkResult.Ready
        assertEquals(40, r.attachX)
        assertEquals(100, r.attachY)
        assertEquals(260, r.length)
    }

    @Test
    fun blockedBandOnAnchorRowForcesDetour() {
        val r = host.route(
            input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, blockedY = 90, blockedH = 20)
        ) as MarginlinkResult.Ready
        assertEquals(true, r.needsDetour)
        assertEquals(3, r.segmentCount)
        assertEquals(10, r.detourX)
        assertEquals(126, r.detourY)
    }

    @Test
    fun blockedBandAwayFromAnchorRowKeepsTwoSegments() {
        val r = host.route(
            input(anchorX = 10, anchorY = 40, noteX = 200, noteY = 80, blockedY = 90, blockedH = 20)
        ) as MarginlinkResult.Ready
        assertEquals(false, r.needsDetour)
        assertEquals(2, r.segmentCount)
        assertEquals(0, r.detourY)
    }

    @Test
    fun coincidentAnchorAndAttachAreEmpty() {
        val r = host.route(input(anchorX = 200, anchorY = 100, noteX = 200, noteY = 80))
        assertTrue(r is MarginlinkResult.Empty)
        assertEquals(MarginlinkKey.KEY_COINCIDENT, (r as MarginlinkResult.Empty).reasonKey)
    }

    @Test
    fun zeroNoteWidthFails() {
        val r = host.route(input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, noteW = 0))
        assertTrue(r is MarginlinkResult.Failed)
        assertEquals(MarginlinkKey.CODE_SIZE_ZERO, (r as MarginlinkResult.Failed).code)
    }

    @Test
    fun zeroNoteHeightFails() {
        val r = host.route(input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, noteH = 0))
        assertTrue(r is MarginlinkResult.Failed)
        assertEquals(MarginlinkKey.CODE_SIZE_ZERO, (r as MarginlinkResult.Failed).code)
    }

    @Test
    fun badSideFails() {
        val r = host.route(input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, side = 0))
        assertTrue(r is MarginlinkResult.Failed)
        assertEquals(MarginlinkKey.CODE_BAD_SIDE, (r as MarginlinkResult.Failed).code)
    }

    @Test
    fun negativeNoteWidthFails() {
        val r = host.route(input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, noteW = -3))
        assertTrue(r is MarginlinkResult.Failed)
        assertEquals(MarginlinkKey.CODE_NEGATIVE, (r as MarginlinkResult.Failed).code)
    }

    @Test
    fun negativeBlockedHeightFails() {
        val r = host.route(
            input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, blockedY = 0, blockedH = -4)
        )
        assertTrue(r is MarginlinkResult.Failed)
        assertEquals(MarginlinkKey.CODE_BLOCKED_INVALID, (r as MarginlinkResult.Failed).code)
    }

    @Test
    fun blockedYBelowMinusOneFails() {
        val r = host.route(
            input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, blockedY = -2, blockedH = 4)
        )
        assertTrue(r is MarginlinkResult.Failed)
        assertEquals(MarginlinkKey.CODE_BLOCKED_INVALID, (r as MarginlinkResult.Failed).code)
    }

    @Test
    fun overlongRouteDegrades() {
        val r = host.route(input(anchorX = 0, anchorY = 0, noteX = 2000, noteY = 0))
        assertTrue(r is MarginlinkResult.Degraded)
        assertEquals(2020, (r as MarginlinkResult.Degraded).length)
        assertEquals(MarginlinkKey.KEY_TOO_LONG, r.reasonKey)
    }

    @Test
    fun lengthOfReportsZeroForEmptyAndFailed() {
        val empty = host.route(input(anchorX = 200, anchorY = 100, noteX = 200, noteY = 80))
        val failed = host.route(input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, noteW = 0))
        assertEquals(0, host.lengthOf(empty))
        assertEquals(0, host.lengthOf(failed))
    }

    @Test
    fun detourOfOnlyTrueForBlockedReady() {
        val blocked = host.route(
            input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, blockedY = 90, blockedH = 20)
        )
        val clear = host.route(input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80))
        assertEquals(true, host.detourOf(blocked))
        assertEquals(false, host.detourOf(clear))
    }

    @Test
    fun attachYIsNoteVerticalCenter() {
        val r = host.route(input(anchorX = 10, anchorY = 70, noteX = 200, noteY = 80, noteH = 40)) as MarginlinkResult.Ready
        assertEquals(100, r.attachY)
    }

    @Test
    fun statsCountDetourAndLongLink() {
        val blocked = host.route(
            input(anchorX = 10, anchorY = 100, noteX = 200, noteY = 80, blockedY = 90, blockedH = 20)
        )
        val long = host.route(input(anchorX = 0, anchorY = 0, noteX = 2000, noteY = 0))
        val merged = MarginlinkStats.merge(MarginlinkStats.of(blocked), MarginlinkStats.of(long))
        assertEquals(1, merged.readyCount)
        assertEquals(1, merged.detourCount)
        assertEquals(1, merged.degradedCount)
        assertEquals(1, merged.longCount)
        assertEquals(2, merged.total)
    }
}
