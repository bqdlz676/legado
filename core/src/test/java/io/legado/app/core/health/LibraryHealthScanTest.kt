package io.legado.app.core.health

import io.legado.app.core.health.LibraryHealthScan.BookChapter
import io.legado.app.core.health.LibraryHealthScan.Bookmark
import io.legado.app.core.health.LibraryHealthScan.HealthReport
import io.legado.app.core.health.LibraryHealthScan.LibraryBook
import io.legado.app.core.health.LibraryHealthScan.LibrarySnapshot
import io.legado.app.core.health.LibraryHealthScan.ProblemCode
import io.legado.app.core.health.LibraryHealthScan.ReadingProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LibraryHealthScan] 书库数据体检纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：同书名同作者判重复、同书名异作者仅提示；空书名 / 零章书 /
 * 孤儿书签 / 进度越界 / 进度指向缺章 / 无封面 / 章序号断档逐类各一条；空书库、超量拒绝、
 * id 冲突三边界态各一条；id 空串计入问题不中断；清单按严重级 → 问题码 → id 稳定排序；
 * 同输入两次一致；id 超 20 截断但总数记全量。每条用例标注「改坏哪条生产规则会让它红」。
 */
class LibraryHealthScanTest {

    /** 构造书条目；封面默认非空，便于单类问题隔离。 */
    private fun book(id: String, title: String, author: String, cover: String = "cover/$id.jpg"):
        LibraryBook = LibraryBook(id, title, author, cover)

    /** 构造章节条目。 */
    private fun chapter(bookId: String, chapterId: String, index: Int, title: String = "第${index}章"):
        BookChapter = BookChapter(bookId, chapterId, index, title)

    /** 构造书签条目。 */
    private fun mark(markId: String, bookId: String, chapterId: String): Bookmark =
        Bookmark(markId, bookId, chapterId)

    /** 构造进度条目。 */
    private fun progress(bookId: String, index: Int, chapterId: String = ""): ReadingProgress =
        ReadingProgress(bookId, index, chapterId)

    /** 拼快照；四类记录缺省为空列表。 */
    private fun snapshot(
        books: List<LibraryBook>,
        chapters: List<BookChapter> = emptyList(),
        bookmarks: List<Bookmark> = emptyList(),
        progress: List<ReadingProgress> = emptyList(),
    ): LibrarySnapshot = LibrarySnapshot(books, chapters, bookmarks, progress)

    /** 从 Valid 结论按问题码取单条问题；取不到即断空，断言直接失败。 */
    private fun issueOf(report: HealthReport, code: ProblemCode) =
        (report as HealthReport.Valid).issues.first { it.code == code }

    @Test
    fun `同书名同作者两条判重复书并回传两个 id`() {
        // 红点：归组口径放宽成只看书名，或丢 id / 总数，本用例码与 id 断言会红。
        val books = listOf(
            book("b1", "三国演义", "罗贯中"),
            book("b2", "三国演义", "罗贯中"),
        )
        val report = LibraryHealthScan.scan(snapshot(books))
        assertEquals(true, report is HealthReport.Valid)
        val issue = issueOf(report, ProblemCode.DUP_BOOK)
        assertEquals(ProblemCode.DUP_BOOK, issue.code)
        assertEquals(2, issue.totalCount)
        assertEquals(listOf("b1", "b2"), issue.ids)
    }

    @Test
    fun `同书名不同作者只记同名异作者提示不报重复`() {
        // 红点：把异作者也归进 DUP_BOOK，或漏记 SAME_NAME_DIFF_AUTHOR，本用例码集合断言会红。
        val books = listOf(
            book("b1", "聊斋", "蒲松龄"),
            book("b2", "聊斋", "其他人"),
        )
        val report = LibraryHealthScan.scan(snapshot(books))
        assertEquals(true, report is HealthReport.Valid)
        val codes = (report as HealthReport.Valid).issues.map { it.code }
        assertEquals(true, codes.contains(ProblemCode.SAME_NAME_DIFF_AUTHOR))
        assertEquals(true, !codes.contains(ProblemCode.DUP_BOOK))
        val issue = issueOf(report, ProblemCode.SAME_NAME_DIFF_AUTHOR)
        assertEquals(2, issue.totalCount)
    }

