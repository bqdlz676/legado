package io.legado.app.core.host.syncmark

import io.legado.app.core.host.syncmark.MarkItem
import io.legado.app.core.host.syncmark.MarkKind
import io.legado.app.core.host.syncmark.SyncMarkEvent
import io.legado.app.core.host.syncmark.SyncMarkHost
import io.legado.app.core.host.syncmark.SyncMarkStage
import io.legado.app.core.host.syncmark.SyncMarkTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 标记同步状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SyncMarkHostTest {

    private fun host() = SyncMarkHost()

    private fun mark(
        id: String,
        bookId: String = "b1",
        createdAt: Long,
        dirty: Boolean,
        pos: Int = 10,
    ): MarkItem = MarkItem(
        id = id,
        bookId = bookId,
        kind = MarkKind.HIGHLIGHT,
        chapterIndex = 0,
        pos = pos,
        createdAtMs = createdAt,
        dirty = dirty,
    )

    @Test
    fun `initial empty state`() {
        val h = host()
        assertEquals(0, h.state.items.size)
        assertEquals(0, h.state.pendingPush)
        assertEquals(0, h.state.pendingPull)
        assertEquals(SyncMarkStage.Empty, h.stage)
    }

    @Test
    fun `data ready loads and recomputes pending push from dirty`() {
        val h = host()
        h.dispatch(
            SyncMarkEvent.DataReady(
                listOf(
                    mark("a", createdAt = 10L, dirty = true),
                    mark("b", createdAt = 20L, dirty = true),
                    mark("c", createdAt = 30L, dirty = false),
                ),
            ),
        )
        assertEquals(3, h.state.items.size)
        assertEquals(2, h.state.pendingPush)
        assertEquals(0, h.state.pendingPull)
        assertEquals(SyncMarkStage.Ready, h.stage)
    }

    @Test
    fun `mark existing sets dirty and increments push`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 10L, dirty = false))))
        h.dispatch(SyncMarkEvent.Mark("a"))
        val item = h.state.items.first()
        assertTrue(item.dirty)
        assertEquals(1, h.state.pendingPush)
    }

    @Test
    fun `mark unknown id rejected`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 10L, dirty = false))))
        h.dispatch(SyncMarkEvent.Mark("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SyncMarkTag.REJECTED, h.lastTag)
        assertEquals(0, h.state.pendingPush)
    }

    @Test
    fun `clear dirty listed item decrements push`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 10L, dirty = true))))
        h.dispatch(SyncMarkEvent.ClearDirty(listOf("a")))
        assertFalseDirty(h)
        assertEquals(0, h.state.pendingPush)
    }

    private fun assertFalseDirty(h: SyncMarkHost) {
        assertTrue(!h.state.items.first().dirty)
    }

    @Test
    fun `clear dirty unknown id rejected and does not touch others`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 10L, dirty = true))))
        h.dispatch(SyncMarkEvent.ClearDirty(listOf("a", "ghost")))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(SyncMarkTag.REJECTED, h.lastTag)
        assertEquals(0, h.state.pendingPush)
    }

    @Test
    fun `merge newer remote wins and counts pull`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 100L, dirty = false))))
        h.dispatch(SyncMarkEvent.Merge(listOf(mark("a", createdAt = 200L, dirty = true))))
        assertEquals(200L, h.state.items.first().createdAtMs)
        assertTrue(h.state.items.first().dirty)
        assertEquals(1, h.state.pendingPull)
        assertEquals(1, h.state.pendingPush)
    }

    @Test
    fun `merge older remote loses and keeps local`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 200L, dirty = false))))
        h.dispatch(SyncMarkEvent.Merge(listOf(mark("a", createdAt = 100L, dirty = true))))
        assertEquals(200L, h.state.items.first().createdAtMs)
        assertEquals(0, h.state.pendingPull)
    }

    @Test
    fun `merge tie createdAt remote wins and counts tie remote`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 150L, dirty = false))))
        h.dispatch(SyncMarkEvent.Merge(listOf(mark("a", createdAt = 150L, dirty = true))))
        assertEquals(150L, h.state.items.first().createdAtMs)
        assertEquals(1, h.stats.tieRemoteCount)
        assertEquals(SyncMarkTag.TIE_REMOTE, h.lastTag)
        assertEquals(SyncMarkStage.Degraded, h.stage)
    }

    @Test
    fun `merge same id different book becomes separate entry`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("x", bookId = "b1", createdAt = 10L, dirty = false))))
        h.dispatch(SyncMarkEvent.Merge(listOf(mark("x", bookId = "b2", createdAt = 20L, dirty = false))))
        assertEquals(2, h.state.items.size)
        assertEquals(1, h.stats.keyedByBookCount)
        assertEquals(SyncMarkTag.KEYED_BOOK, h.lastTag)
    }

    @Test
    fun `pull counts only newer dirty remote`() {
        val h = host()
        h.dispatch(
            SyncMarkEvent.DataReady(
                listOf(
                    mark("a", createdAt = 100L, dirty = false),
                    mark("b", createdAt = 100L, dirty = false),
                ),
            ),
        )
        h.dispatch(
            SyncMarkEvent.Merge(
                listOf(
                    mark("a", createdAt = 200L, dirty = true),
                    mark("b", createdAt = 200L, dirty = false),
                ),
            ),
        )
        assertEquals(1, h.state.pendingPull)
        assertEquals(1, h.state.pendingPush)
    }

    @Test
    fun `data missing lands failed stage with reason`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataMissing("local-store-unreachable"))
        assertEquals(SyncMarkStage.Failed, h.stage)
        assertEquals("local-store-unreachable", h.reason)
    }

    @Test
    fun `reset clears items and pending counters`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 10L, dirty = true))))
        h.dispatch(SyncMarkEvent.Mark("a"))
        h.dispatch(SyncMarkEvent.Reset)
        assertEquals(0, h.state.items.size)
        assertEquals(0, h.state.pendingPush)
        assertEquals(0, h.state.pendingPull)
        assertEquals(SyncMarkStage.Empty, h.stage)
    }

    @Test
    fun `snapshot keeps zero clamped and evicted`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 10L, dirty = true))))
        val snap = h.stats.snapshot()
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["evictedCount"])
        assertEquals(0, snap["overwriteCount"])
        assertTrue(snap.containsKey("tieRemoteCount"))
        assertTrue(snap.containsKey("keyedByBookCount"))
    }

    // 主路径：创建时刻 0L 等号下限合法载入，不计待推送。
    @Test
    fun `zero createdAt accepted lower bound`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 0L, dirty = false))))
        assertEquals(1, h.state.items.size)
        assertEquals(0, h.state.pendingPush)
        assertEquals(SyncMarkStage.Ready, h.stage)
    }

    // 边界：两端创建时刻同为 0L 等号平局，取远端并计平局远端。
    @Test
    fun `merge zero createdAt tie remote`() {
        val h = host()
        h.dispatch(SyncMarkEvent.DataReady(listOf(mark("a", createdAt = 0L, dirty = false))))
        h.dispatch(SyncMarkEvent.Merge(listOf(mark("a", createdAt = 0L, dirty = true))))
        assertEquals(0L, h.state.items.first().createdAtMs)
        assertEquals(1, h.stats.tieRemoteCount)
        assertEquals(SyncMarkStage.Degraded, h.stage)
    }
}
