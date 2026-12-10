package io.legado.app.core.host.backuppanel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** backuppanel 面板装配纯 JVM 单测；纯函数入参，断言均为具体值。 */
class BackuppanelHostTest {

    private fun entry(
        id: String,
        category: BackupCategory,
        label: String,
        bytes: Int,
        skippable: Boolean,
    ) = PanelEntry(id = id, category = category, label = label, estimatedBytes = bytes, skippable = skippable)

    private fun seededHost(entries: List<PanelEntry>): BackuppanelHost {
        val host = BackuppanelHost()
        host.accept(PanelEvent.DataReady(entries))
        return host
    }

    @Test
    fun `four categories assemble totals bytes and skippable count`() {
        val host = seededHost(
            listOf(
                entry("b1", BackupCategory.Library, "书库", 120, false),
                entry("p1", BackupCategory.Progress, "阅读进度", 30, true),
                entry("k1", BackupCategory.Bookmark, "书签", 10, true),
                entry("s1", BackupCategory.Settings, "设置", 5, false),
            ),
        )
        val result = host.accept(PanelEvent.Assemble(nowMs = 1000L))
        assertEquals(PanelMark.Ok, result.mark)
        assertEquals(PanelStage.Ready, host.stage())
        assertEquals(4, result.snapshot.totalEntries)
        assertEquals(165, result.snapshot.estimatedBytes)
        assertEquals(2, result.snapshot.skippableEntries)
    }

    @Test
    fun `category counts split by source kind`() {
        val host = seededHost(
            listOf(
                entry("b1", BackupCategory.Library, "书库甲", 1, false),
                entry("b2", BackupCategory.Library, "书库乙", 2, false),
                entry("p1", BackupCategory.Progress, "进度甲", 3, false),
            ),
        )
        host.accept(PanelEvent.Assemble(nowMs = 2000L))
        assertEquals(2, host.countByCategory(BackupCategory.Library))
        assertEquals(1, host.countByCategory(BackupCategory.Progress))
        assertEquals(0, host.countByCategory(BackupCategory.Bookmark))
        assertEquals(0, host.countByCategory(BackupCategory.Settings))
    }

    @Test
    fun `skippable flag preserved on entries`() {
        val host = seededHost(listOf(entry("x", BackupCategory.Settings, "设置", 9, true)))
        val snapshot = host.accept(PanelEvent.Assemble(nowMs = 3000L)).snapshot
        assertTrue(snapshot.entries.first().skippable)
        assertEquals(1, snapshot.skippableEntries)
    }

    @Test
    fun `negative estimated bytes are skipped and degrade`() {
        val host = seededHost(
            listOf(
                entry("a", BackupCategory.Library, "正常", 40, false),
                entry("b", BackupCategory.Progress, "负体积", -5, false),
            ),
        )
        val result = host.accept(PanelEvent.Assemble(nowMs = 4000L))
        assertEquals(PanelMark.Degraded, result.mark)
        assertEquals(PanelStage.Degraded, host.stage())
        assertEquals(1, result.snapshot.totalEntries)
        assertEquals(40, result.snapshot.estimatedBytes)
        assertEquals(1, result.snapshot.invalidEntries)
    }

    @Test
    fun `blank label is skipped and degrade`() {
        val host = seededHost(
            listOf(
                entry("a", BackupCategory.Bookmark, "书签", 20, true),
                entry("b", BackupCategory.Settings, "   ", 8, false),
            ),
        )
        val result = host.accept(PanelEvent.Assemble(nowMs = 5000L))
        assertEquals(PanelMark.Degraded, result.mark)
        assertEquals(1, result.snapshot.totalEntries)
        assertEquals(1, result.snapshot.invalidEntries)
    }

    @Test
    fun `empty source assembles empty snapshot`() {
        val host = seededHost(emptyList())
        val result = host.accept(PanelEvent.Assemble(nowMs = 6000L))
        assertEquals(PanelMark.EmptySource, result.mark)
        assertEquals(PanelStage.Empty, host.stage())
        assertEquals(0, result.snapshot.totalEntries)
        assertEquals(0, result.snapshot.estimatedBytes)
    }

    @Test
    fun `all invalid entries fail`() {
        val host = seededHost(
            listOf(
                entry("a", BackupCategory.Library, "", 3, false),
                entry("b", BackupCategory.Progress, "负", -1, false),
            ),
        )
        val result = host.accept(PanelEvent.Assemble(nowMs = 7000L))
        assertEquals(PanelMark.Invalid, result.mark)
        assertEquals(PanelStage.Failed, host.stage())
        assertEquals(0, result.snapshot.totalEntries)
        assertEquals(2, result.snapshot.invalidEntries)
    }

