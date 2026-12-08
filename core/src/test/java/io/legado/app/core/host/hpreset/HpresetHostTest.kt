package io.legado.app.core.host.hpreset

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 横排预设单测：逐条对照派单判据，断言均为具体整数值——改坏行为即变红。
 */
class HpresetHostTest {

    private fun input(
        size: Int = 18,
        ratio: Int = 1500,
        gap: Int = 12,
        width: Int = 1080,
        nowMs: Long = 1765123200000L,
    ) = PresetInput(size, ratio, gap, width, nowMs)

    @Test
    fun `valid wide page lands ready with computed capacity`() {
        val h = HpresetHost()
        val r = h.evaluate(input())
        assertTrue(r is PresetResult.Ready)
        assertEquals(60, (r as PresetResult.Ready).charsPerLine)
        assertEquals(1516, r.availableHeightPx)
        assertEquals(56, r.linesPerPage)
        assertFalse(r.needsShrink)
    }

    @Test
    fun `chars per line truncates integer division`() {
        val h = HpresetHost()
        val r = h.evaluate(input(width = 1000))
        assertTrue(r is PresetResult.Ready)
        assertEquals(55, (r as PresetResult.Ready).charsPerLine)
    }

    @Test
    fun `line height uses per mille ratio`() {
        val h = HpresetHost()
        val r = h.evaluate(input(size = 20, ratio = 1200, width = 1080))
        // 行高 = 20*1200/1000 = 24；可用高 1516；页数 = 1516/24 = 63
        assertEquals(63, (r as PresetResult.Ready).linesPerPage)
    }

    @Test
    fun `chars exactly eighteen stays ready without shrink`() {
        val h = HpresetHost()
        val r = h.evaluate(input(size = 60, width = 1080))
        assertTrue(r is PresetResult.Ready)
        assertEquals(18, (r as PresetResult.Ready).charsPerLine)
        assertFalse((r as PresetResult.Ready).needsShrink)
    }

    @Test
    fun `chars below eighteen degrades and flags shrink`() {
        val h = HpresetHost()
        val r = h.evaluate(input(size = 63, width = 1080))
        assertTrue(r is PresetResult.Degraded)
        val d = r as PresetResult.Degraded
        assertEquals(17, d.charsPerLine)
        assertTrue(d.needsShrink)
        assertEquals(HpresetHost.KEY_NARROW, h.reasonOf(r))
    }

    @Test
    fun `zero font size lands empty with size missing keys`() {
        val h = HpresetHost()
        val r = h.evaluate(input(size = 0))
        assertTrue(r is PresetResult.Empty)
        assertEquals(HpresetHost.KEY_SIZE_MISSING, h.reasonOf(r))
        assertEquals(HpresetHost.SUG_SET_SIZE, h.suggestionOf(r))
        assertTrue(h.hasAction(r))
    }

    @Test
    fun `zero page width lands empty with width missing keys`() {
        val h = HpresetHost()
        val r = h.evaluate(input(width = 0))
        assertTrue(r is PresetResult.Empty)
        assertEquals(HpresetHost.KEY_WIDTH_MISSING, h.reasonOf(r))
        assertEquals(HpresetHost.SUG_SET_WIDTH, h.suggestionOf(r))
    }

    @Test
    fun `negative font size enters failed with code one`() {
        val h = HpresetHost()
        val r = h.evaluate(input(size = -1))
        assertTrue(r is PresetResult.Failed)
        assertEquals(HpresetHost.CODE_NEGATIVE, h.codeOf(r))
        assertEquals(HpresetHost.KEY_NEGATIVE, h.reasonOf(r))
    }

    @Test
    fun `negative page width enters failed`() {
        val h = HpresetHost()
        val r = h.evaluate(input(width = -40))
        assertTrue(r is PresetResult.Failed)
        assertEquals(1, h.codeOf(r))
    }

    @Test
    fun `negative line ratio enters failed`() {
        val h = HpresetHost()
        val r = h.evaluate(input(ratio = -100))
        assertTrue(r is PresetResult.Failed)
        assertEquals(HpresetHost.KEY_NEGATIVE, h.reasonOf(r))
    }

