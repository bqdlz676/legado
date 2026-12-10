package io.legado.app.core.host.deckleblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankHostTest {

    private val host = BlankHost()

    @Test
    fun pageHeightZeroIsIllegalEmpty() {
        val state = host.classify(depth = 60, pageHeight = 0, roughness = 300, nowMs = 1L)
        assertTrue(state is BlankState.Empty)
        val profile = (state as BlankState.Empty).profile
        assertEquals(BlankKind.PAGE_HEIGHT_ILLEGAL, profile.kind)
        assertEquals("deckle.blank.pageHeight", profile.copyKey)
    }

    @Test
    fun pageHeightNegativeIsIllegalEmpty() {
        val state = host.classify(depth = 60, pageHeight = -5, roughness = 300, nowMs = 1L)
        assertTrue(state is BlankState.Empty)
        assertEquals(BlankKind.PAGE_HEIGHT_ILLEGAL, (state as BlankState.Empty).profile.kind)
    }

    @Test
    fun depthZeroIsDepthEmpty() {
        val state = host.classify(depth = 0, pageHeight = 960, roughness = 300, nowMs = 1L)
        assertTrue(state is BlankState.Empty)
        val profile = (state as BlankState.Empty).profile
        assertEquals(BlankKind.DEPTH_ZERO, profile.kind)
        assertEquals("deckle.blank.depth", profile.copyKey)
    }

    @Test
    fun roughnessZeroIsRoughnessEmpty() {
        val state = host.classify(depth = 60, pageHeight = 960, roughness = 0, nowMs = 1L)
        assertTrue(state is BlankState.Empty)
        val profile = (state as BlankState.Empty).profile
        assertEquals(BlankKind.ROUGHNESS_ZERO, profile.kind)
        assertEquals("deckle.blank.roughness", profile.copyKey)
    }

    @Test
    fun normalInputIsReady() {
        val state = host.classify(depth = 60, pageHeight = 960, roughness = 300, nowMs = 1L)
        assertTrue(state is BlankState.Ready)
        val profile = (state as BlankState.Ready).profile
        assertEquals(BlankKind.NORMAL, profile.kind)
        assertEquals("deckle.normal", profile.copyKey)
        assertEquals("书口毛边参数齐备", profile.suggestion)
    }

    @Test
    fun failedWhenDepthNegative() {
        val state = host.classify(depth = -2, pageHeight = 960, roughness = 300, nowMs = 1L)
        assertTrue(state is BlankState.Failed)
        assertEquals("negative input", (state as BlankState.Failed).reason)
    }

    @Test
    fun failedWhenRoughnessNegative() {
        val state = host.classify(depth = 60, pageHeight = 960, roughness = -2, nowMs = 1L)
        assertTrue(state is BlankState.Failed)
    }

    @Test
    fun depthSuggestionText() {
        val state = host.classify(depth = 0, pageHeight = 960, roughness = 300, nowMs = 1L)
        val profile = (state as BlankState.Empty).profile
        assertEquals("毛边深度为零，纸面与书口齐平", profile.suggestion)
    }

    @Test
    fun roughnessSuggestionText() {
        val state = host.classify(depth = 60, pageHeight = 960, roughness = 0, nowMs = 1L)
        val profile = (state as BlankState.Empty).profile
        assertEquals("粗糙度为零，表面平整不起毛", profile.suggestion)
    }

    @Test
    fun pageHeightSuggestionText() {
        val state = host.classify(depth = 60, pageHeight = 0, roughness = 300, nowMs = 1L)
        val profile = (state as BlankState.Empty).profile
        assertEquals("请输入大于零的页高后再生成毛边", profile.suggestion)
    }

    @Test
    fun illegalPageHeightWinsOverOtherEmptyKinds() {
        val state = host.classify(depth = 0, pageHeight = 0, roughness = 0, nowMs = 1L)
        assertTrue(state is BlankState.Empty)
        assertEquals(BlankKind.PAGE_HEIGHT_ILLEGAL, (state as BlankState.Empty).profile.kind)
    }

    @Test
    fun degradedWhenDepthExceedsPageHeight() {
        val state = host.classify(depth = 2000, pageHeight = 960, roughness = 300, nowMs = 1L)
        assertTrue(state is BlankState.Degraded)
        assertEquals("depth>pageHeight", (state as BlankState.Degraded).reason)
    }

    @Test
    fun nowMsPassedThrough() {
        val state = host.classify(depth = 60, pageHeight = 960, roughness = 300, nowMs = 1735000000000L)
        assertEquals(1735000000000L, (state as BlankState.Ready).profile.atMs)
    }

    @Test
    fun statsRecordStateCounts() {
        val stats = BlankStats()
        stats.record(host.classify(60, 960, 300, 1L))
        stats.record(host.classify(2000, 960, 300, 1L))
        stats.record(host.classify(0, 960, 300, 1L))
        stats.record(host.classify(-2, 960, 300, 1L))
        assertEquals(1, stats.readyCount())
        assertEquals(1, stats.degradedCount())
        assertEquals(1, stats.emptyCount())
        assertEquals(1, stats.failedCount())
    }

    @Test
    fun statsBreakDownEmptyKinds() {
        val stats = BlankStats()
        stats.record(host.classify(0, 960, 300, 1L))
        stats.record(host.classify(60, 0, 300, 1L))
        stats.record(host.classify(60, 960, 0, 1L))
        assertEquals(1, stats.depthZeroCount())
        assertEquals(1, stats.pageIllegalCount())
        assertEquals(1, stats.roughnessZeroCount())
        assertEquals(3, stats.emptyKindTotal())
    }

    @Test
    fun statsFreshCountsAreZero() {
        val stats = BlankStats()
        assertEquals(0, stats.readyCount())
        assertEquals(0, stats.emptyCount())
        assertEquals(0, stats.failedCount())
        assertEquals(0, stats.emptyKindTotal())
    }

    @Test
    fun snapshotCarriesAllCounters() {
        val stats = BlankStats()
        stats.record(host.classify(0, 960, 300, 1L))
        val snapshot = stats.snapshot()
        assertEquals(1, snapshot.empty)
        assertEquals(1, snapshot.depthZero)
        assertEquals(0, snapshot.pageIllegal)
        assertEquals(0, snapshot.roughnessZero)
    }

    // 对账 · 深度恰等于页高不降级，仍落常态。
    @Test
    fun `depthEqualPageHeight stays ready`() {
        val state = host.classify(depth = 960, pageHeight = 960, roughness = 300, nowMs = 1L)
        assertTrue(state is BlankState.Ready)
        assertEquals(BlankKind.NORMAL, (state as BlankState.Ready).profile.kind)
    }

    // 对账 · 降级件时间戳回传入参，降级计数进快照。
    @Test
    fun `degraded profile time passes and stats degraded count`() {
        val stats = BlankStats()
        val state = host.classify(2000, 960, 300, 7L)
        assertTrue(state is BlankState.Degraded)
        assertEquals(7L, (state as BlankState.Degraded).profile.atMs)
        stats.record(state)
        assertEquals(1, stats.degradedCount())
        assertEquals(1, stats.snapshot().degraded)
    }
}
