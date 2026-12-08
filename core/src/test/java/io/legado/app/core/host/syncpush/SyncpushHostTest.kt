package io.legado.app.core.host.syncpush

import io.legado.app.core.host.syncpush.PushEntry
import io.legado.app.core.host.syncpush.PushEvent
import io.legado.app.core.host.syncpush.PushMark
import io.legado.app.core.host.syncpush.PushStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** 推前打包纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class SyncpushHostTest {

    private fun host() = SyncpushHost()

    private fun pack(
        h: SyncpushHost,
        entries: List<PushEntry>,
        known: Set<String> = emptySet(),
        lastSyncedMs: Long = 50L,
        nowMs: Long = 1000L,
    ) {
        h.dispatch(PushEvent.Pack(entries, known, lastSyncedMs, nowMs))
    }

    @Test
    fun `initial state empty with zero pending`() {
        val h = host()
        assertFalse(h.state.packed)
        assertEquals(0, h.state.totalPending)
        assertEquals(PushStage.Empty, h.stage)
    }

    @Test
    fun `unknown newer entries land as new pending`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 100L, "x"), PushEntry("b", 120L, "y")))
        assertEquals(2, h.state.totalPending)
        assertEquals(2, h.stats.newCount)
        assertEquals(PushMark.NEW, h.lastMark)
        assertEquals(PushStage.Ready, h.stage)
    }

    @Test
    fun `known newer entry lands as changed`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 100L, "x")), known = setOf("a"))
        assertEquals(1, h.stats.changedCount)
        assertEquals(PushMark.CHANGED, h.lastMark)
    }

    @Test
    fun `mixed new changed and synced split by time`() {
        val h = host()
        pack(
            h,
            listOf(PushEntry("a", 100L, "x"), PushEntry("b", 120L, "y"), PushEntry("c", 40L, "z")),
            known = setOf("b"),
        )
        assertEquals(2, h.state.totalPending)
        assertEquals(1, h.state.alreadySynced)
        assertEquals(1, h.stats.newCount)
        assertEquals(1, h.stats.changedCount)
    }

    @Test
    fun `equal modified time counts as already synced`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 50L, "x")), lastSyncedMs = 50L)
        assertEquals(0, h.state.totalPending)
        assertEquals(1, h.state.alreadySynced)
    }

    @Test
    fun `blank key dropped and degrades`() {
        val h = host()
        pack(h, listOf(PushEntry("  ", 100L, "x"), PushEntry("b", 100L, "y")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.totalPending)
        assertEquals(PushStage.Degraded, h.stage)
    }

    @Test
    fun `negative modified time dropped`() {
        val h = host()
        pack(h, listOf(PushEntry("a", -1L, "x")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PushStage.Degraded, h.stage)
    }

    @Test
    fun `duplicate key dropped`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 100L, "x"), PushEntry("a", 110L, "y")))
        assertEquals(1, h.stats.invalidCount)
        assertEquals(1, h.state.totalPending)
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 100L, "x")), nowMs = -1L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(PushMark.INVALID, h.lastMark)
        assertEquals(PushStage.Failed, h.stage)
    }

    @Test
    fun `all synced batch reports zero pending ready`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 40L, "x"), PushEntry("b", 49L, "y")), lastSyncedMs = 50L)
        assertEquals(0, h.state.totalPending)
        assertEquals(2, h.state.alreadySynced)
        assertEquals(PushStage.Ready, h.stage)
    }

    @Test
    fun `reset restores defaults and empty stage`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 100L, "x")))
        h.dispatch(PushEvent.Reset)
        assertFalse(h.state.packed)
        assertEquals(PushStage.Empty, h.stage)
    }

    // 主路径：条目时刻与基线同为 0L 等号，视为已同步，不进待推。
    @Test
    fun `zero modified equal lastSynced counts synced`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 0L, "x")), lastSyncedMs = 0L, nowMs = 0L)
        assertEquals(0, h.state.totalPending)
        assertEquals(1, h.state.alreadySynced)
    }

    // 边界：基线 0L 等号下限，条目 5L 晚于基线，进待推新增。
    @Test
    fun `zero lastSynced newer entry pending`() {
        val h = host()
        pack(h, listOf(PushEntry("a", 5L, "x")), lastSyncedMs = 0L, nowMs = 0L)
        assertEquals(1, h.state.totalPending)
        assertEquals(1, h.stats.newCount)
    }
}
