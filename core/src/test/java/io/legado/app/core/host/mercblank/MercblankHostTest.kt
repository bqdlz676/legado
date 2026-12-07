package io.legado.app.core.host.mercblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态与非法态诊断契约：缩放档越界 / 纬度超界 / 像素为负三类文案键与建议，
 * 连同未载入 Empty、高纬 Degraded、正常 Ready 逐项断言。
 */
class MercblankHostTest {

    private val host = MercblankHost()
    private val stamp = 1733548800000L

    @Test
    fun invalidZoomNegativeFails() {
        val r = host.diagnose(MercblankInput(-1, 0L, 0L, 0L, stamp))
        assertTrue(r is MercblankResult.Failed)
        assertEquals(1, (r as MercblankResult.Failed).code)
        assertEquals("merc.blank.zoom_out_of_range", r.reasonKeyOf())
    }

    @Test
    fun invalidZoomOver20Fails() {
        val r = host.diagnose(MercblankInput(21, 0L, 0L, 0L, stamp))
        assertTrue(r is MercblankResult.Failed)
        assertEquals(1, (r as MercblankResult.Failed).code)
        assertEquals("merc.blank.sug_pick_zoom", r.suggestionKeyOf())
    }

    @Test
    fun invalidLatNorthFails() {
        val r = host.diagnose(MercblankInput(3, 85_000_001L, 0L, 0L, stamp))
        assertTrue(r is MercblankResult.Failed)
        assertEquals(2, (r as MercblankResult.Failed).code)
        assertEquals("merc.blank.lat_out_of_range", r.reasonKeyOf())
    }

    @Test
    fun invalidLatSouthFails() {
        val r = host.diagnose(MercblankInput(3, -85_000_001L, 0L, 0L, stamp))
        assertTrue(r is MercblankResult.Failed)
        assertEquals(2, (r as MercblankResult.Failed).code)
        assertEquals("merc.blank.sug_check_lat", r.suggestionKeyOf())
    }

    @Test
    fun invalidPixelXFails() {
        val r = host.diagnose(MercblankInput(3, 0L, -1L, 0L, stamp))
        assertTrue(r is MercblankResult.Failed)
        assertEquals(3, (r as MercblankResult.Failed).code)
        assertEquals("merc.blank.pixel_negative", r.reasonKeyOf())
    }

    @Test
    fun invalidPixelYFails() {
        val r = host.diagnose(MercblankInput(3, 0L, 0L, -1L, stamp))
        assertTrue(r is MercblankResult.Failed)
        assertEquals(3, (r as MercblankResult.Failed).code)
        assertEquals("merc.blank.sug_check_pixel", r.suggestionKeyOf())
    }

    @Test
    fun allZeroIsEmptyNotLoaded() {
        val r = host.diagnose(MercblankInput(0, 0L, 0L, 0L, stamp))
        assertTrue(r is MercblankResult.Empty)
        val empty = r as MercblankResult.Empty
        assertEquals("merc.blank.not_loaded", empty.reasonKey)
        assertEquals("merc.blank.sug_load_map", empty.suggestionKey)
    }

    @Test
    fun highLatitudeDegrades() {
        val r = host.diagnose(MercblankInput(3, 80_000_000L, 300L, 700L, stamp))
        assertTrue(r is MercblankResult.Degraded)
        val degraded = r as MercblankResult.Degraded
        assertEquals("merc.blank.high_latitude", degraded.reasonKey)
        assertEquals("merc.blank.sug_zoom_out", degraded.suggestionKey)
    }

    @Test
    fun validInputAssemblesReady() {
        val r = host.diagnose(MercblankInput(3, 45_000_000L, 300L, 700L, stamp))
        assertTrue(r is MercblankResult.Ready)
        val ready = r as MercblankResult.Ready
        assertEquals("merc.blank.ok_title", ready.titleKey)
        assertEquals("merc.blank.ok_body", ready.bodyKey)
        assertEquals("merc.blank.sug_none", ready.suggestionKey)
    }