    @Test
    fun `negative segment gap enters failed`() {
        val h = HpresetHost()
        val r = h.evaluate(input(gap = -2))
        assertTrue(r is PresetResult.Failed)
        assertEquals(1, h.codeOf(r))
    }

    @Test
    fun `negative now ms enters failed with code two`() {
        val h = HpresetHost()
        val r = h.evaluate(input(nowMs = -1L))
        assertTrue(r is PresetResult.Failed)
        assertEquals(HpresetHost.CODE_NEGATIVE_MS, h.codeOf(r))
    }

    @Test
    fun `zero ratio falls back to single line height`() {
        val h = HpresetHost()
        val r = h.evaluate(input(ratio = 0))
        assertTrue(r is PresetResult.Ready)
        // 回落行高 = 字号 18；可用高 1516；页数 = 1516/18 = 84
        assertEquals(84, (r as PresetResult.Ready).linesPerPage)
    }

    @Test
    fun `too narrow paper leaves non positive height and degrades tight`() {
        val h = HpresetHost()
        val r = h.evaluate(input(width = 60))
        assertTrue(r is PresetResult.Degraded)
        val d = r as PresetResult.Degraded
        assertEquals(0, d.linesPerPage)
        assertTrue(d.availableHeightPx <= 0)
        assertEquals(HpresetHost.KEY_TIGHT, d.reasonKey)
    }

    @Test
    fun `snapshot ms echoes input timestamp without clock`() {
        val h = HpresetHost()
        val r = h.evaluate(input())
        assertEquals(1765123200000L, h.snapshotMs(r))
    }

    @Test
    fun `stats of maps buckets and merge sums`() {
        val h = HpresetHost()
        val ready = h.evaluate(input())
        val shrink = h.evaluate(input(size = 63, width = 1080))
        val empty = h.evaluate(input(size = 0))
        val merged = HpresetStats.merge(HpresetStats.of(ready), HpresetStats.of(empty))
        val both = HpresetStats.merge(merged, HpresetStats.of(shrink))
        assertEquals(1, both.readyCount)
        assertEquals(1, both.emptyCount)
        assertEquals(1, both.degradedCount)
        assertEquals(1, both.shrinkCount)
        assertEquals(3, both.total)
    }

    @Test
    fun `empty baseline snapshot all zero`() {
        val snap = HpresetStats.Empty.snapshot()
        assertTrue(snap.values.all { it == 0 })
        assertEquals(0, HpresetStats.Empty.total)
    }

    @Test
    fun `state of matches sealed variant`() {
        val h = HpresetHost()
        val ready = h.evaluate(input())
        val failed = h.evaluate(input(size = -3))
        assertEquals(HpresetStats.STATE_READY, HpresetStats.stateOf(ready))
        assertEquals(HpresetStats.STATE_FAILED, HpresetStats.stateOf(failed))
    }

    @Test
    fun `suggestion of ready carries none key`() {
        val h = HpresetHost()
        val r = h.evaluate(input())
        assertEquals(HpresetHost.SUG_NONE, h.suggestionOf(r))
        assertFalse(h.hasAction(r))
    }

    // 对账 · 状态名回查：字数不足降级与缺字号空态各自映射固定状态串。
    @Test
    fun `state of degraded and empty`() {
        val h = HpresetHost()
        val degraded = h.evaluate(input(size = 63, width = 1080))
        val empty = h.evaluate(input(size = 0))
        assertEquals(HpresetStats.STATE_DEGRADED, HpresetStats.stateOf(degraded))
        assertEquals(HpresetStats.STATE_EMPTY, HpresetStats.stateOf(empty))
    }

    // 对账 · 非失败态错误码回零；空态时刻仍按入参回传。
    @Test
    fun `code zero for non failed and empty ms echoed`() {
        val h = HpresetHost()
        val ready = h.evaluate(input())
        val empty = h.evaluate(input(size = 0, nowMs = 4242L))
        assertEquals(0, h.codeOf(ready))
        assertEquals(0, h.codeOf(empty))
        assertEquals(4242L, h.snapshotMs(empty))
    }
}
