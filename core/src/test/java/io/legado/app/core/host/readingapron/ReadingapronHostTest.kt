package io.legado.app.core.host.readingapron

import io.legado.app.core.host.readingapron.ReadingapronEvent
import io.legado.app.core.host.readingapron.ReadingapronHost
import io.legado.app.core.host.readingapron.ReadingapronMark
import io.legado.app.core.host.readingapron.ReadingapronStage
import io.legado.app.core.host.readingapron.ReadingapronStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读围裙台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingapronHostTest {

    @Test
    fun `fresh host starts empty with zero support`() {
        val h = ReadingapronHost()
        assertEquals(ReadingapronStage.Empty, h.stage)
        assertEquals(0f, h.state.support, 0.0001f)
        assertFalse(h.state.stooping)
    }

    @Test
    fun `full depth and height lands ready with full support`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(900f))
        h.dispatch(ReadingapronEvent.SetApron(200f))
        assertEquals(ReadingapronStage.Ready, h.stage)
        assertEquals(1f, h.state.support, 0.0001f)
        assertFalse(h.state.stooping)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `moderate depth and height gives computed support`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        h.dispatch(ReadingapronEvent.SetApron(100f))
        assertEquals(0.6f, h.state.support, 0.0001f)
        assertFalse(h.state.stooping)
    }

    @Test
    fun `depth above nine hundred clamps to max`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(1200f))
        assertEquals(900f, h.state.spec.counterDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingapronStage.Degraded, h.stage)
    }

    @Test
    fun `depth below three hundred clamps to min`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(100f))
        assertEquals(300f, h.state.spec.counterDepthMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height above two hundred clamps to max`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        h.dispatch(ReadingapronEvent.SetApron(250f))
        assertEquals(200f, h.state.spec.apronHeightMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `height below zero clamps to zero`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        h.dispatch(ReadingapronEvent.SetApron(-20f))
        assertEquals(0f, h.state.spec.apronHeightMm, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `shallow counter with zero apron marks stooping`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(300f))
        h.dispatch(ReadingapronEvent.SetApron(0f))
        assertTrue(h.state.stooping)
        assertEquals(1, h.stats.stoopingCount)
        assertEquals(ReadingapronStage.Degraded, h.stage)
        assertEquals(0.2f, h.state.support, 0.0001f)
    }

    @Test
    fun `depth alone does not flag stooping before apron known`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(300f))
        assertFalse(h.state.stooping)
        assertEquals(0, h.stats.stoopingCount)
        assertEquals(ReadingapronStage.Ready, h.stage)
    }

    @Test
    fun `support exactly point three does not stoop`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(450f))
        h.dispatch(ReadingapronEvent.SetApron(0f))
        assertFalse(h.state.stooping)
        assertEquals(0.3f, h.state.support, 0.0001f)
        assertEquals(0, h.stats.stoopingCount)
    }

    @Test
    fun `repeated depth event is idempotent`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        h.dispatch(ReadingapronEvent.SetApron(100f))
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingapronMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated apron event is idempotent`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        h.dispatch(ReadingapronEvent.SetApron(100f))
        val before = h.stats.successCount
        h.dispatch(ReadingapronEvent.SetApron(100f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingapronMark.IDEMPOTENT, h.lastMark)
        // why：幂等早退仍计入 successCount（onSetApron when 之后无条件 +1），第三次处置后 success=before+1。
        assertEquals(before + 1, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        h.dispatch(ReadingapronEvent.SetApron(100f))
        h.dispatch(ReadingapronEvent.Reset)
        assertEquals(ReadingapronStage.Empty, h.stage)
        assertEquals(0f, h.state.support, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(1200f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingapronStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `apron event before depth is rejected`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetApron(100f))
        assertEquals(ReadingapronStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingapronMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth lands failed and rejected`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(Float.NaN))
        assertEquals(ReadingapronStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        assertEquals(ReadingapronStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stooping clears when deepened`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(300f))
        h.dispatch(ReadingapronEvent.SetApron(0f))
        assertTrue(h.state.stooping)
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        assertFalse(h.state.stooping)
        assertEquals(1, h.stats.stoopingCount)
        assertEquals(0.4f, h.state.support, 0.0001f)
        assertEquals(ReadingapronStage.Degraded, h.stage)
    }

    @Test
    fun `non finite apron fails and event total`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(600f))
        h.dispatch(ReadingapronEvent.SetApron(Float.NaN))
        assertEquals(ReadingapronStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(2, h.stats.eventTotal)
        h.dispatch(ReadingapronEvent.SetApron(100f))
        assertEquals(ReadingapronStage.Failed, h.stage)
    }

    @Test
    fun `second depth dispatch does not double count stooping`() {
        val h = ReadingapronHost()
        h.dispatch(ReadingapronEvent.SetDepth(300f))
        h.dispatch(ReadingapronEvent.SetApron(0f))
        assertEquals(1, h.stats.stoopingCount)
        h.dispatch(ReadingapronEvent.SetDepth(200f))
        assertEquals(1, h.stats.stoopingCount)
    }
}
