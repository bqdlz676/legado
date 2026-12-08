package io.legado.app.core.wire

import io.legado.app.core.badge.BadgeCapacity
import io.legado.app.core.badge.BadgeCorner
import io.legado.app.core.badge.BadgeResult
import io.legado.app.core.badge.BadgeType
import io.legado.app.core.badge.BookStateSnapshot
import io.legado.app.core.dedupe.ContentFingerprint.LibraryEntry
import io.legado.app.core.export.ExportPlanner
import io.legado.app.core.export.ExportPlanner.ExportPlanResult
import io.legado.app.core.health.LibraryHealthScan.BookChapter
import io.legado.app.core.health.LibraryHealthScan.Bookmark
import io.legado.app.core.health.LibraryHealthScan.HealthReport
import io.legado.app.core.health.LibraryHealthScan.LibraryBook
import io.legado.app.core.health.LibraryHealthScan.ReadingProgress
import io.legado.app.core.importer.ChapterSplitRules.Chapter
import io.legado.app.core.importer.ChapterSplitRules.HeadingRule
import io.legado.app.core.importer.ChapterSplitRules.SplitResult
import io.legado.app.core.port.InMemoryFilePort
import io.legado.app.core.port.ScriptedClock
import io.legado.app.core.sort.ShelfSortEntry
import io.legado.app.core.sort.ShelfSortRequest
import io.legado.app.core.sort.ShelfSortResult
import io.legado.app.core.sort.SortDirection
import io.legado.app.core.wire.CorePipelines
import io.legado.app.core.wire.CorePipelines.ImportDisplay
import io.legado.app.core.wire.CorePipelines.ImportPipelineInput
import io.legado.app.core.wire.CorePipelines.ImportWireRecord
import io.legado.app.core.wire.CorePipelines.ShelfDisplay
import io.legado.app.core.wire.CorePipelines.ShelfPipelineInput
import io.legado.app.core.wire.CorePipelines.ShelfWireRecord
import io.legado.app.core.wire.StepOutcome
import io.legado.app.core.wire.WireStep
import io.legado.app.core.zip.ArchiveImportSelector.ArchiveEntry
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CorePipelines] 两条纯函数流水线单测（纯 JVM，只用 org.junit）。覆盖正常端到端、
 * 空书库 / 零候选、全部体检失败、角标容量 0、排序键全缺、非法容量 / 非法键、切章 0 章、
 * 全部重复去重、导出名空、不安全条目、同名被顶、缝适配器直测；时钟用 [ScriptedClock]
 * 喂固定脚本，正文经 [InMemoryFilePort] 内存桩配齐。
 */
class CorePipelinesTest {

    private companion object {
        const val NOW: Long = 1_700_000_000_000L
        val ALL_CORNERS: List<BadgeCorner> = BadgeCorner.values().toList()
        val TWO_CHAPTER_TEXT = listOf(
            "第一章 风雪夜",
            "话说那大汉手提青龙偃月刀跨上赤兔马出了辕门往汜水关而去一路烟尘滚滚不见尽头",
            "第二章 故人归",
            "马蹄声近尘土飞扬众人皆静那书生推门而入携着旧日书信站在堂屋灯下等候多时",
        ).joinToString("\n")
        val DUP_BODY_LINE = "春日里桃花开满南山脚下渔夫撒网渡过烟波晚霞染红了半壁江水渔歌互答之声不绝于耳"
        val DUP_TEXT = listOf("第一章 山中客", DUP_BODY_LINE).joinToString("\n")
    }

    // ─────────────────────────── 书架流水线 ───────────────────────────

    private fun record(
        id: String, title: String, author: String, progress: Double = 0.5,
        lastOpenedAt: Long? = null, inShelf: Boolean = true, hasAnnotation: Boolean = false,
        fileMissing: Boolean = false, abandoned: Boolean = false, finished: Boolean = false,
        hasUnreadUpdate: Boolean = false,
    ): ShelfWireRecord {
        val book = LibraryBook(id, title, author, "cover-$id.jpg")
        val state = BookStateSnapshot(progress, hasUnreadUpdate, finished, abandoned, inShelf, hasAnnotation, fileMissing, lastOpenedAt)
        val entry = ShelfSortEntry(id, title, author, lastOpenedAt, lastOpenedAt, progress.toFloat(), null, false)
        return ShelfWireRecord(book, state, entry)
    }

