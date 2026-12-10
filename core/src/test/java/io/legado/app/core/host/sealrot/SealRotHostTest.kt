package io.legado.app.core.host.sealrot

import io.legado.app.core.host.sealrot.RotEvent
import io.legado.app.core.host.sealrot.RotMark
import io.legado.app.core.host.sealrot.RotStage
import io.legado.app.core.host.sealrot.SealRotHost
import io.legado.app.core.host.sealrot.SealRotStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落章倾斜角纯 JVM 单测：定点几何与外接框断言均为具体值——改坏行为即变红。
 */
class SealRotHostTest {

    private fun host() = SealRotHost()

    private fun rotate(h: SealRotHost, angle: Int, nowMs: Long = 1700000000000L) {
        h.dispatch(RotEvent.Rotate(angle = angle, nowMs = nowMs))
    }

    @Test
    fun `fresh host starts empty with default frame`() {
        val h = host()
        assertEquals(0, h.state.angle)
        assertEquals(48, h.state.bboxWidth)
        assertEquals(48, h.state.bboxHeight)
        assertEquals(4, h.state.corners.size)
        assertFalse(h.state.cropNeeded)
        assertEquals(RotStage.Empty, h.stage)
    }

    @Test
    fun `zero angle keeps original frame without crop`() {
        val h = host()
        rotate(h, 0)
        assertEquals(48, h.state.bboxWidth)
        assertEquals(48, h.state.bboxHeight)
        assertFalse(h.state.cropNeeded)
        assertEquals(RotMark.PLAIN, h.lastMark)
        assertEquals(RotStage.Ready, h.stage)
    }

    @Test
    fun `fifteen degree grows bounding box and needs crop`() {
        val h = host()
        rotate(h, 15)
        assertEquals(58, h.state.bboxWidth)
        assertEquals(58, h.state.bboxHeight)
        assertTrue(h.state.cropNeeded)
        assertEquals(RotMark.CROPPED, h.lastMark)
        assertEquals(1, h.stats.croppedCount)
    }

    @Test
    fun `negative fifteen degree keeps symmetric box`() {
        val h = host()
        rotate(h, -15)
        assertEquals(58, h.state.bboxWidth)
        assertEquals(58, h.state.bboxHeight)
        assertTrue(h.state.cropNeeded)
    }

    @Test
    fun `first corner rotates to expected fixed point`() {
        val h = host()
        rotate(h, 15)
        val first = h.state.corners[0]
        assertEquals(16, first.x)
        assertEquals(29, first.y)
    }

    @Test
    fun `negative angle flips corner coordinate signs`() {
        val h = host()
        rotate(h, -15)
        val first = h.state.corners[0]
        assertEquals(29, first.x)
        assertEquals(16, first.y)
    }

    @Test
    fun `angle above fifteen fails and counts invalid`() {
        val h = host()
        rotate(h, 16)
        assertEquals(RotStage.Failed, h.stage)
        assertEquals(RotMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.reasonCode)
    }

    @Test
    fun `angle below minus fifteen fails`() {
        val h = host()
        rotate(h, -16)
        assertEquals(RotStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `zero width fails`() {
        val h = host()
        h.dispatch(RotEvent.Rect(width = 0, height = 48, nowMs = 1700000000000L))
        assertEquals(RotStage.Failed, h.stage)
        assertEquals(RotMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative height fails`() {
        val h = host()
        h.dispatch(RotEvent.Rect(width = 48, height = -4, nowMs = 1700000000000L))
        assertEquals(RotStage.Failed, h.stage)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `oversized width clamps to upper bound and degrades`() {
        val h = host()
        h.dispatch(RotEvent.Rect(width = 5000, height = 48, nowMs = 1700000000000L))
        assertEquals(1, h.stats.clampedCount)
        assertEquals(RotMark.CLAMPED, h.lastMark)
        assertEquals(RotStage.Degraded, h.stage)
    }

    @Test
    fun `valid rect event increments success count once`() {
        val h = host()
        h.dispatch(RotEvent.Rect(width = 48, height = 48, nowMs = 1700000000000L))
        assertEquals(1, h.stats.successCount)
        assertEquals(1, h.stats.rotatedCount)
    }

    @Test
    fun `successful rotation counts rotated once`() {
        val h = host()
        rotate(h, 5)
        assertEquals(1, h.stats.rotatedCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `reset restores empty default frame`() {
        val h = host()
        rotate(h, 15)
        h.dispatch(RotEvent.Reset)
        assertEquals(0, h.state.angle)
        assertEquals(48, h.state.bboxWidth)
        assertEquals(48, h.state.bboxHeight)
        assertFalse(h.state.cropNeeded)
        assertEquals(RotStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries concrete counters`() {
        val h = host()
        rotate(h, 15)
        rotate(h, -15)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["croppedCount"])
        val emptySnap = SealRotStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `event timestamp anchor is carried without system clock`() {
        val h = host()
        rotate(h, 8, nowMs = 1700111222333L)
        assertEquals(1700111222333L, h.lastEventMs)
    }

    @Test
    fun `bounding box stays non negative and corner count fixed`() {
        val h = host()
        rotate(h, 15)
        assertTrue(h.state.bboxWidth >= 0)
        assertTrue(h.state.bboxHeight >= 0)
        assertEquals(4, h.state.corners.size)
    }
}
