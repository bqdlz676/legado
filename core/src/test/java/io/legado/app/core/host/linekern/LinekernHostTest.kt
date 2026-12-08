package io.legado.app.core.host.linekern

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** linekern 字距与标点挤压纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class LinekernHostTest {

    @Test
    fun `plain glyphs keep original width and save nothing`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('汉', 10f), KernGlyph('字', 10f)), 1000L))
        assertEquals(LinekernStage.Ready, h.stage)
        assertEquals(20f, h.state.totalOriginal, 0.0001f)
        assertEquals(20f, h.state.totalCompressed, 0.0001f)
        assertEquals(0f, h.state.savedWidth, 0.0001f)
    }

    @Test
    fun `single punctuation halves its width`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('。', 10f)), 1000L))
        val entry = h.state.entries.first()
        assertTrue(entry.squeezed)
        assertEquals(5f, entry.compressedWidth, 0.0001f)
    }

    @Test
    fun `two consecutive punctuation both compressed`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('！', 10f), KernGlyph('？', 10f)), 1000L))
        assertEquals(5f, h.state.entries[0].compressedWidth, 0.0001f)
        assertEquals(5f, h.state.entries[1].compressedWidth, 0.0001f)
        assertEquals(LinekernStage.Ready, h.stage)
    }

    @Test
    fun `han characters are not squeezed`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('你', 10f), KernGlyph('好', 10f)), 1000L))
        assertTrue(h.state.entries.all { !it.squeezed })
        assertEquals(10f, h.state.entries[0].compressedWidth, 0.0001f)
    }

    @Test
    fun `saved width is original minus compressed`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('汉', 10f), KernGlyph('。', 10f), KernGlyph('字', 10f)), 1000L))
        assertEquals(30f, h.state.totalOriginal, 0.0001f)
        assertEquals(25f, h.state.totalCompressed, 0.0001f)
        assertEquals(5f, h.state.savedWidth, 0.0001f)
    }

    @Test
    fun `three punctuation run degrades as cluster`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('。', 10f), KernGlyph('，', 10f), KernGlyph('！', 10f)), 1000L))
        assertEquals(LinekernStage.Degraded, h.stage)
        assertEquals(KernMark.CLUSTER, h.lastMark)
        assertEquals(1, h.stats.clusterBatches)
    }

    @Test
    fun `negative glyph width fails`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('x', -1f)), 1000L))
        assertEquals(LinekernStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `infinite glyph width fails`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('x', Float.POSITIVE_INFINITY)), 1000L))
        assertEquals(LinekernStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        // -∞ 同为非有限，同样拒收
        val neg = LinekernHost()
        neg.dispatch(LinekernEvent.Kern(listOf(KernGlyph('x', Float.NEGATIVE_INFINITY)), 1000L))
        assertEquals(LinekernStage.Failed, neg.stage)
    }

    @Test
    fun `empty glyph list lands empty`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(emptyList(), 1000L))
        assertEquals(LinekernStage.Empty, h.stage)
        assertEquals(0f, h.state.totalCompressed, 0.0001f)
    }

    @Test
    fun `reset returns to empty`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('。', 10f)), 1000L))
        h.dispatch(LinekernEvent.Reset)
        assertEquals(LinekernStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `entry index preserved in order`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('a', 8f), KernGlyph('b', 8f), KernGlyph('c', 8f)), 1000L))
        assertEquals(0, h.state.entries[0].index)
        assertEquals(1, h.state.entries[1].index)
        assertEquals(2, h.state.entries[2].index)
    }

    @Test
    fun `compressed below readable floor degrades`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('、', 0.1f)), 1000L))
        assertEquals(LinekernStage.Degraded, h.stage)
        assertEquals(0.05f, h.state.entries.first().compressedWidth, 0.0001f)
    }

    @Test
    fun `mixed batch totals concrete`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('你', 12f), KernGlyph('，', 8f), KernGlyph('世', 12f), KernGlyph('界', 12f)), 1000L))
        assertEquals(44f, h.state.totalOriginal, 0.0001f)
        assertEquals(40f, h.state.totalCompressed, 0.0001f)
        assertEquals(4f, h.state.savedWidth, 0.0001f)
        assertFalse(h.state.entries[0].squeezed)
    }

    @Test
    fun `stats snapshot baseline zeros and records squeezed`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('。', 10f)), 1000L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["squeezedGlyphs"])
        assertTrue(LinekernStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset keeps squeezed glyph and success tally`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('。', 10f)), 1000L))
        h.dispatch(LinekernEvent.Reset)
        assertEquals(1, h.stats.squeezedGlyphs)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `event total increments per dispatched event`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('汉', 10f)), 1000L))
        h.dispatch(LinekernEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `empty host snapshot all zero`() {
        val snap = LinekernHost().stats.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertEquals(0, snap["squeezedGlyphs"])
        assertEquals(0, snap["rejectedCount"])
    }

    @Test
    fun `failed stage rejects later kern without recompute`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('x', -1f)), 1000L))
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('汉', 10f)), 1000L))
        assertEquals(KernMark.REJECTED, h.lastMark)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `snapshot exposes stable five keys`() {
        val snap = LinekernHost().stats.snapshot()
        assertEquals(5, snap.size)
        assertTrue(snap.containsKey("clusterBatches"))
        assertTrue(snap.containsKey("successCount"))
    }

    @Test
    fun `mixed batch squeezed glyph tally counts punctuation only`() {
        val h = LinekernHost()
        h.dispatch(LinekernEvent.Kern(listOf(KernGlyph('你', 12f), KernGlyph('，', 8f), KernGlyph('世', 12f)), 1000L))
        assertEquals(1, h.stats.squeezedGlyphs)
    }
}
