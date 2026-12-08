package io.legado.app.core.host.readingpalaestra

import io.legado.app.core.host.readingpalaestra.ReadingpalaestraEvent
import io.legado.app.core.host.readingpalaestra.ReadingpalaestraHost
import io.legado.app.core.host.readingpalaestra.ReadingpalaestraMark
import io.legado.app.core.host.readingpalaestra.ReadingpalaestraStage
import io.legado.app.core.host.readingpalaestra.ReadingpalaestraStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读练身院状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingpalaestraHostTest {

    @Test
    fun `fresh host starts empty with zero tension and no sunbake`() {
        val h = ReadingpalaestraHost()
        assertEquals(ReadingpalaestraStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertFalse(h.state.sunbaked)
    }

    @Test
    fun `set track seeds condition and lands ready`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        assertEquals(ReadingpalaestraStage.Ready, h.stage)
        assertEquals(200, h.state.spec.trackLengthM)
    }

    @Test
    fun `mid track five tiers computes half tension without sunbake`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(5))
        // 200/400×0.5 + 5/10×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.tension, 1e-4f)
        assertFalse(h.state.sunbaked)
        assertEquals(ReadingpalaestraStage.Ready, h.stage)
    }

    @Test
    fun `track below sixty clamps to sixty and counts clamped`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(30))
        assertEquals(60, h.state.spec.trackLengthM)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpalaestraMark.CLAMPED, h.lastMark)
        assertEquals(ReadingpalaestraStage.Degraded, h.stage)
    }

    @Test
    fun `track above four hundred clamps to four hundred`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(500))
        assertEquals(400, h.state.spec.trackLengthM)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tiers below one clamps to one`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(0))
        assertEquals(1, h.state.spec.terraceTiers)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadingpalaestraMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tiers above ten clamps to ten`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(14))
        assertEquals(10, h.state.spec.terraceTiers)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tiers above six turn sunbaked and count sunbaked`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(7))
        assertTrue(h.state.sunbaked)
        assertEquals(1, h.stats.sunbakedCount)
        assertEquals(ReadingpalaestraMark.SUNBAKED, h.lastMark)
        assertEquals(ReadingpalaestraStage.Degraded, h.stage)
    }

    @Test
    fun `tiers exactly six do not sunbake but above do`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(6))
        assertFalse(h.state.sunbaked)
        h.dispatch(ReadingpalaestraEvent.SetTerraces(7))
        assertTrue(h.state.sunbaked)
        assertEquals(1, h.stats.sunbakedCount)
    }

    @Test
    fun `short track one tier yields seventeen point five percent tension`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(100))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(1))
        // 100/400×0.5 + 1/10×0.5 = 0.125 + 0.05 = 0.175。
        assertEquals(0.175f, h.state.tension, 1e-4f)
    }

    @Test
    fun `repeating same track and tiers is idempotent`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(5))
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(5))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingpalaestraMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.tension, 1e-4f)
    }

    @Test
    fun `terraces before track is rejected and stays empty`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTerraces(5))
        assertEquals(ReadingpalaestraStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingpalaestraMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(5))
        h.dispatch(ReadingpalaestraEvent.Reset)
        assertEquals(ReadingpalaestraStage.Empty, h.stage)
        assertEquals(0f, h.state.tension, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(30))
        h.dispatch(ReadingpalaestraEvent.SetTrack(30))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingpalaestraStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `full track full tiers yields full tension and sunbake`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(400))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(10))
        assertEquals(1f, h.state.tension, 1e-4f)
        assertTrue(h.state.sunbaked)
    }

    // 主路径：设跑道 + 设层数两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(5))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设满跑道 400、层数未设时私有 tier 仍取初值 0（不按下限 1 回填），
    // 张力 = 400/400×0.5 + 0/10×0.5 = 0.5；层数 0 未达曝晒阈值 6，故不曝晒。
    @Test
    fun `track only blends minimum tier part`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(400))
        assertEquals(0.5f, h.state.tension, 1e-4f)
        assertFalse(h.state.sunbaked)
    }

    @Test
    fun `later track event keeps sunbaked count without double count`() {
        val h = ReadingpalaestraHost()
        h.dispatch(ReadingpalaestraEvent.SetTrack(200))
        h.dispatch(ReadingpalaestraEvent.SetTerraces(7))
        assertTrue(h.state.sunbaked)
        h.dispatch(ReadingpalaestraEvent.SetTrack(300))
        assertTrue(h.state.sunbaked)
        assertEquals(1, h.stats.sunbakedCount)
    }
}