    @Test
    fun readyCarriesNoActionButEmptyDoes() {
        val ready = host.diagnose(MercblankInput(3, 45_000_000L, 300L, 700L, stamp))
        val empty = host.diagnose(MercblankInput(0, 0L, 0L, 0L, stamp))
        assertTrue(host.hasAction(ready).not())
        assertTrue(host.hasAction(empty))
    }

    @Test
    fun nowMsEchoedBackThroughDiagnosis() {
        val r = host.diagnose(MercblankInput(3, 45_000_000L, 300L, 700L, stamp))
        assertEquals(stamp, host.snapshotMs(r))
        assertEquals(stamp, (r as MercblankResult.Ready).nowMs)
    }

    @Test
    fun reasonOfPicksStateKey() {
        val ready = host.diagnose(MercblankInput(3, 45_000_000L, 300L, 700L, stamp))
        val failed = host.diagnose(MercblankInput(3, 85_000_001L, 0L, 0L, stamp))
        assertEquals("merc.blank.ok_title", host.reasonOf(ready))
        assertEquals("merc.blank.lat_out_of_range", host.reasonOf(failed))
    }

    @Test
    fun suggestionOfPicksStateSuggestion() {
        val ready = host.diagnose(MercblankInput(3, 45_000_000L, 300L, 700L, stamp))
        val empty = host.diagnose(MercblankInput(0, 0L, 0L, 0L, stamp))
        assertEquals("merc.blank.sug_none", host.suggestionOf(ready))
        assertEquals("merc.blank.sug_load_map", host.suggestionOf(empty))
    }

    @Test
    fun statsOfMapsReadyAndFailed() {
        val ready = host.diagnose(MercblankInput(3, 45_000_000L, 300L, 700L, stamp))
        val failed = host.diagnose(MercblankInput(-1, 0L, 0L, 0L, stamp))
        assertEquals(1, MercblankStats.of(ready).readyCount)
        assertEquals(1, MercblankStats.of(failed).failedCount)
        assertEquals("Ready", MercblankStats.stateOf(ready))
        assertEquals("Failed", MercblankStats.stateOf(failed))
    }

    @Test
    fun statsOfMapsEmptyAndDegraded() {
        val empty = host.diagnose(MercblankInput(0, 0L, 0L, 0L, stamp))
        val degraded = host.diagnose(MercblankInput(3, 80_000_000L, 300L, 700L, stamp))
        assertEquals(1, MercblankStats.of(empty).emptyCount)
        assertEquals(1, MercblankStats.of(degraded).degradedCount)
        assertEquals("Empty", MercblankStats.stateOf(empty))
        assertEquals("Degraded", MercblankStats.stateOf(degraded))
    }

    @Test
    fun zoomFailureTakesPriorityOverLat() {
        val r = host.diagnose(MercblankInput(-1, 99_000_000L, 0L, 0L, stamp))
        val failed = r as MercblankResult.Failed
        assertEquals(1, failed.code)
        assertEquals("merc.blank.zoom_out_of_range", failed.reasonKey)
    }

    @Test
    fun mergeStatsAccumulatesFourStates() {
        val a = MercblankStats(readyCount = 2, failedCount = 1)
        val b = MercblankStats(emptyCount = 3, degradedCount = 1)
        val merged = MercblankStats.merge(a, b)
        assertEquals(2, merged.readyCount)
        assertEquals(1, merged.failedCount)
        assertEquals(3, merged.emptyCount)
        assertEquals(1, merged.degradedCount)
        assertEquals(7, merged.total)
    }

    private fun MercblankResult.reasonKeyOf(): String = when (this) {
        is MercblankResult.Ready -> titleKey
        is MercblankResult.Degraded -> reasonKey
        is MercblankResult.Empty -> reasonKey
        is MercblankResult.Failed -> reasonKey
    }

    private fun MercblankResult.suggestionKeyOf(): String = when (this) {
        is MercblankResult.Ready -> suggestionKey
        is MercblankResult.Degraded -> suggestionKey
        is MercblankResult.Empty -> suggestionKey
        is MercblankResult.Failed -> suggestionKey
    }
}
