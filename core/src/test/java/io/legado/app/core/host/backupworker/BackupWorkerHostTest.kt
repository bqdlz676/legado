package io.legado.app.core.host.backupworker

import io.legado.app.core.host.backupworker.BackupWorkerEvent
import io.legado.app.core.host.backupworker.BackupWorkerHost
import io.legado.app.core.host.backupworker.BackupWorkerMark
import io.legado.app.core.host.backupworker.BackupWorkerStats
import io.legado.app.core.host.backupworker.WorkChunk
import io.legado.app.core.host.backupworker.WorkPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份分片工作状态机单测：逐条对照派单判据；断言均为具体值，改坏行为即变红。
 */
class BackupWorkerHostTest {

    private fun hostWith(vararg chunks: WorkChunk): BackupWorkerHost {
        val h = BackupWorkerHost()
        h.dispatch(BackupWorkerEvent.Plan(chunks.toList()))
        return h
    }

    private fun runningHost(vararg chunks: WorkChunk): BackupWorkerHost {
        val h = hostWith(*chunks)
        h.dispatch(BackupWorkerEvent.Start)
        return h
    }

    @Test
    fun `plan sums bytes and negatives count as invalid`() {
        val h = hostWith(WorkChunk("a", 10L, false), WorkChunk("b", -5L, false))
        assertEquals(10L, h.state.totalBytes)
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.degraded)
    }

    @Test
    fun `negative bytes contribute zero to total and stay in plan`() {
        val h = hostWith(WorkChunk("a", -8L, false))
        assertEquals(0L, h.state.totalBytes)
        assertEquals(1, h.state.chunks.size)
        assertEquals(0L, h.state.chunks[0].bytes)
    }

    @Test
    fun `start moves idle to running`() {
        val h = hostWith(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.Start)
        assertEquals(WorkPhase.RUNNING, h.phase)
        assertEquals(WorkPhase.RUNNING, h.state.phase)
    }

    @Test
    fun `start without plan rejected`() {
        val h = BackupWorkerHost()
        h.dispatch(BackupWorkerEvent.Start)
        assertEquals(WorkPhase.IDLE, h.phase)
        assertEquals(BackupWorkerMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `chunk done completes accepted chunk and accumulates bytes`() {
        val h = runningHost(WorkChunk("a", 10L, false), WorkChunk("b", 20L, false))
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        assertEquals(10L, h.state.doneBytes)
        assertTrue(h.state.chunks[0].done)
        assertEquals(BackupWorkerMark.PLAIN, h.lastMark)
    }

    @Test
    fun `chunk done unknown id rejected`() {
        val h = runningHost(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.ChunkDone("ghost"))
        assertEquals(0L, h.state.doneBytes)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BackupWorkerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `chunk done already completed rejected`() {
        val h = runningHost(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        assertEquals(10L, h.state.doneBytes)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BackupWorkerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `pause drops chunk done and resume returns running`() {
        val h = runningHost(WorkChunk("a", 10L, false), WorkChunk("b", 20L, false))
        h.dispatch(BackupWorkerEvent.Pause)
        assertEquals(WorkPhase.PAUSED, h.phase)
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        assertEquals(0L, h.state.doneBytes)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(BackupWorkerMark.REJECTED, h.lastMark)
        h.dispatch(BackupWorkerEvent.Resume)
        assertEquals(WorkPhase.RUNNING, h.phase)
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        assertEquals(10L, h.state.doneBytes)
    }

    @Test
    fun `pause rejected outside running`() {
        val h = hostWith(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.Pause)
        assertEquals(WorkPhase.IDLE, h.phase)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `resume rejected outside paused`() {
        val h = hostWith(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.Resume)
        assertEquals(WorkPhase.IDLE, h.phase)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `all chunks done reaches done with finished count`() {
        val h = runningHost(WorkChunk("a", 10L, false), WorkChunk("b", 20L, false))
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        h.dispatch(BackupWorkerEvent.ChunkDone("b"))
        assertEquals(WorkPhase.DONE, h.phase)
        assertEquals(30L, h.state.doneBytes)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(BackupWorkerMark.FINISHED, h.lastMark)
    }

    @Test
    fun `fail records reason and failed phase`() {
        val h = runningHost(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.Fail("上游连接中断"))
        assertEquals(WorkPhase.FAILED, h.phase)
        assertNotNull(h.reason)
        assertEquals("上游连接中断", h.reason)
    }

    @Test
    fun `reset clears runtime state`() {
        val h = runningHost(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        h.dispatch(BackupWorkerEvent.Reset)
        assertEquals(WorkPhase.IDLE, h.phase)
        assertEquals(0L, h.state.totalBytes)
        assertEquals(0L, h.state.doneBytes)
        assertTrue(h.state.chunks.isEmpty())
        assertFalse(h.degraded)
    }

    @Test
    fun `done bytes never exceed total bytes`() {
        val h = runningHost(WorkChunk("a", 10L, false), WorkChunk("b", 20L, false))
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        h.dispatch(BackupWorkerEvent.ChunkDone("b"))
        assertTrue(h.state.doneBytes <= h.state.totalBytes)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = runningHost(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        // Plan(:95)、Start(:109)、ChunkDone 成功各记 successCount+1，runningHost 三事件 → 3。
        assertEquals(3, snap["successCount"])
        val empty = BackupWorkerStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `stats snapshot exposes invalid success rejected clamped finished by key`() {
        val h = hostWith(WorkChunk("a", 10L, false), WorkChunk("b", -5L, false))
        h.dispatch(BackupWorkerEvent.Start)
        h.dispatch(BackupWorkerEvent.ChunkDone("a"))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["invalidCount"])
        assertEquals(3, snap["successCount"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["clampedCount"])
        assertEquals(0, snap["finishedCount"])
    }

    @Test
    fun `reset after fail clears reason idle phase and plain mark`() {
        val h = runningHost(WorkChunk("a", 10L, false))
        h.dispatch(BackupWorkerEvent.Fail("上游连接中断"))
        h.dispatch(BackupWorkerEvent.Reset)
        assertEquals(null, h.reason)
        assertEquals(WorkPhase.IDLE, h.phase)
        assertEquals(BackupWorkerMark.PLAIN, h.lastMark)
        assertFalse(h.degraded)
    }
}
