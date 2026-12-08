package io.legado.app.core.host.readingherbarium

import io.legado.app.core.host.readingherbarium.ReadingherbariumEvent
import io.legado.app.core.host.readingherbarium.ReadingherbariumHost
import io.legado.app.core.host.readingherbarium.ReadingherbariumMark
import io.legado.app.core.host.readingherbarium.ReadingherbariumStage
import io.legado.app.core.host.readingherbarium.ReadingherbariumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标本室状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingherbariumHostTest {

    @Test
    fun `fresh host starts empty with zero preservation and no infest`() {
        val h = ReadingherbariumHost()
        assertEquals(ReadingherbariumStage.Empty, h.stage)
        assertEquals(0f, h.state.preservation, 1e-4f)
        assertFalse(h.state.infested)
    }

    @Test
    fun `set books seeds condition and leaves host non empty`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        assertTrue(h.stage != ReadingherbariumStage.Empty)
        assertEquals(100, h.state.spec.specimenBookCount)
    }

    @Test
    fun `full books and dry air land ready without infest`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(200))
        h.dispatch(ReadingherbariumEvent.SetDryness(1f))
        // 200/200×0.3 + 1×0.7 = 0.3 + 0.7 = 1.0，不判虫蛀。
        assertEquals(1f, h.state.preservation, 1e-4f)
        assertFalse(h.state.infested)
        assertEquals(ReadingherbariumStage.Ready, h.stage)
    }

    @Test
    fun `preservation blends books and dryness parts`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.5f))
        // 100/200×0.3 + 0.5×0.7 = 0.15 + 0.35 = 0.5。
        assertEquals(0.5f, h.state.preservation, 1e-4f)
    }

    @Test
    fun `books below one clamps to one and counts clamped`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(-5))
        assertEquals(1, h.state.spec.specimenBookCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingherbariumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingherbariumStage.Degraded, h.stage)
    }

    @Test
    fun `books above two hundred clamps to two hundred`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(260))
        assertEquals(200, h.state.spec.specimenBookCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dryness below zero clamps to zero`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(-0.2f))
        assertEquals(0f, h.state.spec.drynessRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingherbariumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `dryness above one clamps to one`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(1.5f))
        assertEquals(1f, h.state.spec.drynessRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dryness below thirty hundredths is flagged infested`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.2f))
        assertTrue(h.state.infested)
        assertEquals(1, h.stats.infestedCount)
        assertEquals(ReadingherbariumMark.INFESTED, h.lastMark)
        assertEquals(ReadingherbariumStage.Degraded, h.stage)
    }

    @Test
    fun `dryness exactly thirty hundredths does not infest`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.3f))
        assertFalse(h.state.infested)
        assertEquals(0, h.stats.infestedCount)
    }

    @Test
    fun `dryness just below thirty hundredths infests`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.29f))
        assertTrue(h.state.infested)
        assertEquals(1, h.stats.infestedCount)
    }

    @Test
    fun `repeating same books and dryness is idempotent`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.5f))
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingherbariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.preservation, 1e-4f)
    }

    @Test
    fun `dryness before books is rejected and stays empty`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetDryness(0.5f))
        assertEquals(ReadingherbariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingherbariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite dryness enters failed and later events are rejected`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(Float.NaN))
        assertEquals(ReadingherbariumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadingherbariumEvent.SetDryness(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingherbariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite dryness enters failed`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(Float.POSITIVE_INFINITY))
        assertEquals(ReadingherbariumStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.5f))
        h.dispatch(ReadingherbariumEvent.Reset)
        assertEquals(ReadingherbariumStage.Empty, h.stage)
        assertEquals(0f, h.state.preservation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(260))
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        assertEquals(ReadingherbariumStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(260))
        h.dispatch(ReadingherbariumEvent.SetDryness(1f))
        h.dispatch(ReadingherbariumEvent.SetDryness(1f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingherbariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设册数 + 设干湿度两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(100))
        h.dispatch(ReadingherbariumEvent.SetDryness(0.5f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设册数 200、干湿度未设取 0，保存年限 = 200/200×0.3 + 0×0.7 = 0.3。
    @Test
    fun `books only blends zero dryness part`() {
        val h = ReadingherbariumHost()
        h.dispatch(ReadingherbariumEvent.SetBooks(200))
        assertEquals(0.3f, h.state.preservation, 1e-4f)
    }
}