    @Test
    fun `data ready replaces prior source list`() {
        val host = BackuppanelHost()
        host.accept(PanelEvent.DataReady(listOf(entry("old", BackupCategory.Library, "旧", 1, false))))
        host.accept(PanelEvent.DataReady(listOf(entry("new", BackupCategory.Settings, "新", 7, true))))
        val result = host.accept(PanelEvent.Assemble(nowMs = 8000L))
        assertEquals(1, result.snapshot.totalEntries)
        assertEquals(7, result.snapshot.estimatedBytes)
        assertEquals("新", result.snapshot.entries.first().label)
    }

    @Test
    fun `reset clears entries and snapshot`() {
        val host = seededHost(listOf(entry("a", BackupCategory.Library, "书库", 11, false)))
        host.accept(PanelEvent.Assemble(nowMs = 9000L))
        val result = host.accept(PanelEvent.Reset)
        assertEquals(PanelStage.Empty, host.stage())
        assertEquals(0, result.snapshot.totalEntries)
        assertEquals(0, result.snapshot.estimatedBytes)
    }

    @Test
    fun `assemble pure function matches host snapshot`() {
        val host = BackuppanelHost()
        val valid = listOf(
            entry("a", BackupCategory.Bookmark, "书签甲", 14, false),
            entry("b", BackupCategory.Bookmark, "书签乙", 16, true),
        )
        val pure = host.assemble(valid)
        assertEquals(2, pure.totalEntries)
        assertEquals(30, pure.estimatedBytes)
        assertEquals(1, pure.skippableEntries)
    }

    @Test
    fun `zero byte valid entry counts but adds no bytes`() {
        val host = seededHost(listOf(entry("z", BackupCategory.Progress, "空体积", 0, false)))
        val result = host.accept(PanelEvent.Assemble(nowMs = 10000L))
        assertEquals(1, result.snapshot.totalEntries)
        assertEquals(0, result.snapshot.estimatedBytes)
        assertEquals(PanelMark.Ok, result.mark)
    }

    @Test
    fun `stats snapshot records assembled totals`() {
        val host = seededHost(
            listOf(
                entry("a", BackupCategory.Library, "书库", 22, false),
                entry("b", BackupCategory.Progress, "进度", 11, true),
            ),
        )
        host.accept(PanelEvent.Assemble(nowMs = 11000L))
        val stats = host.stats()
        assertEquals(2, stats.totalEntries)
        assertEquals(33, stats.estimatedBytes)
        assertEquals(1, stats.skippableEntries)
        assertEquals(11000L, stats.lastAssembleMs)
    }

    @Test
    fun `invalid entry not counted in valid total`() {
        val host = seededHost(
            listOf(
                entry("a", BackupCategory.Settings, "设置", 5, false),
                entry("b", BackupCategory.Settings, "", -9, false),
            ),
        )
        val snapshot = host.accept(PanelEvent.Assemble(nowMs = 12000L)).snapshot
        assertEquals(1, snapshot.totalEntries)
        assertEquals(5, snapshot.estimatedBytes)
        assertEquals(1, snapshot.invalidEntries)
    }

    @Test
    fun `stats snapshot exposes totals by key`() {
        val host = seededHost(
            listOf(
                entry("b1", BackupCategory.Library, "书库", 120, false),
                entry("p1", BackupCategory.Progress, "阅读进度", 30, true),
                entry("k1", BackupCategory.Bookmark, "书签", 10, true),
                entry("s1", BackupCategory.Settings, "设置", 5, false),
            ),
        )
        host.accept(PanelEvent.Assemble(nowMs = 1000L))
        val snap = host.stats().snapshot()
        assertEquals(4, snap["totalEntries"])
        assertEquals(2, snap["skippableEntries"])
        assertEquals(165, snap["estimatedBytes"])
        assertEquals(0, snap["invalidEntries"])
    }

    @Test
    fun `assemble empty source yields zero totals`() {
        val pure = BackuppanelHost().assemble(emptyList())
        assertEquals(0, pure.totalEntries)
        assertEquals(0, pure.skippableEntries)
        assertEquals(0, pure.estimatedBytes)
    }
}
