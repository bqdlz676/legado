package io.legado.app.core.host.coverfit

import io.legado.app.core.host.coverfit.CoverfitEvent
import io.legado.app.core.host.coverfit.CoverfitHost
import io.legado.app.core.host.coverfit.CoverfitStage
import io.legado.app.core.host.coverfit.CropQuery
import io.legado.app.core.host.coverfit.FitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书封裁切单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CoverfitHostTest {

    private fun fit(
        host: CoverfitHost,
        srcW: Int,
        srcH: Int,
        boxW: Int,
        boxH: Int,
        mode: FitMode,
        nowMs: Long = 0L,
    ) {
        host.dispatch(CoverfitEvent.Fit(CropQuery(srcW, srcH, boxW, boxH, mode, nowMs)))
    }

    @Test
    fun `cover square keeps whole source without crop`() {
        val h = CoverfitHost()
        fit(h, 200, 200, 100, 100, FitMode.Cover)
        assertEquals(CoverfitStage.Ready, h.stage)
        assertEquals(0, h.state.result?.rect?.x)
        assertEquals(0, h.state.result?.rect?.y)
        assertEquals(200, h.state.result?.rect?.w)
        assertEquals(200, h.state.result?.rect?.h)
        assertEquals(500, h.state.result?.scalePerMille)
        assertFalse(h.state.result?.upscaled ?: true)
    }

    @Test
    fun `cover wide source crops centered width`() {
        val h = CoverfitHost()
        fit(h, 300, 200, 100, 100, FitMode.Cover)
        val rect = h.state.result?.rect
        assertEquals(50, rect?.x)
        assertEquals(0, rect?.y)
        assertEquals(200, rect?.w)
        assertEquals(200, rect?.h)
        assertEquals(500, h.state.result?.scalePerMille)
    }

    @Test
    fun `cover tall source crops centered height`() {
        val h = CoverfitHost()
        fit(h, 200, 300, 100, 100, FitMode.Cover)
        val rect = h.state.result?.rect
        assertEquals(0, rect?.x)
        assertEquals(50, rect?.y)
        assertEquals(200, rect?.w)
        assertEquals(200, rect?.h)
        assertEquals(500, h.state.result?.scalePerMille)
    }

    @Test
    fun `contain keeps whole source and takes smaller ratio`() {
        val h = CoverfitHost()
        fit(h, 300, 300, 200, 200, FitMode.Contain)
        val rect = h.state.result?.rect
        assertEquals(0, rect?.x)
        assertEquals(0, rect?.y)
        assertEquals(300, rect?.w)
        assertEquals(300, rect?.h)
        assertEquals(666, h.state.result?.scalePerMille)
        assertFalse(h.state.result?.upscaled ?: true)
    }

    @Test
    fun `contain upscale marks degraded`() {
        val h = CoverfitHost()
        fit(h, 100, 100, 300, 300, FitMode.Contain)
        assertEquals(CoverfitStage.Degraded, h.stage)
        assertEquals(3000, h.state.result?.scalePerMille)
        assertTrue(h.state.result?.upscaled ?: false)
    }

    @Test
    fun `zero source width enters failed`() {
        val h = CoverfitHost()
        fit(h, 0, 200, 100, 100, FitMode.Cover)
        assertEquals(CoverfitStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative box height enters failed`() {
        val h = CoverfitHost()
        fit(h, 200, 200, 100, -5, FitMode.Cover)
        assertEquals(CoverfitStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `oversized side enters failed`() {
        val h = CoverfitHost()
        fit(h, 200000, 200, 100, 100, FitMode.Cover)
        assertEquals(CoverfitStage.Failed, h.stage)
    }

    @Test
    fun `near max sides do not overflow aspect comparison`() {
        val h = CoverfitHost()
        fit(h, 100000, 60000, 1000, 600, FitMode.Cover)
        assertEquals(CoverfitStage.Ready, h.stage)
        val rect = h.state.result?.rect
        assertTrue(rect != null && rect.w > 0 && rect.h > 0)
        assertEquals(100000, rect?.w)
        assertEquals(60000, rect?.h)
    }

    @Test
    fun `one pixel boundary is valid`() {
        val h = CoverfitHost()
        fit(h, 1, 1, 1, 1, FitMode.Cover)
        assertEquals(CoverfitStage.Ready, h.stage)
        assertEquals(1, h.state.result?.rect?.w)
        assertEquals(1, h.state.result?.rect?.h)
        assertEquals(1000, h.state.result?.scalePerMille)
    }

    @Test
    fun `initial state empty and reset returns empty`() {
        val h = CoverfitHost()
        assertEquals(CoverfitStage.Empty, h.stage)
        fit(h, 200, 200, 100, 100, FitMode.Cover)
        h.dispatch(CoverfitEvent.Reset)
        assertEquals(CoverfitStage.Empty, h.stage)
        assertEquals(null, h.state.result)
    }

    @Test
    fun `cover and contain counts recorded`() {
        val h = CoverfitHost()
        fit(h, 200, 200, 100, 100, FitMode.Cover)
        fit(h, 200, 200, 100, 100, FitMode.Contain)
        assertEquals(1, h.stats.coverCount)
        assertEquals(1, h.stats.containCount)
    }

    @Test
    fun `upscale count recorded`() {
        val h = CoverfitHost()
        fit(h, 100, 100, 300, 300, FitMode.Contain)
        assertEquals(1, h.stats.upscaleCount)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = CoverfitHost()
        fit(h, 200, 200, 100, 100, FitMode.Cover)
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(0, snap["failedCount"])
        assertEquals(0, snap["upscaleCount"])
    }

    @Test
    fun `second query overwrites prior conclusion`() {
        val h = CoverfitHost()
        fit(h, 200, 200, 100, 100, FitMode.Cover)
        fit(h, 1, -1, 100, 100, FitMode.Cover)
        assertEquals(CoverfitStage.Failed, h.stage)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `degraded flag stays after subsequent ready query`() {
        val h = CoverfitHost()
        fit(h, 100, 100, 300, 300, FitMode.Contain)
        fit(h, 300, 300, 200, 200, FitMode.Contain)
        assertEquals(CoverfitStage.Degraded, h.stage)
        assertEquals(1, h.stats.upscaleCount)
    }
}
