package io.legado.app.core.host.hblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态与非法态单测：逐条对照派单判据，断言均为具体整数值——改坏行为即变红。
 */
class HblankHostTest {

    private fun input(
        size: Int = 18,
        width: Int = 1080,
        theme: Int = 0,
        nowMs: Long = 1765123200000L,
    ) = BlankInput(size, width, theme, nowMs)

    @Test
    fun `valid input lands ready with summary echo`() {
        val h = HblankHost()
        val r = h.diagnose(input())
        assertTrue(r is BlankResult.Ready)
        val ready = r as BlankResult.Ready
        assertEquals(18, ready.fontSizePx)
        assertEquals(1080, ready.pageWidthPx)
        assertEquals(0, ready.themeIndex)
        assertEquals(60, ready.charsPerLine)
        assertEquals(HblankHost.KEY_OK, ready.summaryKey)
    }

    @Test
    fun `zero font size lands empty with size invalid keys`() {
        val h = HblankHost()
        val r = h.diagnose(input(size = 0))
        assertTrue(r is BlankResult.Empty)
        assertEquals(HblankHost.KEY_SIZE_INVALID, h.reasonOf(r))
        assertEquals(HblankHost.SUG_SET_SIZE, h.suggestionOf(r))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `zero page width lands empty with width invalid keys`() {
        val h = HblankHost()
        val r = h.diagnose(input(width = 0))
        assertTrue(r is BlankResult.Empty)
        assertEquals(HblankHost.KEY_WIDTH_INVALID, h.reasonOf(r))
        assertEquals(HblankHost.SUG_SET_WIDTH, h.suggestionOf(r))
    }

    @Test
    fun `theme below zero lands empty with out of range keys`() {
        val h = HblankHost()
        val r = h.diagnose(input(theme = -1))
        assertTrue(r is BlankResult.Empty)
        assertEquals(HblankHost.KEY_THEME_OUT_OF_RANGE, h.reasonOf(r))
        assertEquals(HblankHost.SUG_PICK_THEME, h.suggestionOf(r))
    }

    @Test
    fun `theme above three lands empty with out of range keys`() {
        val h = HblankHost()
        val r = h.diagnose(input(theme = 4))
        assertTrue(r is BlankResult.Empty)
        assertEquals(HblankHost.KEY_THEME_OUT_OF_RANGE, h.reasonOf(r))
    }

    @Test
    fun `negative font size enters failed with code one`() {
        val h = HblankHost()
        val r = h.diagnose(input(size = -1))
        assertTrue(r is BlankResult.Failed)
        assertEquals(HblankHost.CODE_NEGATIVE, h.codeOf(r))
        assertEquals(HblankHost.KEY_NEGATIVE, h.reasonOf(r))
    }

    @Test
    fun `negative page width enters failed`() {
        val h = HblankHost()
        val r = h.diagnose(input(width = -20))
        assertTrue(r is BlankResult.Failed)
        assertEquals(1, h.codeOf(r))
    }

    @Test
    fun `negative now ms enters failed with code two`() {
        val h = HblankHost()
        val r = h.diagnose(input(nowMs = -1L))
        assertTrue(r is BlankResult.Failed)
        assertEquals(HblankHost.CODE_NEGATIVE_MS, h.codeOf(r))
    }

    @Test
    fun `chars below eighteen degrades with narrow keys`() {
        val h = HblankHost()
        val r = h.diagnose(input(size = 63, width = 1080))
        assertTrue(r is BlankResult.Degraded)
        val d = r as BlankResult.Degraded
        assertEquals(17, d.charsPerLine)
        assertEquals(HblankHost.KEY_NARROW, d.reasonKey)
        assertEquals(HblankHost.SUG_SHRINK, h.suggestionOf(r))
    }

    @Test
    fun `chars per line truncates integer division`() {
        val h = HblankHost()
        val ready = h.diagnose(input(width = 1000)) as BlankResult.Ready
        assertEquals(55, ready.charsPerLine)
    }

    @Test
    fun `three empty states carry distinct reason keys`() {
        val h = HblankHost()
        val sizeInvalid = h.reasonOf(h.diagnose(input(size = 0)))
        val widthInvalid = h.reasonOf(h.diagnose(input(width = 0)))
        val themeOut = h.reasonOf(h.diagnose(input(theme = 7)))
        assertEquals(sizeInvalid, HblankHost.KEY_SIZE_INVALID)
        assertEquals(widthInvalid, HblankHost.KEY_WIDTH_INVALID)
        assertEquals(themeOut, HblankHost.KEY_THEME_OUT_OF_RANGE)
        assertTrue(sizeInvalid != widthInvalid)
        assertTrue(widthInvalid != themeOut)
    }

    @Test
    fun `snapshot ms echoes input timestamp without clock`() {
        val h = HblankHost()
        val r = h.diagnose(input())
        assertEquals(1765123200000L, h.snapshotMs(r))
    }

    @Test
    fun `stats of counts narrow and merge sums buckets`() {
        val h = HblankHost()
        val ready = h.diagnose(input())
        val narrow = h.diagnose(input(size = 63, width = 1080))
        val empty = h.diagnose(input(size = 0))
        val merged = HblankStats.merge(HblankStats.of(ready), HblankStats.of(narrow))
        val all = HblankStats.merge(merged, HblankStats.of(empty))
        assertEquals(1, all.readyCount)
        assertEquals(1, all.degradedCount)
        assertEquals(1, all.emptyCount)
        assertEquals(1, all.narrowCount)
        assertEquals(3, all.total)
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        val snap = HblankStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
        assertEquals(0, HblankStats.Empty.total)
    }

    @Test
    fun `state of matches sealed variant`() {
        val h = HblankHost()
        val ready = h.diagnose(input())
        val failed = h.diagnose(input(size = -3))
        assertEquals(HblankStats.STATE_READY, HblankStats.stateOf(ready))
        assertEquals(HblankStats.STATE_FAILED, HblankStats.stateOf(failed))
    }

    @Test
    fun `suggestion of ready carries none key`() {
        val h = HblankHost()
        val r = h.diagnose(input())
        assertEquals(HblankHost.SUG_NONE, h.suggestionOf(r))
        assertFalse(h.hasAction(r))
    }

    @Test
    fun `ready accepts all four legal theme indexes`() {
        val h = HblankHost()
        for (theme in 0..3) {
            val r = h.diagnose(input(theme = theme))
            assertTrue(r is BlankResult.Ready)
            assertEquals(theme, (r as BlankResult.Ready).themeIndex)
        }
    }

    // 边界 · 每行字数恰 18 落 Ready，少一字即偏挤 Degraded。
    @Test
    fun `chars eighteen ready and seventeen degrades`() {
        val h = HblankHost()
        val ready = h.diagnose(input(size = 60, width = 1080))
        assertTrue(ready is BlankResult.Ready)
        assertEquals(18, (ready as BlankResult.Ready).charsPerLine)
        val narrow = h.diagnose(input(size = 61, width = 1080))
        assertTrue(narrow is BlankResult.Degraded)
        assertEquals(17, (narrow as BlankResult.Degraded).charsPerLine)
    }

    // 对账 · 失败桶独立计数，合并后四态总数守恒。
    @Test
    fun `failed bucket counted separately and merged total`() {
        val h = HblankHost()
        val ready = h.diagnose(input())
        val failed = h.diagnose(input(size = -3))
        val merged = HblankStats.merge(HblankStats.of(ready), HblankStats.of(failed))
        assertEquals(1, merged.readyCount)
        assertEquals(1, merged.failedCount)
        assertEquals(0, merged.narrowCount)
        assertEquals(2, merged.total)
    }
}
