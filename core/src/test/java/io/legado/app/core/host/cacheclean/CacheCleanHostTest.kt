package io.legado.app.core.host.cacheclean

import io.legado.app.core.host.cacheclean.CacheCleanEvent
import io.legado.app.core.host.cacheclean.CacheCleanHost
import io.legado.app.core.host.cacheclean.CacheItem
import io.legado.app.core.host.cacheclean.CleanMark
import io.legado.app.core.host.cacheclean.CleanPhase
import io.legado.app.core.host.cacheclean.CleanStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缓存清理状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CacheCleanHostTest {

    private fun host() = CacheCleanHost()

    private fun item(category: String, bytes: Long, `protected`: Boolean = false) =
        CacheItem(category, bytes, `protected`)

    @Test
    fun `initial phase is idle empty with zero freed`() {
        val h = host()
        assertEquals(CleanPhase.IDLE, h.state.phase)
        assertEquals(CleanStage.Empty, h.stage)
        assertEquals(0L, h.state.freedBytes)
        assertEquals(0f, h.state.progress, 0f)
    }

    @Test
    fun `scan result lands in scanning with items kept`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1024L))))
        assertEquals(CleanPhase.SCANNING, h.state.phase)
        assertEquals(1, h.state.items.size)
        assertEquals(CleanStage.Ready, h.stage)
    }

    @Test
    fun `start clean on selected non protected items enters cleaning`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1024L), item("cache", 512L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        assertEquals(CleanPhase.CLEANING, h.state.phase)
        assertEquals(0L, h.state.freedBytes)
        assertEquals(0f, h.state.progress, 0f)
    }

    @Test
    fun `cleaned bytes accumulate and progress tracks target`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(400L))
        assertEquals(400L, h.state.freedBytes)
        assertEquals(0.4f, h.state.progress, 1e-6f)
        assertEquals(CleanPhase.CLEANING, h.state.phase)
    }

    @Test
    fun `over target freed bytes are clamped and phase done`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(1200L))
        assertEquals(1000L, h.state.freedBytes)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CleanPhase.DONE, h.state.phase)
        assertEquals(1f, h.state.progress, 1e-6f)
        assertEquals(CleanStage.Degraded, h.stage)
    }

    @Test
    fun `protected selected item is skipped and not counted in target`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("db", 800L, `protected` = true), item("image", 200L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("db", "image")))
        assertEquals(1, h.stats.skippedProtectedCount)
        assertEquals(CleanPhase.CLEANING, h.state.phase)
        h.dispatch(CacheCleanEvent.ItemCleaned(200L))
        assertEquals(200L, h.state.freedBytes)
        assertEquals(CleanStage.Degraded, h.stage)
    }

    @Test
    fun `empty cleanable target finishes directly with full progress`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("db", 800L, `protected` = true))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("db")))
        assertEquals(CleanPhase.DONE, h.state.phase)
        assertEquals(1f, h.state.progress, 0f)
        assertEquals(0L, h.state.freedBytes)
        assertEquals(1, h.stats.emptyCleanCount)
        assertEquals(CleanMark.EMPTY_CLEAN, h.lastMark)
    }

    @Test
    fun `start clean before scan result is rejected`() {
        val h = host()
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CleanMark.REJECTED, h.lastMark)
        assertEquals(CleanPhase.IDLE, h.state.phase)
    }

    @Test
    fun `cleaned report outside cleaning phase is rejected`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.ItemCleaned(300L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0L, h.state.freedBytes)
    }

    @Test
    fun `fail keeps freed bytes and enters failed stage`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(300L))
        h.dispatch(CacheCleanEvent.Fail("io-error"))
        assertEquals(CleanPhase.FAILED, h.state.phase)
        assertEquals(CleanStage.Failed, h.stage)
        assertEquals(300L, h.state.freedBytes)
        assertEquals("io-error", h.reason)
    }

    @Test
    fun `reset clears items and freed bytes but keeps stats`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(300L))
        h.dispatch(CacheCleanEvent.Reset)
        assertEquals(CleanPhase.IDLE, h.state.phase)
        assertTrue(h.state.items.isEmpty())
        assertEquals(0L, h.state.freedBytes)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `negative cleaned bytes are invalid and do not change state`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(-50L))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(0L, h.state.freedBytes)
        assertEquals(CleanMark.INVALID, h.lastMark)
    }

    @Test
    fun `unselected category is ignored in target`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L), item("cache", 9000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(1000L))
        assertEquals(1000L, h.state.freedBytes)
        assertEquals(CleanPhase.DONE, h.state.phase)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(emptyList()))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["skippedProtectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["emptyCleanCount"])
    }

    @Test
    fun `empty scan result stays empty stage`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(emptyList()))
        assertEquals(CleanPhase.SCANNING, h.state.phase)
        assertEquals(CleanStage.Empty, h.stage)
    }

    @Test
    fun `failed stage rejects later cleaned report`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(300L))
        h.dispatch(CacheCleanEvent.Fail("io-error"))
        h.dispatch(CacheCleanEvent.ItemCleaned(200L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(300L, h.state.freedBytes)
        assertEquals("io-error", h.reason)
        assertEquals(CleanStage.Failed, h.stage)
    }

    @Test
    fun `reset retains accumulated counters`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("image", 1000L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(300L))
        h.dispatch(CacheCleanEvent.Reset)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(0, h.stats.invalidCount)
        assertEquals(0, h.state.freedBytes)
        assertTrue(h.state.items.isEmpty())
    }

    @Test
    fun `mixed snapshot tallies skip and clamp`() {
        val h = host()
        h.dispatch(CacheCleanEvent.ScanResult(listOf(item("db", 800L, `protected` = true), item("image", 200L))))
        h.dispatch(CacheCleanEvent.StartClean(setOf("db", "image")))
        h.dispatch(CacheCleanEvent.ItemCleaned(1200L))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["skippedProtectedCount"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(200L, h.state.freedBytes)
    }
}