    @Test
    fun `书名为空白判空书名问题`() {
        // 红点：trim 口径丢失，空白书名被当正常书，EMPTY_TITLE 断不出来。
        val books = listOf(book("b1", "   ", "无名氏"))
        val report = LibraryHealthScan.scan(snapshot(books))
        val issue = issueOf(report, ProblemCode.EMPTY_TITLE)
        assertEquals(listOf("b1"), issue.ids)
        assertEquals(1, issue.totalCount)
    }

    @Test
    fun `有书无章节条目判零章书`() {
        // 红点：章节归属统计错把别书章节算进来，零章书会漏报。
        val books = listOf(book("b1", "孤本书", "作者甲"))
        val report = LibraryHealthScan.scan(snapshot(books))
        val issue = issueOf(report, ProblemCode.ZERO_CHAPTER_BOOK)
        assertEquals(listOf("b1"), issue.ids)
    }

    @Test
    fun `书签指向已失书判孤儿书签`() {
        // 红点：书存在性集合建错，失书书签被误判有效。
        val books = listOf(book("b1", "在册书", "作者甲"))
        val bookmarks = listOf(mark("m1", "b-missing", "c1"))
        val report = LibraryHealthScan.scan(snapshot(books, bookmarks = bookmarks))
        val issue = issueOf(report, ProblemCode.ORPHAN_BOOKMARK)
        assertEquals(listOf("m1"), issue.ids)
    }

    @Test
    fun `书签指向已失章也判孤儿书签`() {
        // 红点：章节存在性只查书不查章，失章书签会漏报。
        val books = listOf(book("b1", "在册书", "作者甲"))
        val chapters = listOf(chapter("b1", "c1", 1))
        val bookmarks = listOf(mark("m1", "b1", "c-missing"))
        val report = LibraryHealthScan.scan(snapshot(books, chapters, bookmarks))
        val issue = issueOf(report, ProblemCode.ORPHAN_BOOKMARK)
        assertEquals(listOf("m1"), issue.ids)
    }

    @Test
    fun `进度章序号大于章数判进度越界阻断级`() {
        // 红点：越界上下界判反，或严重级挂错，PROGRESS_OUT_OF_RANGE 级别断言会红。
        val books = listOf(book("b1", "在册书", "作者甲"))
        val chapters = listOf(chapter("b1", "c1", 1), chapter("b1", "c2", 2))
        val progresses = listOf(progress("b1", 9))
        val report = LibraryHealthScan.scan(snapshot(books, chapters, progress = progresses))
        val issue = issueOf(report, ProblemCode.PROGRESS_OUT_OF_RANGE)
        assertEquals(LibraryHealthScan.Severity.BLOCKING, issue.severity)
        assertEquals(listOf("b1"), issue.ids)
    }

    @Test
    fun `进度序号在内但 chapterId 对不上判指向缺章`() {
        // 红点：缺章判定放宽成只看序号，错配 chapterId 会漏报。
        val books = listOf(book("b1", "在册书", "作者甲"))
        val chapters = listOf(chapter("b1", "c1", 1), chapter("b1", "c2", 2))
        val progresses = listOf(progress("b1", 1, "c-missing"))
        val report = LibraryHealthScan.scan(snapshot(books, chapters, progress = progresses))
        val issue = issueOf(report, ProblemCode.PROGRESS_MISSING_CHAPTER)
        assertEquals(listOf("b1"), issue.ids)
        val codes = (report as HealthReport.Valid).issues.map { it.code }
        assertEquals(true, !codes.contains(ProblemCode.PROGRESS_OUT_OF_RANGE))
    }

