package io.legado.app.core.host.chapcurl

import io.legado.app.core.host.chapcurl.CurlDirection
import io.legado.app.core.host.chapcurl.CurlEvent
import io.legado.app.core.host.chapcurl.CurlMark
import io.legado.app.core.host.chapcurl.CurlStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 章节卷曲过渡纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ChapcurlHostTest {

    private fun host() = ChapcurlHost()

    private fun configure(h: ChapcurlHost) {
        h.dispatch(CurlEvent.Configure(canvasWidth = 1000, canvasHeight = 800))
    }

    @Test
    fun `initial state empty with zero curl metrics`() {
        val h = host()
        assertEquals(0, h.frame.curlWidth)
        assertEquals(0, h.frame.shadowBand)
        assertEquals(0, h.frame.cornerX)
        assertEquals(0, h.frame.cornerY)
        assertFalse(h.frame.configured)
        assertEquals(CurlStage.Empty, h.stage)
    }

    @Test
    fun `valid configure lands ready with corner at right edge`() {
        val h = host()
        configure(h)
        assertEquals(0, h.frame.curlWidth)
        assertEquals(0, h.frame.shadowBand)
        assertEquals(1000, h.frame.cornerX)
        assertEquals(0, h.frame.cornerY)
        assertEquals(CurlStage.Ready, h.stage)
    }

    @Test
    fun `right curl at start keeps corner at right edge`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = 0, direction = CurlDirection.RIGHT, nowMs = 0L))
        assertEquals(0, h.frame.curlWidth)
        assertEquals(0, h.frame.shadowBand)
        assertEquals(1000, h.frame.cornerX)
        assertEquals(0, h.frame.cornerY)
        assertEquals(1, h.stats.rightCount)
        assertEquals(1, h.stats.edgeCount)
    }

    @Test
    fun `right curl at half yields half width band and mid corner`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = 500, direction = CurlDirection.RIGHT, nowMs = 0L))
        assertEquals(500, h.frame.curlWidth)
        assertEquals(62, h.frame.shadowBand)
        assertEquals(500, h.frame.cornerX)
        assertEquals(400, h.frame.cornerY)
        assertEquals(CurlMark.RIGHT, h.lastMark)
    }

    @Test
    fun `right curl at end yields full width band and left corner`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = 1000, direction = CurlDirection.RIGHT, nowMs = 0L))
        assertEquals(1000, h.frame.curlWidth)
        assertEquals(125, h.frame.shadowBand)
        assertEquals(0, h.frame.cornerX)
        assertEquals(800, h.frame.cornerY)
    }

    @Test
    fun `left curl at half places corner at half width`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = 500, direction = CurlDirection.LEFT, nowMs = 0L))
        assertEquals(500, h.frame.cornerX)
        assertEquals(400, h.frame.cornerY)
        assertEquals(1, h.stats.leftCount)
    }

    @Test
    fun `left curl at end places corner at left edge`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = 1000, direction = CurlDirection.LEFT, nowMs = 0L))
        assertEquals(1000, h.frame.cornerX)
        assertEquals(800, h.frame.cornerY)
    }

    @Test
    fun `left curl at start keeps corner at left edge`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = 0, direction = CurlDirection.LEFT, nowMs = 0L))
        assertEquals(0, h.frame.cornerX)
        assertEquals(0, h.frame.cornerY)
    }

    @Test
    fun `negative progress clamps to zero and degrades`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = -25, direction = CurlDirection.RIGHT, nowMs = 0L))
        assertEquals(0, h.frame.curlWidth)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CurlMark.CLAMPED, h.lastMark)
        assertEquals(CurlStage.Degraded, h.stage)
    }

    @Test
    fun `progress above thousand clamps to full`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Probe(progress = 1100, direction = CurlDirection.RIGHT, nowMs = 0L))
        assertEquals(1000, h.frame.curlWidth)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CurlStage.Degraded, h.stage)
    }

    @Test
    fun `invalid canvas width fails and counts invalid`() {
        val h = host()
        h.dispatch(CurlEvent.Configure(canvasWidth = 0, canvasHeight = 800))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CurlMark.INVALID, h.lastMark)
        assertEquals(CurlStage.Failed, h.stage)
    }

    @Test
    fun `invalid canvas height fails and counts invalid`() {
        val h = host()
        h.dispatch(CurlEvent.Configure(canvasWidth = 1000, canvasHeight = 0))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(CurlStage.Failed, h.stage)
    }

    @Test
    fun `probe before configure stays empty`() {
        val h = host()
        h.dispatch(CurlEvent.Probe(progress = 500, direction = CurlDirection.RIGHT, nowMs = 0L))
        assertEquals(CurlMark.OFF, h.lastMark)
        assertEquals(CurlStage.Empty, h.stage)
    }

    @Test
    fun `reset clears configuration and restores empty`() {
        val h = host()
        configure(h)
        h.dispatch(CurlEvent.Reset)
        assertFalse(h.frame.configured)
        assertEquals(0, h.frame.curlWidth)
        assertEquals(0, h.frame.cornerX)
        assertEquals(CurlStage.Empty, h.stage)
    }
}
