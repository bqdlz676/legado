package io.legado.app.core.host.syncpull

import io.legado.app.core.host.syncpull.PullEntry
import io.legado.app.core.host.syncpull.PullEvent
import io.legado.app.core.host.syncpull.PullMark
import io.legado.app.core.host.syncpull.PullStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 拉后合并纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class SyncpullHostTest {

    private fun host() = SyncpullHost()

    private fun merge(
        h: SyncpullHost,
        local: List<PullEntry> = emptyList(),
        remote: List<PullEntry> = emptyList(),
        expected: Set<String> = emptySet(),
        nowMs: Long = 1000L,
    ) {
        h.dispatch(PullEvent.Merge(local, remote, expected, nowMs))
    }

    @Test
    fun `initial state empty with zero merged`() {
        val h = host()
        assertEquals(0, h.state.mergedCount)
        assertTrue(h.state.pendingMissing.isEmpty())
        assertEquals(PullStage.Empty, h.stage)
    }

    @Test
    fun `remote newer wins merge table`() {
        val h = host()
        merge(h, local = listOf(PullEntry("a", 100L, "l")), remote = listOf(PullEntry("a", 130L, "r")))
        assertEquals("r", h.state.merged.getValue("a").payload)
        assertEquals(1, h.stats.remoteWon)
    }

    @Test
    fun `local newer wins merge table`() {
        val h = host()
        merge(h, local = listOf(PullEntry("a", 140L, "l")), remote = listOf(PullEntry("a", 130L, "r")))
        assertEquals("l", h.state.merged.getValue("a").payload)
        assertEquals(1, h.stats.localWon)
    }

    @Test
    fun `equal modified time keeps local`() {
        val h = host()
        merge(h, local = listOf(PullEntry("a", 120L, "l")), remote = listOf(PullEntry("a", 120L, "r")))
        assertEquals("l", h.state.merged.getValue("a").payload)
        assertEquals(1, h.stats.localWon)
    }

    @Test
    fun `remote only entry added into local`() {
        val h = host()
        merge(h, remote = listOf(PullEntry("b", 90L, "r")))
        assertEquals(1, h.state.mergedCount)
        assertEquals(1, h.stats.addedCount)
        assertEquals(PullMark.ADDED, h.lastMark)
    }

    @Test
    fun `local only entry retained`() {
        val h = host()
        merge(h, local = listOf(PullEntry("c", 80L, "l")))
        assertEquals(1, h.state.mergedCount)
        assertEquals(0, h.stats.addedCount)
    }

    @Test
    fun `missing expected keys listed pending backfill`() {
        val h = host()
        merge(h, local = listOf(PullEntry("a", 100L, "l")), expected = setOf("a", "b", "c"))
        assertEquals(2, h.state.pendingMissing.size)
        assertTrue(h.state.pendingMissing.contains("b"))
        assertEquals(PullMark.PENDING_MISSING, h.lastMark)
    }

    @Test
    fun `blank key dropped and degrades`() {
        val h = host()
        merge(h, local = listOf(PullEntry("", 100L, "l"), PullEntry("a", 100L, "l2")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.mergedCount)
        assertEquals(PullStage.Degraded, h.stage)
    }

    @Test
    fun `negative modified time dropped`() {
        val h = host()
        merge(h, remote = listOf(PullEntry("a", -5L, "r")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PullStage.Degraded, h.stage)
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        merge(h, local = listOf(PullEntry("a", 100L, "l")), nowMs = -1L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PullMark.INVALID, h.lastMark)
        assertEquals(PullStage.Failed, h.stage)
    }

    @Test
    fun `reset restores defaults and empty stage`() {
        val h = host()
        merge(h, local = listOf(PullEntry("a", 100L, "l")))
        h.dispatch(PullEvent.Reset)
        assertEquals(0, h.state.mergedCount)
        assertEquals(PullStage.Empty, h.stage)
    }

    // 主路径：条目修改时刻 0L 等号非负下限，合法并入，计远端新增。
    @Test
    fun `zero modified time accepted lower bound`() {
        val h = host()
        merge(h, remote = listOf(PullEntry("b", 0L, "r")))
        assertEquals(1, h.stats.addedCount)
        assertEquals(1, h.state.mergedCount)
    }

    // 边界：合并 nowMs 为 0L 等号非负下限，合法不判非法，落 Ready。
    @Test
    fun `zero nowMs accepted lower bound`() {
        val h = host()
        merge(h, local = listOf(PullEntry("a", 100L, "l")), nowMs = 0L)
        assertEquals(PullStage.Ready, h.stage)
        // localWon 只在双端条目竞争时计（主件 96-103）；仅本地保留无对手不算胜出（KDoc:5「仅本地保留」），localWon=0。
        assertEquals(0, h.stats.localWon)
    }
}
