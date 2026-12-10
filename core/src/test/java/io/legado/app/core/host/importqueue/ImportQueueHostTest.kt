package io.legado.app.core.host.importqueue

import io.legado.app.core.host.importqueue.ImportQueueEvent
import io.legado.app.core.host.importqueue.ImportQueueHost
import io.legado.app.core.host.importqueue.ImportStage
import io.legado.app.core.host.importqueue.ImportTask
import io.legado.app.core.host.importqueue.ImportMark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导入队列状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ImportQueueHostTest {

    private fun host() = ImportQueueHost()

    private fun task(id: String, path: String, name: String = "n-$id") =
        ImportTask(id = id, path = path, name = name)

    @Test
    fun `initial queue is empty with no running`() {
        val h = host()
        assertEquals(ImportStage.Empty, h.stage)
        assertNull(h.state.runningId)
        assertEquals(0, h.state.doneCount)
        assertEquals(0, h.state.failCount)
        assertEquals(0, h.state.dupCount)
    }

    @Test
    fun `enqueue adds queued tasks`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"), task("b", "/p/b"))))
        assertEquals(2, h.state.tasks.size)
        assertEquals(ImportStage.Ready, h.stage)
        assertNull(h.state.runningId)
    }

    @Test
    fun `same path enqueue is duplicate and does not add task`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a2", "/p/a", "dup"))))
        assertEquals(1, h.state.tasks.size)
        assertEquals(1, h.stats.duplicateCount)
        assertEquals(0, h.state.dupCount)
        assertEquals(ImportMark.DUPLICATE, h.lastMark)
    }

    @Test
    fun `start sets running id`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        assertEquals("a", h.state.runningId)
    }

    @Test
    fun `start another task preempts current back to queued`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"), task("b", "/p/b"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Start("b"))
        assertEquals("b", h.state.runningId)
        assertEquals(1, h.stats.preemptedCount)
        assertEquals(ImportMark.PREEMPTED, h.lastMark)
        assertEquals(ImportStage.Degraded, h.stage)
        val first = h.state.tasks.first { it.id == "a" }
        assertTrue(first.path == "/p/a")
    }

    @Test
    fun `finish running task marks done and clears running`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Finish("a"))
        assertNull(h.state.runningId)
        assertEquals(1, h.state.doneCount)
        assertEquals(ImportMark.FINISHED, h.lastMark)
    }

    @Test
    fun `finish non running id is rejected`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"), task("b", "/p/b"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Finish("b"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ImportMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.doneCount)
    }

    @Test
    fun `fail running task marks failed and keeps row`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Fail("a", "parse-error"))
        assertNull(h.state.runningId)
        assertEquals(1, h.state.failCount)
        assertEquals(1, h.state.tasks.size)
        assertEquals("parse-error", h.reason)
    }

    @Test
    fun `mark duplicate running task counts dup status`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.MarkDuplicate("a"))
        assertNull(h.state.runningId)
        assertEquals(1, h.state.dupCount)
        assertEquals(ImportMark.DUPLICATE, h.lastMark)
    }

    @Test
    fun `finish unknown id is rejected`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Finish("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.doneCount)
    }

    @Test
    fun `counts strictly match status tallies after mixed migrations`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"), task("b", "/p/b"), task("c", "/p/c"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Finish("a"))
        h.dispatch(ImportQueueEvent.Start("b"))
        h.dispatch(ImportQueueEvent.Fail("b", "x"))
        h.dispatch(ImportQueueEvent.Start("c"))
        h.dispatch(ImportQueueEvent.MarkDuplicate("c"))
        assertEquals(1, h.state.doneCount)
        assertEquals(1, h.state.failCount)
        assertEquals(1, h.state.dupCount)
        assertEquals(3, h.state.tasks.size)
    }

    @Test
    fun `all finished queue leaves running id null`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"), task("b", "/p/b"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Finish("a"))
        h.dispatch(ImportQueueEvent.Start("b"))
        h.dispatch(ImportQueueEvent.Finish("b"))
        assertNull(h.state.runningId)
        assertEquals(2, h.state.doneCount)
    }

    @Test
    fun `reset clears queue but keeps accumulated stats`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Finish("a"))
        h.dispatch(ImportQueueEvent.Reset)
        assertTrue(h.state.tasks.isEmpty())
        assertNull(h.state.runningId)
        assertEquals(0, h.state.doneCount)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `blank identity enqueue counts invalid`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task(" ", "/p/blank"))))
        assertEquals(1, h.stats.invalidCount)
        assertTrue(h.state.tasks.isEmpty())
    }

    @Test
    fun `start unknown id is rejected`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Start("ghost"))
        assertEquals(1, h.stats.rejectedCount)
        assertNull(h.state.runningId)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(emptyList()))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(0, snap["duplicateCount"])
        assertEquals(0, snap["preemptedCount"])
    }

    @Test
    fun `fail non running id is rejected and does not fail row`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"), task("b", "/p/b"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Fail("b", "x"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(0, h.state.failCount)
        assertEquals("a", h.state.runningId)
    }

    @Test
    fun `mark duplicate non running is rejected`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"), task("b", "/p/b"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.MarkDuplicate("b"))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ImportMark.REJECTED, h.lastMark)
        assertEquals("dup-not-running", h.lastHint)
        assertEquals(0, h.state.dupCount)
    }

    @Test
    fun `start already running stays plain with hint`() {
        val h = host()
        h.dispatch(ImportQueueEvent.Enqueue(listOf(task("a", "/p/a"))))
        h.dispatch(ImportQueueEvent.Start("a"))
        h.dispatch(ImportQueueEvent.Start("a"))
        assertEquals(ImportMark.PLAIN, h.lastMark)
        assertEquals("already-running", h.lastHint)
        assertEquals("a", h.state.runningId)
    }
}
