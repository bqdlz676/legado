package io.legado.app.core.host.relicscan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 正文器物识别单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class RelicscanHostTest {

    private fun host() = RelicscanHost()

    @Test
    fun `single hit reports id name offset and length`() {
        val h = host()
        val state = h.scan("案上置一铜炉", listOf(ScanEntry("r1", "铜炉")))
        val ready = state as RelicscanState.Ready
        assertEquals(1, ready.hits.size)
        val hit = ready.hits.single()
        assertEquals("r1", hit.entryId)
        assertEquals("铜炉", hit.name)
        // 「铜炉」起字「铜」是文本第 5 个字符，下标从 0 起为 4（案/上/置/一 占 0-3）。
        assertEquals(4, hit.startIndex)
        assertEquals(2, hit.length)
    }

    @Test
    fun `multiple entries each matched once`() {
        val h = host()
        val state = h.scan("铜炉旁置玉杯", listOf(ScanEntry("r1", "铜炉"), ScanEntry("r2", "玉杯")))
        val ready = state as RelicscanState.Ready
        assertEquals(2, ready.hits.size)
        assertEquals(listOf("r1", "r2"), ready.hits.map { it.entryId })
    }

    @Test
    fun `longest entry wins on overlap`() {
        val h = host()
        val state = h.scan("铜鼎立于庭", listOf(ScanEntry("s1", "鼎"), ScanEntry("s2", "铜鼎")))
        val ready = state as RelicscanState.Ready
        assertEquals(1, ready.hits.size)
        assertEquals("s2", ready.hits.single().entryId)
        assertEquals(0, ready.hits.single().startIndex)
    }

    @Test
    fun `repeated occurrences all collected`() {
        val h = host()
        val state = h.scan("剑在剑在", listOf(ScanEntry("w1", "剑")))
        val ready = state as RelicscanState.Ready
        assertEquals(2, ready.hits.size)
        assertEquals(listOf(0, 2), ready.hits.map { it.startIndex })
    }

    @Test
    fun `non overlapping equal length both kept`() {
        val h = host()
        val state = h.scan("杯与杯", listOf(ScanEntry("b1", "杯")))
        val ready = state as RelicscanState.Ready
        assertEquals(2, ready.hits.size)
    }

    @Test
    fun `match at paragraph head`() {
        val h = host()
        val state = h.scan("玉杯在案", listOf(ScanEntry("j1", "玉杯")))
        val ready = state as RelicscanState.Ready
        assertEquals(0, ready.hits.single().startIndex)
    }

    @Test
    fun `match at paragraph tail`() {
        val h = host()
        val state = h.scan("案上有铜炉", listOf(ScanEntry("t1", "铜炉")))
        val ready = state as RelicscanState.Ready
        assertEquals(3, ready.hits.single().startIndex)
        assertEquals(5, ready.hits.single().startIndex + ready.hits.single().length)
    }

    @Test
    fun `empty text yields Empty`() {
        val h = host()
        val state = h.scan("", listOf(ScanEntry("x1", "炉")))
        assertTrue(state is RelicscanState.Empty)
    }

    @Test
    fun `empty wordlist yields Empty`() {
        val h = host()
        val state = h.scan("一段正文", emptyList())
        assertTrue(state is RelicscanState.Empty)
    }

    @Test
    fun `hit list sorted by offset`() {
        val h = host()
        val state = h.scan("后有玉杯前有铜炉", listOf(ScanEntry("r1", "铜炉"), ScanEntry("r2", "玉杯")))
        val ready = state as RelicscanState.Ready
        assertEquals(listOf("玉杯", "铜炉"), ready.hits.map { it.name })
    }

    @Test
    fun `blank entry id yields Failed`() {
        val h = host()
        val state = h.scan("正文", listOf(ScanEntry("", "炉")))
        val failed = state as RelicscanState.Failed
        assertTrue(failed.reason.isNotBlank())
    }

    @Test
    fun `blank entry name yields Failed`() {
        val h = host()
        val state = h.scan("正文", listOf(ScanEntry("r9", "  ")))
        assertTrue(state is RelicscanState.Failed)
    }

    @Test
    fun `duplicate entry id yields Degraded`() {
        val h = host()
        val state = h.scan("铜炉", listOf(ScanEntry("r1", "铜炉"), ScanEntry("r1", "炉")))
        val degraded = state as RelicscanState.Degraded
        assertEquals(1, degraded.duplicates)
        assertEquals(1, degraded.hits.size)
    }

    @Test
    fun `stats snapshot accumulates scans and emitted`() {
        val h = host()
        h.scan("铜炉", listOf(ScanEntry("r1", "铜炉")))
        h.scan("", listOf(ScanEntry("r1", "铜炉")))
        val snap = h.stats().snapshot()
        assertEquals(2, snap.scans)
        assertEquals(1, snap.emitted)
        assertEquals(1, snap.misses)
    }

    @Test
    fun `stage maps Failed after invalid input`() {
        val h = host()
        h.scan("正文", listOf(ScanEntry(" ", "炉")))
        assertEquals(RelicscanStage.Failed, h.stage())
    }
}
