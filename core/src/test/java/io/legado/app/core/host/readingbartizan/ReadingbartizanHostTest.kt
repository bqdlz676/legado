package io.legado.app.core.host.readingbartizan

import io.legado.app.core.host.readingbartizan.ReadingbartizanEvent
import io.legado.app.core.host.readingbartizan.ReadingbartizanHost
import io.legado.app.core.host.readingbartizan.ReadingbartizanMark
import io.legado.app.core.host.readingbartizan.ReadingbartizanStage
import io.legado.app.core.host.readingbartizan.ReadingbartizanStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读角楼状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingbartizanHostTest {

    @Test
    fun `fresh host starts empty with zero lookout and no precarious`() {
        val h = ReadingbartizanHost()
        assertEquals(ReadingbartizanStage.Empty, h.stage)
        assertEquals(0f, h.state.lookout, 1e-4f)
        assertFalse(h.state.precarious)
    }

    @Test
    fun `set projection seeds condition and leaves host non empty`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(350f))
        assertTrue(h.stage != ReadingbartizanStage.Empty)
        assertEquals(350f, h.state.spec.corbelProjectionDp, 1e-4f)
    }

    @Test
    fun `deep broad bartizan reaches full lookout without precarious`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(700f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(8))
        // 700/700×0.5 + 8/8×0.5 = 0.5 + 0.5 = 1.0，望孔 8 不判孤悬。
        assertEquals(1f, h.state.lookout, 1e-4f)
        assertFalse(h.state.precarious)
        assertEquals(ReadingbartizanStage.Ready, h.stage)
    }

    @Test
    fun `overhanging narrow bartizan yields lookout and precarious`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(650f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(1))
        // 650/700×0.5 + 1/8×0.5 = 0.4642857 + 0.0625 = 0.5267857；悬挑 > 600 且望孔 < 2 判孤悬。
        assertEquals(0.5267857f, h.state.lookout, 1e-4f)
        assertTrue(h.state.precarious)
        assertEquals(1, h.stats.precariousCount)
        assertEquals(ReadingbartizanMark.PRECARIOUS, h.lastMark)
        assertEquals(ReadingbartizanStage.Degraded, h.stage)
    }

    @Test
    fun `medium bartizan lands at half lookout`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(350f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(4))
        // 350/700×0.5 + 4/8×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.lookout, 1e-4f)
        assertFalse(h.state.precarious)
    }

    @Test
    fun `projection at six hundred stays safe while six hundred one overhangs`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(600f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(1))
        assertFalse(h.state.precarious)
        h.dispatch(ReadingbartizanEvent.SetProjection(601f))
        assertTrue(h.state.precarious)
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(2))
        assertFalse(h.state.precarious)
    }

    @Test
    fun `projection below one hundred clamps to one hundred and counts clamped`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(50f))
        assertEquals(100f, h.state.spec.corbelProjectionDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbartizanMark.CLAMPED, h.lastMark)
        assertEquals(ReadingbartizanStage.Degraded, h.stage)
    }

    @Test
    fun `projection above seven hundred clamps to seven hundred`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(800f))
        assertEquals(700f, h.state.spec.corbelProjectionDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `embrasures below zero clamp to zero`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(350f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(-1))
        assertEquals(0, h.state.spec.embrasureCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingbartizanMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `embrasures above eight clamp to eight`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(350f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(9))
        assertEquals(8, h.state.spec.embrasureCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same projection and embrasures is idempotent`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(350f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(4))
        h.dispatch(ReadingbartizanEvent.SetProjection(350f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingbartizanMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.lookout, 1e-4f)
    }

    @Test
    fun `embrasures before projection is rejected and stays empty`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(4))
        assertEquals(ReadingbartizanStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbartizanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite projection enters failed and later events are rejected`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(Float.NaN))
        assertEquals(ReadingbartizanStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(4))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingbartizanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(700f))
        h.dispatch(ReadingbartizanEvent.SetEmbrasures(8))
        h.dispatch(ReadingbartizanEvent.Reset)
        assertEquals(ReadingbartizanStage.Empty, h.stage)
        assertEquals(0f, h.state.lookout, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded stays sticky until reset after a clamp`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(800f))
        h.dispatch(ReadingbartizanEvent.SetProjection(350f))
        assertEquals(ReadingbartizanStage.Degraded, h.stage)
        h.dispatch(ReadingbartizanEvent.Reset)
        assertEquals(ReadingbartizanStage.Empty, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingbartizanHost()
        h.dispatch(ReadingbartizanEvent.SetProjection(50f))
        h.dispatch(ReadingbartizanEvent.SetProjection(50f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingbartizanStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