    private fun shelfInput(
        records: List<ShelfWireRecord>,
        request: ShelfSortRequest = ShelfSortRequest("TITLE", SortDirection.ASC),
        capacity: BadgeCapacity = BadgeCapacity.default(),
        now: Long = NOW,
        bookmarks: List<Bookmark> = emptyList(),
        progress: List<ReadingProgress> = emptyList(),
    ): ShelfPipelineInput = ShelfPipelineInput(
        records = records,
        chapters = records.map { BookChapter(it.healthBook.id, "ch-${it.healthBook.id}", 1, "首章") },
        bookmarks = bookmarks,
        progress = progress,
        sortRequest = request,
        badgeCapacity = capacity,
        now = now,
    )

    @Test
    fun `正常路径体检通过角标入选排序出序列表`() {
        val records = listOf(record("b", "乙", "甲"), record("a", "甲", "乙", hasAnnotation = true))
        val outcome = CorePipelines.shelfPipeline(shelfInput(records))

        assertEquals(true, (outcome.health as StepOutcome.Ok).value is HealthReport.Valid)
        assertEquals(true, (outcome.sort as StepOutcome.Ok).value is ShelfSortResult.Sorted)
        val displayed = outcome.display as ShelfDisplay.Displayed
        assertEquals(2, displayed.books.size)
        assertEquals("b", displayed.books[0].entry.id)
        val ready = (outcome.badgeByBook.first { it.recordId == "a" }.badge as StepOutcome.Ok).value as BadgeResult.Ready
        assertTrue(ready.selected.any { it.type == BadgeType.ANNOTATION })
    }

    @Test
    fun `空书库体检空库下游仍出空但可显示描述`() {
        val outcome = CorePipelines.shelfPipeline(shelfInput(emptyList()))
        assertEquals(true, (outcome.health as StepOutcome.Ok).value is HealthReport.EmptyLibrary)
        assertEquals(true, (outcome.sort as StepOutcome.Ok).value is ShelfSortResult.EmptyShelf)
        assertEquals(0, outcome.badgeByBook.size)
        assertEquals(true, outcome.display is ShelfDisplay.Empty)
        assertTrue((outcome.display as ShelfDisplay.Empty).summary.isNotBlank())
    }

    @Test
    fun `全部体检失败问题清单原样回传流水线不中断`() {
        val records = listOf(record("a", "重复书", "张三"), record("b", "重复书", "张三"), record("c", "", "李四"))
        val input = shelfInput(
            records,
            bookmarks = listOf(Bookmark("m1", "ghost-book", "")),
            progress = listOf(ReadingProgress("a", 99, "")),
        )
        val outcome = CorePipelines.shelfPipeline(input)
        val valid = (outcome.health as StepOutcome.Ok).value as HealthReport.Valid
        assertTrue(valid.issues.size >= 3)
        assertEquals(true, outcome.display is ShelfDisplay.Displayed)
        assertEquals(3, (outcome.display as ShelfDisplay.Displayed).books.size)
    }

    @Test
    fun `角标容量为零入选为空排序照常出列表`() {
        val capacity = BadgeCapacity(maxCount = 0, corners = ALL_CORNERS)
        val outcome = CorePipelines.shelfPipeline(
            shelfInput(listOf(record("a", "甲", "乙", hasAnnotation = true, hasUnreadUpdate = true)), capacity = capacity),
        )
        val ready = (outcome.badgeByBook[0].badge as StepOutcome.Ok).value as BadgeResult.Ready
        assertEquals(0, ready.selected.size)
        assertTrue(ready.dropped.isNotEmpty())
        assertEquals(true, outcome.display is ShelfDisplay.Displayed)
    }

    @Test
    fun `排序键全缺时间书名作者均空仍出排序结果缺值落尾`() {
        val records = listOf(record("a", "", "", lastOpenedAt = null), record("b", "", "", lastOpenedAt = null))
        val request = ShelfSortRequest("LAST_READ", SortDirection.DESC)
        val outcome = CorePipelines.shelfPipeline(shelfInput(records, request = request))
        val sorted = (outcome.sort as StepOutcome.Ok).value as ShelfSortResult.Sorted
        assertEquals(2, sorted.books.size)
    }

