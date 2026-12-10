package io.legado.app.core.host.backupsync

import io.legado.app.core.host.backupsync.BYTES_CAP
import io.legado.app.core.host.backupsync.BackupSyncHost
import io.legado.app.core.host.backupsync.SyncEntry
import io.legado.app.core.host.backupsync.SyncEvent
import io.legado.app.core.host.backupsync.SyncPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份同步单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 纯 JVM，不读文件系统与网络。
 */
class BackupSyncHostTest {

    private fun entry(key: String, local: Long, remote: Long, hash: String): SyncEntry =
        SyncEntry(key = key, localRev = local, remoteRev = remote, hash = hash)

    @Test
    fun `local newer is pending upload`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 3, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "x")),
            ),
        )
        assertEquals(SyncPhase.UPLOADING, host.phase)
    }

    @Test
    fun `remote newer is pending download`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 2, -1L, "x")),
                remote = listOf(entry("a", -1L, 3L, "x")),
            ),
        )
        assertEquals(SyncPhase.DOWNLOADING, host.phase)
    }

    @Test
    fun `equal revision different hash is conflict`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 2, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "y")),
            ),
        )
        assertEquals(SyncPhase.CONFLICT, host.phase)
        assertEquals(listOf("a"), host.state.conflicts)
    }

    @Test
    fun `equal revision same hash is skipped and done`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 2, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "x")),
            ),
        )
        assertEquals(1, host.stats.skippedCount)
        assertEquals(SyncPhase.DONE, host.phase)
        assertEquals(1, host.stats.noopCount)
    }

    @Test
    fun `upload and download are rejected while conflict unresolved`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 2, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "y")),
            ),
        )
        host.dispatch(SyncEvent.Upload("a", 100L))
        host.dispatch(SyncEvent.Download("a", 100L))
        assertEquals(2, host.stats.rejectedCount)
        assertEquals(0L, host.state.bytesMoved)
    }

    @Test
    fun `negative bytes moved are clamped and counted`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 3, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "x")),
            ),
        )
        host.dispatch(SyncEvent.Upload("a", -10L))
        assertEquals(1, host.stats.clampedCount)
        assertEquals(0L, host.state.bytesMoved)
    }

    @Test
    fun `bytes over cap are clamped to cap`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("b", 2, -1L, "x")),
                remote = listOf(entry("b", -1L, 3L, "x")),
            ),
        )
        host.dispatch(SyncEvent.Download("b", BYTES_CAP + 1L))
        assertEquals(BYTES_CAP, host.state.bytesMoved)
        assertEquals(1, host.stats.clampedCount)
    }

    @Test
    fun `scan with nothing pending lands done and counts noop`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 2, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "x")),
            ),
        )
        assertEquals(SyncPhase.DONE, host.phase)
        assertEquals(1, host.stats.noopCount)
    }

    @Test
    fun `resolved conflict leaves idle when no conflict remains`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 2, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "y")),
            ),
        )
        host.dispatch(SyncEvent.ResolveConflict("a", takeLocal = true))
        assertEquals(true, host.state.conflicts.isEmpty())
        assertEquals(SyncPhase.IDLE, host.phase)
        assertEquals(1, host.stats.resolvedCount)
    }

    @Test
    fun `resolve unknown conflict key is rejected`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 2, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "y")),
            ),
        )
        host.dispatch(SyncEvent.ResolveConflict("nope", takeLocal = false))
        assertEquals(1, host.stats.rejectedCount)
    }

    @Test
    fun `fail phase rejects regular events afterwards`() {
        val host = BackupSyncHost()
        host.dispatch(SyncEvent.Fail("boom"))
        host.dispatch(SyncEvent.Upload("a", 100L))
        assertEquals(SyncPhase.FAILED, host.phase)
        assertEquals(1, host.stats.rejectedCount)
    }

    @Test
    fun `reset clears entries and bytes moved`() {
        val host = BackupSyncHost()
        host.dispatch(
            SyncEvent.Scan(
                local = listOf(entry("a", 3, -1L, "x")),
                remote = listOf(entry("a", -1L, 2L, "x")),
            ),
        )
        host.dispatch(SyncEvent.Upload("a", 50L))
        host.dispatch(SyncEvent.Reset)
        assertEquals(SyncPhase.IDLE, host.phase)
        assertEquals(0, host.state.entries.size)
        assertEquals(0L, host.state.bytesMoved)
    }

    @Test
    fun `local only entry counts as upload pending`() {
        val host = BackupSyncHost()
        host.dispatch(SyncEvent.Scan(local = listOf(entry("n", 1, -1L, "h")), remote = emptyList()))
        assertEquals(SyncPhase.UPLOADING, host.phase)
    }

    @Test
    fun `stats snapshot exposes counters by key after accepted upload`() {
        val host = BackupSyncHost()
        host.dispatch(SyncEvent.Scan(local = listOf(entry("n", 1, -1L, "h")), remote = emptyList()))
        host.dispatch(SyncEvent.Upload("n", 50L))
        val snap = host.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        // Scan(:102) 与 Upload(:120) 各记 successCount+1，两事件 → 2。
        assertEquals(2, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["skippedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["resolvedCount"])
        assertEquals(0, snap["noopCount"])
        assertEquals(1, host.stats.successCount)
    }

    @Test
    fun `degraded flag turns true after clamp and stays false on clean run`() {
        val clean = BackupSyncHost()
        clean.dispatch(SyncEvent.Scan(local = listOf(entry("a", 2, -1L, "x")), remote = listOf(entry("a", -1L, 2L, "x"))))
        assertFalse(clean.degraded)
        val host = BackupSyncHost()
        host.dispatch(SyncEvent.Scan(local = listOf(entry("a", 3, -1L, "x")), remote = listOf(entry("a", -1L, 2L, "x"))))
        host.dispatch(SyncEvent.Upload("a", -10L))
        assertTrue(host.degraded)
    }
}
