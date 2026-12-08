package io.legado.app.core.host.backupprogress

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** backupprogress 恢复进度映射纯 JVM 单测；纯函数入参，断言均为具体值。 */
class BackupprogressHostTest {

    private fun item(name: String) = ProgressItem(id = name, name = name)

    private fun seededHost(names: List<String>): BackupprogressHost {
        val host = BackupprogressHost()
        host.accept(ProgressEvent.Load(names.map { item(it) }))
        return host
    }

    @Test
    fun `load starts at index zero with zero percent`() {
        val host = seededHost(listOf("书库", "进度", "书签"))
        assertEquals(ProgressStage.Ready, host.stage())
        assertEquals(3, host.snapshot().total)
        assertEquals(0, host.snapshot().index)
        assertEquals(0, host.snapshot().percent)
        assertEquals("书库", host.snapshot().currentName)
        assertFalse(host.snapshot().done)
    }

    @Test
    fun `advance to middle maps integer percent`() {
        val host = seededHost(listOf("甲", "乙", "丙", "丁"))
        val result = host.accept(ProgressEvent.Advance(step = 1, nowMs = 1000L))
        assertEquals(1, result.snapshot.index)
        assertEquals(25, result.snapshot.percent)
        assertEquals("乙", result.snapshot.currentName)
    }

    @Test
    fun `seek last item reports done at percent one hundred`() {
        val host = seededHost(listOf("甲", "乙", "丙"))
        val result = host.accept(ProgressEvent.Seek(index = 2, nowMs = 1000L))
        assertEquals(2, result.snapshot.index)
        assertEquals(100, result.snapshot.percent)
        assertTrue(result.snapshot.done)
    }

    @Test
    fun `negative seek clamps to zero`() {
        val host = seededHost(listOf("甲", "乙"))
        val result = host.accept(ProgressEvent.Seek(index = -5, nowMs = 1000L))
        assertEquals(ProgressMark.OutOfRange, result.mark)
        assertEquals(ProgressStage.Degraded, host.stage())
        assertEquals(0, result.snapshot.index)
        assertEquals(0, result.snapshot.percent)
    }

    @Test
    fun `seek beyond total clamps to last item`() {
        val host = seededHost(listOf("甲", "乙", "丙"))
        val result = host.accept(ProgressEvent.Seek(index = 9, nowMs = 1000L))
        assertEquals(ProgressMark.OutOfRange, result.mark)
        assertEquals(2, result.snapshot.index)
        assertEquals(100, result.snapshot.percent)
    }

    @Test
    fun `advance overshoot clamps to last item`() {
        val host = seededHost(listOf("甲", "乙"))
        val result = host.accept(ProgressEvent.Advance(step = 8, nowMs = 1000L))
        assertEquals(1, result.snapshot.index)
        assertEquals(100, result.snapshot.percent)
        assertTrue(result.snapshot.done)
    }

    @Test
    fun `empty load is empty stage`() {
        val host = seededHost(emptyList())
        assertEquals(ProgressStage.Empty, host.stage())
        assertEquals(0, host.snapshot().total)
        assertEquals("", host.snapshot().currentName)
    }

    @Test
    fun `advance on empty source stays empty`() {
        val host = BackupprogressHost()
        val result = host.accept(ProgressEvent.Advance(step = 1, nowMs = 1000L))
        assertEquals(ProgressMark.EmptySource, result.mark)
        assertEquals(ProgressStage.Empty, host.stage())
        assertEquals(0, result.snapshot.percent)
    }

    @Test
    fun `reset clears items and snapshot`() {
        val host = seededHost(listOf("甲", "乙"))
        host.accept(ProgressEvent.Seek(index = 1, nowMs = 1000L))
        val result = host.accept(ProgressEvent.Reset)
        assertEquals(ProgressStage.Empty, host.stage())
        assertEquals(0, result.snapshot.total)
        assertEquals(0, result.snapshot.percent)
    }

    @Test
    fun `percent integer division stays within bounds`() {
        val host = BackupprogressHost()
        assertEquals(0, host.percentAt(0, 4))
        assertEquals(25, host.percentAt(1, 4))
        assertEquals(50, host.percentAt(2, 4))
        assertEquals(100, host.percentAt(3, 4))
    }

    @Test
    fun `single item completes at once`() {
        val host = seededHost(listOf("孤本"))
        val snapshot = host.snapshot()
        assertEquals(1, snapshot.total)
        assertEquals(100, snapshot.percent)
        assertTrue(snapshot.done)
    }

    @Test
    fun `negative advance backward clamps to zero`() {
        val host = seededHost(listOf("甲", "乙", "丙"))
        host.accept(ProgressEvent.Seek(index = 2, nowMs = 1000L))
        val result = host.accept(ProgressEvent.Advance(step = -5, nowMs = 2000L))
        assertEquals(0, result.snapshot.index)
        assertEquals(0, result.snapshot.percent)
    }

    @Test
    fun `stats record last index percent and tick moment`() {
        val host = seededHost(listOf("甲", "乙", "丙", "丁"))
        host.accept(ProgressEvent.Advance(step = 2, nowMs = 3000L))
        val stats = host.stats()
        assertEquals(4, stats.totalItems)
        assertEquals(2, stats.lastIndex)
        assertEquals(50, stats.lastPercent)
        assertEquals(3000L, stats.lastTickMs)
    }

    @Test
    fun `current name follows seeked item`() {
        val host = seededHost(listOf("甲", "乙", "丙"))
        host.accept(ProgressEvent.Seek(index = 1, nowMs = 1000L))
        assertEquals("乙", host.snapshot().currentName)
        host.accept(ProgressEvent.Seek(index = 2, nowMs = 1000L))
        assertEquals("丙", host.snapshot().currentName)
    }

    @Test
    fun `stats snapshot exposes total index percent by key`() {
        val host = seededHost(listOf("甲", "乙", "丙", "丁"))
        host.accept(ProgressEvent.Advance(step = 2, nowMs = 3000L))
        val snap = host.stats().snapshot()
        assertEquals(4, snap["totalItems"])
        assertEquals(2, snap["lastIndex"])
        assertEquals(50, snap["lastPercent"])
    }

    @Test
    fun `percentAt non positive total returns zero`() {
        val host = BackupprogressHost()
        assertEquals(0, host.percentAt(0, 0))
        assertEquals(0, host.percentAt(-1, 4))
    }
}