    @Test
    fun `角标非法容量落非法容量态流水线其余步骤照常`() {
        val capacity = BadgeCapacity(maxCount = -1, corners = ALL_CORNERS)
        val outcome = CorePipelines.shelfPipeline(shelfInput(listOf(record("a", "甲", "乙")), capacity = capacity))
        assertEquals(true, (outcome.badgeByBook[0].badge as StepOutcome.Ok).value is BadgeResult.InvalidCapacity)
        assertEquals(true, outcome.display is ShelfDisplay.Displayed)
    }

    @Test
    fun `排序主键非法阻断描述保留非法键事实`() {
        val request = ShelfSortRequest("NO_SUCH_KEY", SortDirection.ASC)
        val outcome = CorePipelines.shelfPipeline(shelfInput(listOf(record("a", "甲", "乙")), request = request))
        val invalid = (outcome.sort as StepOutcome.Ok).value as ShelfSortResult.InvalidKey
        assertEquals("NO_SUCH_KEY", invalid.keyName)
        assertEquals(true, outcome.display is ShelfDisplay.Blocked)
    }

    @Test
    fun `脚本时钟喂固定时刻且流水线只回读一次时钟`() {
        val clock = ScriptedClock(listOf(NOW))
        val outcome = CorePipelines.shelfPipeline(
            shelfInput(listOf(record("a", "甲", "乙", lastOpenedAt = NOW - 1_000)), now = clock.nowMillis()),
        )
        assertEquals(1, clock.readCount)
        assertEquals(true, outcome.display is ShelfDisplay.Displayed)
    }

    // ─────────────────────────── 导入流水线 ───────────────────────────

    private fun archiveEntry(name: String, size: Long = 1024L, compressed: Long = 256L) =
        ArchiveEntry(name, size, compressed, isDirectory = false, checksum = null)

    private fun importRecord(name: String, body: String) = ImportWireRecord(archiveEntry(name), body)

    private fun importInput(
        records: List<ImportWireRecord>, bookTitle: String = "红楼梦",
        initialLibrary: List<LibraryEntry> = emptyList(),
        mode: ExportPlanner.ExportMode = ExportPlanner.ExportMode.PerChapter,
    ) = ImportPipelineInput(records, initialLibrary, mode, bookTitle)

    @Test
    fun `正常导入选择切章去重新增导出两段`() {
        val filePort = InMemoryFilePort(mapOf("红楼梦.txt" to TWO_CHAPTER_TEXT.toByteArray(Charsets.UTF_8)))
        val rawBody = filePort.readText("红楼梦.txt")
        assertNotNull(rawBody)
        val body = rawBody!!
        val outcome = CorePipelines.importPipeline(importInput(listOf(importRecord("红楼梦.txt", body))))

        assertEquals(true, (outcome.select as StepOutcome.Ok).value is SelectResult.Importable)
        assertEquals(1, outcome.splits.size)
        val split = (outcome.splits[0].split as StepOutcome.Ok).value as SplitResult.Split
        assertEquals(2, split.chapters.size)
        assertEquals(2, outcome.dedupe.size)
        assertTrue(outcome.dedupe.all { it.accepted })
        val planned = (outcome.export as StepOutcome.Ok).value as ExportPlanResult.Planned
        assertEquals(2, planned.segments.size)
        assertEquals(true, outcome.display is ImportDisplay.Planned)
    }

    @Test
    fun `空包零候选出空可显示描述`() {
        val outcome = CorePipelines.importPipeline(importInput(emptyList()))
        assertEquals(true, (outcome.select as StepOutcome.Ok).value is SelectResult.EmptyPackage)
        assertEquals(0, outcome.splits.size)
        assertEquals(true, (outcome.export as StepOutcome.Ok).value is ExportPlanResult.EmptyChapters)
        assertEquals(true, outcome.display is ImportDisplay.Empty)
    }

