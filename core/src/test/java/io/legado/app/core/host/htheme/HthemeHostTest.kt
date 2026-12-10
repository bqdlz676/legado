package io.legado.app.core.host.htheme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四主题参数单测：逐条对照派单判据，断言均为具体整数值——改坏行为即变红。
 */
class HthemeHostTest {

    private fun input(
        theme: Int = 0,
        width: Int = 1080,
        height: Int = 1920,
        nowMs: Long = 1765123200000L,
    ) = ThemeInput(theme, width, height, nowMs)

    @Test
    fun `theme zero xuan paper carries light ink levels`() {
        val h = HthemeHost()
        val r = h.evaluate(input(theme = 0))
        assertTrue(r is ThemeResult.Ready)
        val ready = r as ThemeResult.Ready
        assertEquals(0, ready.themeIndex)
        assertEquals(840, ready.bodyLevel)
        assertEquals(190, ready.paperLevel)
        assertEquals(350, ready.lineAlphaPerMille)
        assertFalse(ready.highContrast)
    }

    @Test
    fun `theme one silk carries secondary levels`() {
        val h = HthemeHost()
        val ready = h.evaluate(input(theme = 1)) as ThemeResult.Ready
        assertEquals(770, ready.bodyLevel)
        assertEquals(250, ready.paperLevel)
        assertEquals(400, ready.lineAlphaPerMille)
        assertFalse(ready.highContrast)
    }

    @Test
    fun `theme two indigo carries mid deep levels`() {
        val h = HthemeHost()
        val ready = h.evaluate(input(theme = 2)) as ThemeResult.Ready
        assertEquals(700, ready.bodyLevel)
        assertEquals(360, ready.paperLevel)
        assertEquals(460, ready.lineAlphaPerMille)
        assertFalse(ready.highContrast)
    }

    @Test
    fun `theme three ink night forces high contrast`() {
        val h = HthemeHost()
        val ready = h.evaluate(input(theme = 3)) as ThemeResult.Ready
        assertEquals(170, ready.bodyLevel)
        assertEquals(850, ready.paperLevel)
        assertEquals(260, ready.lineAlphaPerMille)
        assertTrue(ready.highContrast)
    }

    @Test
    fun `index below zero enters failed without clamping`() {
        val h = HthemeHost()
        val r = h.evaluate(input(theme = -1))
        assertTrue(r is ThemeResult.Failed)
        assertEquals(HthemeHost.CODE_ILLEGAL_THEME, h.codeOf(r))
        assertEquals(HthemeHost.KEY_THEME_OUT_OF_RANGE, h.reasonOf(r))
    }

    @Test
    fun `index above three enters failed without clamping`() {
        val h = HthemeHost()
        val r = h.evaluate(input(theme = 4))
        assertTrue(r is ThemeResult.Failed)
        assertEquals(3, h.codeOf(r))
    }

    @Test
    fun `zero paper width lands empty with paper missing keys`() {
        val h = HthemeHost()
        val r = h.evaluate(input(width = 0))
        assertTrue(r is ThemeResult.Empty)
        assertEquals(HthemeHost.KEY_PAPER_MISSING, h.reasonOf(r))
        assertEquals(HthemeHost.SUG_SET_PAPER, h.suggestionOf(r))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `zero paper height lands empty`() {
        val h = HthemeHost()
        val r = h.evaluate(input(height = 0))
        assertTrue(r is ThemeResult.Empty)
        assertEquals(HthemeHost.SUG_SET_PAPER, h.suggestionOf(r))
    }

    @Test
    fun `negative paper width enters failed with code one`() {
        val h = HthemeHost()
        val r = h.evaluate(input(width = -30))
        assertTrue(r is ThemeResult.Failed)
        assertEquals(HthemeHost.CODE_NEGATIVE, h.codeOf(r))
        assertEquals(HthemeHost.KEY_NEGATIVE, h.reasonOf(r))
    }

    @Test
    fun `negative paper height enters failed`() {
        val h = HthemeHost()
        val r = h.evaluate(input(height = -1))
        assertTrue(r is ThemeResult.Failed)
        assertEquals(1, h.codeOf(r))
    }

    @Test
    fun `narrow paper degrades but still carries parameters`() {
        val h = HthemeHost()
        val r = h.evaluate(input(theme = 1, width = 200))
        assertTrue(r is ThemeResult.Degraded)
        val d = r as ThemeResult.Degraded
        assertEquals(770, d.bodyLevel)
        assertEquals(250, d.paperLevel)
        assertEquals(HthemeHost.KEY_NARROW, d.reasonKey)
        assertEquals(HthemeHost.SUG_WIDEN, h.suggestionOf(r))
    }

    @Test
    fun `negative now ms enters failed with code two`() {
        val h = HthemeHost()
        val r = h.evaluate(input(nowMs = -1L))
        assertTrue(r is ThemeResult.Failed)
        assertEquals(HthemeHost.CODE_NEGATIVE_MS, h.codeOf(r))
    }

    @Test
    fun `ready echoes paper dimensions`() {
        val h = HthemeHost()
        val ready = h.evaluate(input(width = 720, height = 1280)) as ThemeResult.Ready
        assertEquals(720, ready.paperWidthPx)
        assertEquals(1280, ready.paperHeightPx)
    }

    @Test
    fun `snapshot ms echoes input timestamp without clock`() {
        val h = HthemeHost()
        val r = h.evaluate(input())
        assertEquals(1765123200000L, h.snapshotMs(r))
    }

    @Test
    fun `stats of counts contrast and merge sums buckets`() {
        val h = HthemeHost()
        val night = h.evaluate(input(theme = 3))
        val empty = h.evaluate(input(width = 0))
        val merged = HthemeStats.merge(HthemeStats.of(night), HthemeStats.of(empty))
        assertEquals(1, merged.readyCount)
        assertEquals(1, merged.emptyCount)
        assertEquals(1, merged.contrastCount)
        assertEquals(2, merged.total)
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        val snap = HthemeStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
        assertEquals(0, HthemeStats.Empty.total)
    }

    @Test
    fun `state of matches sealed variant`() {
        val h = HthemeHost()
        val ready = h.evaluate(input())
        val failed = h.evaluate(input(theme = 9))
        assertEquals(HthemeStats.STATE_READY, HthemeStats.stateOf(ready))
        assertEquals(HthemeStats.STATE_FAILED, HthemeStats.stateOf(failed))
    }

    @Test
    fun `suggestion of ready carries none key`() {
        val h = HthemeHost()
        val r = h.evaluate(input())
        assertEquals(HthemeHost.SUG_NONE, h.suggestionOf(r))
        assertFalse(h.hasAction(r))
    }

    // 对账 · 状态名回查：窄纸降级与缺纸空态各自映射固定状态串。
    @Test
    fun `state of degraded and empty`() {
        val h = HthemeHost()
        val degraded = h.evaluate(input(theme = 1, width = 200))
        val empty = h.evaluate(input(width = 0))
        assertEquals(HthemeStats.STATE_DEGRADED, HthemeStats.stateOf(degraded))
        assertEquals(HthemeStats.STATE_EMPTY, HthemeStats.stateOf(empty))
    }

    // 对账 · 非失败态错误码回零；空态时刻仍按入参回传。
    @Test
    fun `code zero for non failed and empty ms echoed`() {
        val h = HthemeHost()
        val ready = h.evaluate(input())
        val empty = h.evaluate(input(width = 0, nowMs = 4242L))
        assertEquals(0, h.codeOf(ready))
        assertEquals(0, h.codeOf(empty))
        assertEquals(4242L, h.snapshotMs(empty))
    }
}
