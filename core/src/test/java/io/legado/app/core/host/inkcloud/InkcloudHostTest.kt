package io.legado.app.core.host.inkcloud

import io.legado.app.core.host.inkcloud.CloudLayer
import io.legado.app.core.host.inkcloud.InkcloudEvent
import io.legado.app.core.host.inkcloud.InkcloudMark
import io.legado.app.core.host.inkcloud.InkcloudStage
import io.legado.app.core.host.inkcloud.InkcloudHost
import io.legado.app.core.host.inkcloud.InkcloudStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页墨云状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcloudHostTest {

    @Test
    fun `fresh host starts empty with zero spread`() {
        val h = InkcloudHost()
        assertEquals(InkcloudStage.Empty, h.stage)
        assertEquals(0f, h.state.spread, 1e-4f)
        assertTrue(h.state.layers.isEmpty())
    }

    @Test
    fun `clean layers land ready and survive`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(0.2f, 0.4f), CloudLayer(0.8f, 0.9f))))
        assertEquals(InkcloudStage.Ready, h.stage)
        assertEquals(2, h.state.layers.size)
    }

    @Test
    fun `radius out of range clamps and counts clamped`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(-0.4f, 0.5f), CloudLayer(1.6f, 0.7f))))
        assertEquals(0f, h.state.layers[0].radius, 1e-4f)
        assertEquals(1f, h.state.layers[1].radius, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkcloudStage.Degraded, h.stage)
    }

    @Test
    fun `density out of range clamps and counts clamped`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(0.3f, -0.2f), CloudLayer(0.6f, 1.8f))))
        assertEquals(0f, h.state.layers[0].density, 1e-4f)
        assertEquals(1f, h.state.layers[1].density, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `duplicate radius keeps denser layer and counts deduped`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(0.5f, 0.3f), CloudLayer(0.5f, 0.8f))))
        assertEquals(1, h.state.layers.size)
        assertEquals(0.8f, h.state.layers[0].density, 1e-4f)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(InkcloudMark.DEDUPED, h.lastMark)
    }

    @Test
    fun `layers sort ascending by radius stably`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(0.9f, 0.2f), CloudLayer(0.1f, 0.6f), CloudLayer(0.5f, 0.4f))))
        assertEquals(0.1f, h.state.layers[0].radius, 1e-4f)
        assertEquals(0.5f, h.state.layers[1].radius, 1e-4f)
        assertEquals(0.9f, h.state.layers[2].radius, 1e-4f)
    }

    @Test
    fun `more than six layers keeps six largest radius and counts trimmed`() {
        val raw = (1..7).map { CloudLayer(it * 0.1f, 0.5f) }
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(raw))
        assertEquals(6, h.state.layers.size)
        assertEquals(0.2f, h.state.layers.first().radius, 1e-4f)
        assertEquals(0.7f, h.state.layers.last().radius, 1e-4f)
        assertEquals(1, h.stats.trimmedCount)
        assertEquals(InkcloudMark.TRIMMED, h.lastMark)
    }

    @Test
    fun `expand accumulates positive delta into spread`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.Expand(0.3f))
        assertEquals(0.3f, h.state.spread, 1e-4f)
        h.dispatch(InkcloudEvent.Expand(0.4f))
        assertEquals(0.7f, h.state.spread, 1e-4f)
    }

    @Test
    fun `non positive expand delta is rejected`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.Expand(0f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkcloudMark.REJECTED, h.lastMark)
        h.dispatch(InkcloudEvent.Expand(-0.5f))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0f, h.state.spread, 1e-4f)
    }

    @Test
    fun `expand clamps spread at one and counts clamped`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.Expand(0.8f))
        h.dispatch(InkcloudEvent.Expand(0.5f))
        assertEquals(1f, h.state.spread, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkcloudStage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(0.2f, 0.4f))))
        h.dispatch(InkcloudEvent.Reset)
        assertEquals(InkcloudStage.Empty, h.stage)
        assertTrue(h.state.layers.isEmpty())
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite layer enters failed and later events are rejected`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(Float.NaN, 0.5f))))
        assertEquals(InkcloudStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkcloudEvent.Expand(0.2f))
        // fail() 自身计 rejectedCount+1（Host.kt:204）；其后 Failed 态 reject 再 +1（:196），共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkcloudMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(-0.4f, 0.5f), CloudLayer(0.5f, 0.8f), CloudLayer(0.5f, 0.2f))))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["dedupedCount"])
        val emptySnap = InkcloudStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names layer field`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(Float.NaN, 0.5f))))
        assertTrue(h.reason!!.contains("墨云层"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.DataReady(listOf(CloudLayer(Float.POSITIVE_INFINITY, 0.5f))))
        h.dispatch(InkcloudEvent.Reset)
        assertEquals(InkcloudStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkcloudMark.PLAIN, h.lastMark)
    }

    @Test
    fun `non finite expand enters failed`() {
        val h = InkcloudHost()
        h.dispatch(InkcloudEvent.Expand(Float.NEGATIVE_INFINITY))
        assertEquals(InkcloudStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("扩散增量"))
    }
}