    @Test
    fun `无可导入条目不支持类型进丢弃留痕`() {
        val outcome = CorePipelines.importPipeline(importInput(listOf(importRecord("readme.md", "正文内容若干"))))
        assertEquals(true, (outcome.select as StepOutcome.Ok).value is SelectResult.NoImportable)
        assertEquals(0, outcome.splits.size)
        assertTrue(outcome.dropped.any { it.stage == WireStep.IMPORT_SELECT })
    }

    @Test
    fun `切章零章候选按未识别丢弃导出空章节`() {
        val prose = listOf(
            "这是一段没有任何章节标题的正文叙述描写山川景物人物心境波澜起伏跌宕绵延不绝",
            "又是一行普通正文仍然不构成任何标题候选句式零散长短不一语气平缓",
        ).joinToString("\n")
        val outcome = CorePipelines.importPipeline(importInput(listOf(importRecord("a.txt", prose))))
        assertEquals(true, (outcome.splits[0].split as StepOutcome.Ok).value is SplitResult.Unrecognized)
        assertTrue(outcome.dropped.any { it.stage == WireStep.CHAPTER_SPLIT })
        assertEquals(true, (outcome.export as StepOutcome.Ok).value is ExportPlanResult.EmptyChapters)
        assertEquals(true, outcome.display is ImportDisplay.Empty)
    }

    @Test
    fun `全部重复被去重掉导出候选为空`() {
        val library = listOf(LibraryEntry("lib-1", DUP_BODY_LINE))
        val outcome = CorePipelines.importPipeline(
            importInput(listOf(importRecord("dup.txt", DUP_TEXT)), initialLibrary = library),
        )
        assertEquals(1, outcome.dedupe.size)
        assertFalse(outcome.dedupe[0].accepted)
        assertTrue(outcome.dropped.first { it.stage == WireStep.DEDUPE }.reason.startsWith("完全重复"))
        assertEquals(true, (outcome.export as StepOutcome.Ok).value is ExportPlanResult.EmptyChapters)
        assertEquals(true, outcome.display is ImportDisplay.Empty)
    }

    @Test
    fun `导出书名缺失落阻断态保留上游原因`() {
        val outcome = CorePipelines.importPipeline(
            importInput(listOf(importRecord("红楼梦.txt", TWO_CHAPTER_TEXT)), bookTitle = "   "),
        )
        val missing = (outcome.export as StepOutcome.Ok).value as ExportPlanResult.MissingBookTitle
        assertTrue(missing.reason.isNotBlank())
        assertEquals(true, outcome.display is ImportDisplay.Blocked)
    }

    @Test
    fun `不安全条目拦下留痕安全子集照常走后续`() {
        val records = listOf(
            importRecord("../evil.txt", "恶意路径正文内容若干用于验证安全裁决"),
            importRecord("正文.txt", TWO_CHAPTER_TEXT),
        )
        val outcome = CorePipelines.importPipeline(importInput(records))
        assertEquals(true, (outcome.select as StepOutcome.Ok).value is SelectResult.ContainsUnsafe)
        assertTrue(outcome.dropped.any { it.candidate == "../evil.txt" && it.stage == WireStep.IMPORT_SELECT })
        assertEquals(1, outcome.splits.size)
        assertEquals("正文.txt", outcome.splits[0].bookName)
    }

    @Test
    fun `同名被顶条目进丢弃清单保留赢家名`() {
        val records = listOf(
            ImportWireRecord(archiveEntry("a/novel.txt", size = 100L), "甲书正文内容若干"),
            ImportWireRecord(archiveEntry("b/novel.txt", size = 200L), TWO_CHAPTER_TEXT),
        )
        val outcome = CorePipelines.importPipeline(importInput(records))
        val superseded = outcome.dropped.first { it.reason.startsWith("同名被顶") }
        assertEquals("a/novel.txt", superseded.candidate)
        assertTrue(superseded.reason.contains("b/novel.txt"))
        assertEquals(1, outcome.splits.size)
    }

    @Test
    fun `缝适配器按行区间重建章正文不含标题行`() {
        val chapter = Chapter("第一章 山中客", HeadingRule.ChapterNumber, 100, 0, 2, false, DUP_BODY_LINE.length)
        val body = CorePipelines.extractChapterBody(DUP_TEXT, chapter)
        assertEquals(DUP_BODY_LINE, body)
        assertFalse(body.contains("第一章"))
    }
}
