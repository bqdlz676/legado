package io.legado.app.core.host.backupdiff

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** backupdiff 备份本地差异纯 JVM 单测；纯函数入参，断言均为具体值。 */
class BackupdiffHostTest {

    private fun entry(id: String, name: String, backupMs: Long, localMs: Long) =
        DiffEntry(id = id, name = name, backupMs = backupMs, localMs = localMs)

    private fun seededHost(entries: List<DiffEntry>): BackupdiffHost {
        val host = BackupdiffHost()
        host.accept(DiffEvent.DataReady(entries))
        return host
    }

    @Test
    fun `local absent entry is classified added`() {
        val host = seededHost(listOf(entry("a", "书库", 500L, 0L)))
        val result = host.accept(DiffEvent.Compare(nowMs = 1000L))
        assertEquals(DiffMark.Ok, result.mark)
        assertEquals(1, result.snapshot.added.size)
        assertEquals(0, result.snapshot.overwritten.size)
        assertEquals(0, result.snapshot.kept.size)
    }

    @Test
    fun `backup newer entry is classified overwritten`() {
        val host = seededHost(listOf(entry("a", "进度", 800L, 300L)))
        val snapshot = host.accept(DiffEvent.Compare(nowMs = 1000L)).snapshot
        assertEquals(1, snapshot.overwritten.size)
        assertEquals(0, snapshot.added.size)
    }

    @Test
    fun `equal timestamps entry is kept`() {
        val host = seededHost(listOf(entry("a", "书签", 400L, 400L)))
        val snapshot = host.accept(DiffEvent.Compare(nowMs = 1000L)).snapshot
        assertEquals(1, snapshot.kept.size)
        assertEquals(0, snapshot.conflictIds.size)
    }

    @Test
    fun `local newer entry kept and listed as conflict`() {
        val host = seededHost(listOf(entry("a", "设置", 200L, 600L)))
        val snapshot = host.accept(DiffEvent.Compare(nowMs = 1000L)).snapshot
        assertEquals(1, snapshot.kept.size)
        assertEquals(listOf("a"), snapshot.conflictIds)
    }

    @Test
    fun `mixed entries split into three lists`() {
        val host = seededHost(
            listOf(
                entry("a", "新增", 100L, 0L),
                entry("b", "覆盖", 500L, 200L),
                entry("c", "保留", 300L, 300L),
                entry("d", "冲突", 100L, 700L),
            ),
        )
        val snapshot = host.accept(DiffEvent.Compare(nowMs = 1000L)).snapshot
        assertEquals(1, snapshot.added.size)
        assertEquals(1, snapshot.overwritten.size)
        assertEquals(2, snapshot.kept.size)
        assertEquals(1, snapshot.conflictIds.size)
        assertEquals(4, snapshot.total)
    }

    @Test
    fun `empty source compare is empty stage`() {
        val host = seededHost(emptyList())
        val result = host.accept(DiffEvent.Compare(nowMs = 1000L))
        assertEquals(DiffMark.EmptySource, result.mark)
        assertEquals(DiffStage.Empty, host.stage())
        assertEquals(0, result.snapshot.total)
    }

    @Test
    fun `negative timestamp entry skipped and degrade`() {
        val host = seededHost(
            listOf(
                entry("a", "正常", 300L, 100L),
                entry("b", "负时戳", -1L, 100L),
            ),
        )
        val result = host.accept(DiffEvent.Compare(nowMs = 1000L))
        assertEquals(DiffMark.Degraded, result.mark)
        assertEquals(DiffStage.Degraded, host.stage())
        assertEquals(1, result.snapshot.total)
    }

    @Test
    fun `blank id entry is invalid`() {
        val host = seededHost(
            listOf(
                entry("a", "正常", 300L, 100L),
                entry(" ", "无名", 300L, 100L),
            ),
        )
        val result = host.accept(DiffEvent.Compare(nowMs = 1000L))
        assertEquals(DiffMark.Degraded, result.mark)
        assertEquals(1, result.snapshot.total)
    }

    @Test
    fun `all invalid entries fail`() {
        val host = seededHost(
            listOf(
                entry("", "无名", 1L, 1L),
                entry("b", "负", -2L, -3L),
            ),
        )
        val result = host.accept(DiffEvent.Compare(nowMs = 1000L))
        assertEquals(DiffMark.Invalid, result.mark)
        assertEquals(DiffStage.Failed, host.stage())
        assertEquals(0, result.snapshot.total)
    }

    @Test
    fun `classify pure function matches host snapshot`() {
        val host = BackupdiffHost()
        val valid = listOf(
            entry("x", "新增", 10L, 0L),
            entry("y", "覆盖", 90L, 40L),
        )
        val pure = host.classify(valid)
        assertEquals(2, pure.total)
        assertEquals(1, pure.added.size)
        assertEquals(1, pure.overwritten.size)
    }

    @Test
    fun `reset clears entries and snapshot`() {
        val host = seededHost(listOf(entry("a", "书库", 100L, 0L)))
        host.accept(DiffEvent.Compare(nowMs = 1000L))
        val result = host.accept(DiffEvent.Reset)
        assertEquals(DiffStage.Empty, host.stage())
        assertEquals(0, result.snapshot.total)
    }

    @Test
    fun `stats record diff counts and compare moment`() {
        val host = seededHost(
            listOf(
                entry("a", "新增", 100L, 0L),
                entry("b", "冲突", 100L, 500L),
            ),
        )
        host.accept(DiffEvent.Compare(nowMs = 2000L))
        val stats = host.stats()
        assertEquals(2, stats.total)
        assertEquals(1, stats.addedCount)
        assertEquals(1, stats.conflictCount)
        assertEquals(2000L, stats.lastCompareMs)
    }

    @Test
    fun `backup absent with local present is kept without conflict`() {
        val host = seededHost(listOf(entry("a", "本地独有", 0L, 300L)))
        val snapshot = host.accept(DiffEvent.Compare(nowMs = 1000L)).snapshot
        assertEquals(1, snapshot.kept.size)
        assertTrue(snapshot.conflictIds.isEmpty())
    }

    @Test
    fun `stats snapshot exposes per list counts by key`() {
        val host = seededHost(
            listOf(
                entry("a", "新增", 100L, 0L),
                entry("b", "覆盖", 500L, 200L),
                entry("c", "保留", 300L, 300L),
                entry("d", "冲突", 100L, 700L),
            ),
        )
        host.accept(DiffEvent.Compare(nowMs = 1000L))
        val snap = host.stats().snapshot()
        assertEquals(4, snap["total"])
        assertEquals(1, snap["addedCount"])
        assertEquals(1, snap["overwrittenCount"])
        assertEquals(2, snap["keptCount"])
        assertEquals(1, snap["conflictCount"])
    }

    @Test
    fun `classify empty source yields zero lists`() {
        val pure = BackupdiffHost().classify(emptyList())
        assertEquals(0, pure.total)
        assertTrue(pure.added.isEmpty())
        assertTrue(pure.overwritten.isEmpty())
        assertTrue(pure.kept.isEmpty())
        assertTrue(pure.conflictIds.isEmpty())
    }
}