    @Test
    fun `封面地址空白判无封面提示级`() {
        // 红点：无封面被抬成严重级，或空白封面漏判，级别 / 码断言会红。
        val books = listOf(book("b1", "在册书", "作者甲", cover = ""))
        val report = LibraryHealthScan.scan(snapshot(books))
        val issue = issueOf(report, ProblemCode.NO_COVER)
        assertEquals(LibraryHealthScan.Severity.NOTICE, issue.severity)
        assertEquals(listOf("b1"), issue.ids)
    }

    @Test
    fun `章序号断档连续缺号合并成区间`() {
        // 红点：缺口不合并逐号罗列，或区间端点算错，明细串断言会红。
        val books = listOf(book("b1", "在册书", "作者甲"))
        val chapters = listOf(
            chapter("b1", "c1", 1),
            chapter("b1", "c5", 5),
            chapter("b1", "c7", 7),
        )
        val report = LibraryHealthScan.scan(snapshot(books, chapters))
        val issue = issueOf(report, ProblemCode.CHAPTER_INDEX_GAP)
        assertEquals(listOf("b1"), issue.ids)
        assertEquals(true, issue.detail.contains("2-4"))
        assertEquals(true, issue.detail.contains("6"))
    }

    @Test
    fun `书库为空落空书库态不进入逐项扫描`() {
        // 红点：空库被当成 Valid 空清单，边界分支漏成空白态。
        val report = LibraryHealthScan.scan(snapshot(emptyList()))
        assertEquals(true, report is HealthReport.EmptyLibrary)
        assertEquals(true, (report as HealthReport.EmptyLibrary).reason.isNotBlank())
    }

    @Test
    fun `记录主键空串记 id 缺失且不中断其余扫描`() {
        // 红点：遇到空 id 直接中断或抛错，后续零章书问题就扫不出来。
        val books = listOf(
            book("", "无名书", "作者甲"),
            book("b2", "另一本", "作者乙"),
        )
        val report = LibraryHealthScan.scan(snapshot(books))
        assertEquals(true, report is HealthReport.Valid)
        val missing = issueOf(report, ProblemCode.MISSING_ID)
        assertEquals(1, missing.totalCount)
        assertEquals(true, missing.ids.first().startsWith("book#"))
        // 空 id 不中断：第二本无章节，零章书问题仍应报出。
        val zero = issueOf(report, ProblemCode.ZERO_CHAPTER_BOOK)
        assertEquals(listOf("b2"), zero.ids)
    }

    @Test
    fun `书数超上限落超量拒绝态`() {
        // 红点：上限比较符写反，或超量仍进逐条扫描，Overflow 分支断不出来。
        val tooMany = (0..LibraryHealthScan.MAX_BOOK_COUNT).map {
            book("b$it", "在册书$it", "作者甲")
        }
        val report = LibraryHealthScan.scan(snapshot(tooMany))
        assertEquals(true, report is HealthReport.Overflow)
        assertEquals(LibraryHealthScan.MAX_BOOK_COUNT + 1, (report as HealthReport.Overflow).bookCount)
    }

    @Test
    fun `同一非空书 id 出现两次落 id 冲突态`() {
        // 红点：冲突检测漏建计数，重复 id 被放行进逐项扫描。
        val books = listOf(
            book("dup", "书甲", "作者甲"),
            book("dup", "书乙", "作者乙"),
        )
        val report = LibraryHealthScan.scan(snapshot(books))
        assertEquals(true, report is HealthReport.IdConflict)
        assertEquals(listOf("dup"), (report as HealthReport.IdConflict).conflictingIds)
    }

