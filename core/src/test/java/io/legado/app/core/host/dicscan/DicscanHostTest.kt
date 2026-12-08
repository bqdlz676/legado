package io.legado.app.core.host.dicscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正文扫描取词单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DicscanHostTest {

    private fun host(window: Int = 4) = DicscanHost(window)

    @Test
    fun `before side yields suffix one to window`() {
        val h = host()
        val state = h.scan("学而时习之", 1)
        val ready = state as DicscanState.Ready
        val before = ready.candidates.filter { it.side == ScanSide.Before }
        assertEquals(listOf("学"), before.map { it.word })
    }

    @Test
    fun `after side yields prefixes one to window`() {
        val h = host()
        val state = h.scan("学而时习之", 1)
        val ready = state as DicscanState.Ready
        val after = ready.candidates.filter { it.side == ScanSide.After }
        assertEquals(listOf("而", "而时", "而时习", "而时习之"), after.map { it.word })
    }

    @Test
    fun `punctuation cuts the run`() {
        val h = host()
        val state = h.scan("学，之", 1)
        val ready = state as DicscanState.Ready
        assertEquals(1, ready.candidates.size)
        assertEquals("学", ready.candidates.single().word)
    }

    @Test
    fun `letters and digits kept as word chars`() {
        val h = host()
        val state = h.scan("ab1c", 2)
        val ready = state as DicscanState.Ready
        assertEquals(listOf("b", "ab"), ready.candidates.filter { it.side == ScanSide.Before }.map { it.word })
        assertEquals(listOf("1", "1c"), ready.candidates.filter { it.side == ScanSide.After }.map { it.word })
    }

    @Test
    fun `caret at start leaves before side empty`() {
        val h = host()
        val state = h.scan("学而时习", 0)
        val ready = state as DicscanState.Ready
        assertTrue(ready.candidates.none { it.side == ScanSide.Before })
        assertEquals(4, ready.candidates.size)
    }

    @Test
    fun `caret at end leaves after side empty`() {
        val h = host()
        val state = h.scan("学而时习", 4)
        val ready = state as DicscanState.Ready
        assertTrue(ready.candidates.none { it.side == ScanSide.After })
        assertEquals(4, ready.candidates.size)
    }

    @Test
    fun `window below one clamped to one`() {
        val h = host(0)
        val state = h.scan("学而时习之", 5)
        val degraded = state as DicscanState.Degraded
        assertEquals(1, degraded.candidates.size)
        assertEquals("之", degraded.candidates.single().word)
        assertEquals(4, degraded.clipped)
    }

    @Test
    fun `run longer than window degrades and counts clipped`() {
        val h = host(4)
        val state = h.scan("学而时习之", 5)
        val degraded = state as DicscanState.Degraded
        assertEquals(1, degraded.clipped)
        assertEquals(listOf("之", "习之", "时习之", "而时习之"), degraded.candidates.map { it.word })
    }

    @Test
    fun `startIndex points back into original text`() {
        val h = host()
        val state = h.scan("学而时习之", 1)
        val ready = state as DicscanState.Ready
        val two = ready.candidates.first { it.length == 2 && it.side == ScanSide.After }
        assertEquals("而时", "学而时习之".substring(two.startIndex, two.startIndex + two.length))
    }

    @Test
    fun `no word char around caret yields empty state`() {
        val h = host()
        val state = h.scan("，。", 1)
        assertTrue(state is DicscanState.Empty)
    }

    @Test
    fun `negative caret fails with reason`() {
        val h = host()
        val state = h.scan("学而", -1)
        val failed = state as DicscanState.Failed
        assertTrue(failed.reason.contains("caret=-1"))
        assertEquals(DicscanStage.Failed, h.stage())
    }

    @Test
    fun `caret beyond length fails`() {
        val h = host()
        val state = h.scan("学而", 3)
        assertTrue(state is DicscanState.Failed)
    }

    @Test
    fun `hit stats accumulate emitted count`() {
        val h = host()
        h.scan("学而时习之", 1)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.scans)
        assertEquals(5, snap.emitted)
        assertEquals(0, snap.misses)
    }

    @Test
    fun `empty scan increments misses`() {
        val h = host()
        h.scan("，。", 1)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.misses)
        assertEquals(0, snap.emitted)
    }

    @Test
    fun `stats merge sums every field`() {
        val a = DicscanStats.Empty.bumpScan().bumpHit(3)
        val b = DicscanStats.Empty.bumpScan().bumpMiss()
        val merged = a.merge(b)
        assertEquals(DicscanSnapshot(scans = 2, emitted = 3, misses = 1), merged.snapshot())
    }

    @Test
    fun `stage mirrors ready and empty state`() {
        val h = host()
        h.scan("ab", 1)
        assertEquals(DicscanStage.Ready, h.stage())
        h.scan("，。", 1)
        assertEquals(DicscanStage.Empty, h.stage())
    }

    @Test
    fun `window above max clamps to four`() {
        val h = host(99)
        val state = h.scan("abcde", 5)
        val degraded = state as DicscanState.Degraded
        assertEquals(4, degraded.candidates.size)
        assertEquals(listOf("e", "de", "cde", "bcde"), degraded.candidates.map { it.word })
        assertEquals(1, degraded.clipped)
    }

    @Test
    fun `stats bumps produce immutable counters`() {
        val s = DicscanStats.Empty.bumpScan().bumpHit(4).bumpMiss()
        assertEquals(DicscanSnapshot(scans = 1, emitted = 4, misses = 1), s.snapshot())
    }
}