    @Test
    fun `问题清单按严重级问题码 id 稳定排序`() {
        // 红点：排序键缺一级，跨级别 / 跨码的两条问题顺序会飘。
        val books = listOf(
            book("b1", "重复甲", "同作者"),
            book("b2", "重复甲", "同作者"),
            book("b3", "无封面书", "作者丙", cover = ""),
        )
        val chapters = listOf(chapter("b1", "c1", 1))
        val progresses = listOf(progress("b1", 9))
        val report = LibraryHealthScan.scan(snapshot(books, chapters, progress = progresses))
        val codes = (report as HealthReport.Valid).issues.map { it.code }
        assertEquals(ProblemCode.PROGRESS_OUT_OF_RANGE, codes.first())
        assertEquals(ProblemCode.DUP_BOOK, codes[1])
        assertEquals(ProblemCode.NO_COVER, codes.last())
    }

    @Test
    fun `同一快照扫描两次结论逐位一致确定性`() {
        // 红点：结论里混入时钟 / 哈希随机序，两次扫描的问题清单会不等。
        val books = listOf(
            book("b1", "重复甲", "同作者"),
            book("b2", "重复甲", "同作者"),
            book("b3", "无封面书", "作者丙", cover = ""),
        )
        val chapters = listOf(chapter("b1", "c1", 1), chapter("b1", "c3", 3))
        val first = LibraryHealthScan.scan(snapshot(books, chapters))
        val second = LibraryHealthScan.scan(snapshot(books, chapters))
        assertEquals(first, second)
    }

    @Test
    fun `单条问题涉及 id 超二十截断但总数记全量`() {
        // 红点：截断长度与总数口径不一致，回源清单会丢规模。
        val books = (1..21).map { book("b$it", "重复甲", "同作者") }
        val report = LibraryHealthScan.scan(snapshot(books))
        val issue = issueOf(report, ProblemCode.DUP_BOOK)
        assertEquals(LibraryHealthScan.MAX_IDS_PER_ISSUE, issue.ids.size)
        assertEquals(21, issue.totalCount)
    }

    @Test
    fun `干净快照 Valid 且问题清单为空`() {
        // 红点：误报规则把正常书判成问题，空清单断言会红。
        val books = listOf(book("b1", "在册书", "作者甲"))
        val chapters = listOf(chapter("b1", "c1", 1))
        val bookmarks = listOf(mark("m1", "b1", "c1"))
        val progresses = listOf(progress("b1", 1, "c1"))
        val report = LibraryHealthScan.scan(snapshot(books, chapters, bookmarks, progresses))
        assertEquals(true, report is HealthReport.Valid)
        assertEquals(0, (report as HealthReport.Valid).issues.size)
    }

    @Test
    fun `进度章序号小于一起算判进度越界`() {
        val books = listOf(book("b1", "在册书", "作者甲"))
        val chapters = listOf(chapter("b1", "c1", 1), chapter("b1", "c2", 2))
        val progresses = listOf(progress("b1", 0))
        val report = LibraryHealthScan.scan(snapshot(books, chapters, progress = progresses))
        val issue = issueOf(report, ProblemCode.PROGRESS_OUT_OF_RANGE)
        assertEquals(listOf("b1"), issue.ids)
    }

    @Test
    fun `单缺号章节断档明细记单号`() {
        val books = listOf(book("b1", "在册书", "作者甲"))
        val chapters = listOf(chapter("b1", "c1", 1), chapter("b1", "c3", 3))
        val report = LibraryHealthScan.scan(snapshot(books, chapters))
        val issue = issueOf(report, ProblemCode.CHAPTER_INDEX_GAP)
        assertTrue(issue.detail.contains("2"))
        assertFalse(issue.detail.contains("2-"))
    }

    @Test
    fun `进度指向已失书计入指向缺章而不是越界`() {
        // 红点：失书进度被错判越界，或漏报，码归属断言会红。
        val books = listOf(book("b1", "在册书", "作者甲"))
        val progresses = listOf(progress("b-missing", 1))
        val report = LibraryHealthScan.scan(snapshot(books, progress = progresses))
        val codes = (report as HealthReport.Valid).issues.map { it.code }
        assertEquals(true, codes.contains(ProblemCode.PROGRESS_MISSING_CHAPTER))
        assertEquals(true, !codes.contains(ProblemCode.PROGRESS_OUT_OF_RANGE))
    }
}
