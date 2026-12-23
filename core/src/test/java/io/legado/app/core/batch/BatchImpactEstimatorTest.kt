package io.legado.app.core.batch

import io.legado.app.core.batch.BatchImpactEstimator.BatchOperation
import io.legado.app.core.batch.BatchImpactEstimator.BookImpact
import io.legado.app.core.batch.BatchImpactEstimator.EstimateResult
import io.legado.app.core.batch.BatchImpactEstimator.ImpactSummary
import io.legado.app.core.batch.BatchImpactEstimator.PromptLevel
import io.legado.app.core.batch.BatchImpactEstimator.SkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BatchImpactEstimator] 批量影响面预估纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：删除清附件与统计、移出书架 / 清空分组保留；仅本地唯一副本
 * 只在删除下进不可恢复清单；正在读单列提示位；重复 id 只计首条；空 id 跳过；时长饱和
 * 累加向上取整；空集合 / 全跳过落封闭分支；清单稳定排序；同输入两次一致。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class BatchImpactEstimatorTest {

    /** 构造待操作书条目；缺省在书架、无附件、在线非唯一副本、未在读未读完、未分组。 */
    private fun book(
        id: String,
        onShelf: Boolean = true,
        annotations: Int = 0,
        bookmarks: Int = 0,
        seconds: Long = 0L,
        localFile: Boolean = false,
        uniqueCopy: Boolean = false,
        reading: Boolean = false,
        finished: Boolean = false,
        groupId: String? = null,
    ): BookImpact = BookImpact(
        id = id,
        onShelf = onShelf,
        annotationCount = annotations,
        bookmarkCount = bookmarks,
        readSeconds = seconds,
        localFile = localFile,
        uniqueLocalCopy = uniqueCopy,
        reading = reading,
        finished = finished,
        groupId = groupId,
    )

    /** 从 Estimated 结论取汇总；取不到即断类型，断言直接失败。 */
    private fun summaryOf(result: EstimateResult): ImpactSummary =
        (result as EstimateResult.Estimated).summary

    @Test
    fun `空集合返回 EmptySelection 不出弹窗数据源`() {
        // 红点：空集合被当成正常预估出 0 计数汇总，本用例分支断言会红。
        val result = BatchImpactEstimator.estimate(emptyList(), BatchOperation.DELETE)
        assertTrue(result is EstimateResult.EmptySelection)
    }

    @Test
    fun `单本普通删除走普通确认并计数一本`() {
        // 红点：无风险条目被升到强提醒，或书数计数丢失，本用例级别与计数断言会红。
        val result = BatchImpactEstimator.estimate(
            listOf(book("b1", annotations = 2, bookmarks = 1, seconds = 125)),
            BatchOperation.DELETE,
        )
        val summary = summaryOf(result)
        assertEquals(1, summary.bookCount)
        assertEquals(2, summary.annotationCount)
        assertEquals(1, summary.bookmarkCount)
        assertEquals(125L, summary.readSecondsTotal)
        assertEquals(3L, summary.readMinutesTotal)
        assertEquals(PromptLevel.CONFIRM, summary.level)
        assertTrue(summary.unrecoverable.isEmpty())
        assertTrue(summary.activeReadingBooks.isEmpty())
    }

    @Test
    fun `十万本预估计数不丢且级别普通确认`() {
        // 红点：超量提前拒绝、或去重 / 截断丢条目，本用例书数断言会红。
        val books = List(BatchImpactEstimator.MAX_BOOK_COUNT) { book("b$it", seconds = 60L) }
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(BatchImpactEstimator.MAX_BOOK_COUNT, summary.bookCount)
        assertEquals(BatchImpactEstimator.MAX_BOOK_COUNT.toLong(), summary.readMinutesTotal)
        assertEquals(PromptLevel.CONFIRM, summary.level)
    }

    @Test
    fun `全部为仅本地唯一副本时禁止直接执行`() {
        // 红点：全不可恢复被降成强提醒，或不可恢复清单漏项，本用例级别与清单断言会红。
        val books = listOf(
            book("a1", localFile = true, uniqueCopy = true),
            book("a2", localFile = true, uniqueCopy = true),
            book("a3", localFile = true, uniqueCopy = true),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(3, summary.bookCount)
        assertEquals(3, summary.unrecoverable.size)
        assertEquals(PromptLevel.BLOCKED, summary.level)
    }

    @Test
    fun `部分不可恢复项强提醒且清单按 id 升序`() {
        // 红点：混入可恢复书后仍判 BLOCKED，或清单顺序错乱，本用例级别与排序断言会红。
        val books = listOf(
            book("c3", localFile = true, uniqueCopy = true),
            book("c1", localFile = true, uniqueCopy = true),
            book("c2"),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(3, summary.bookCount)
        assertEquals(2, summary.unrecoverable.size)
        assertEquals(listOf("c1", "c3"), summary.unrecoverable.map { it.bookId })
        assertEquals(PromptLevel.STRONG_WARN, summary.level)
    }

    @Test
    fun `重复 id 只计首条其余进跳过清单`() {
        // 红点：重复条目被二次计数，或跳过清单漏记 DUPLICATE_ID，本用例计数与跳过断言会红。
        val books = listOf(
            book("d1", annotations = 1),
            book("d1", annotations = 5),
            book("d2", bookmarks = 2),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(2, summary.bookCount)
        assertEquals(1, summary.annotationCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(SkipReason.DUPLICATE_ID, summary.skipped.first().reason)
        assertEquals("d1", summary.skipped.first().bookId)
    }

    @Test
    fun `空串 id 不计入影响面并标记缺失身份`() {
        // 红点：空 id 被算进书数，或跳过原因记成重复，本用例计数与原因断言会红。
        val books = listOf(book(""), book("e1", annotations = 1))
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(1, summary.bookCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(SkipReason.BLANK_ID, summary.skipped.first().reason)
    }

    @Test
    fun `时长接近 Long 上限饱和累加不抛异常`() {
        // 红点：累加溢出取模或抛异常，本用例钳顶断言会红。
        val nearMax = Long.MAX_VALUE - 10L
        val books = listOf(
            book("f1", seconds = nearMax),
            book("f2", seconds = 20L),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(Long.MAX_VALUE, summary.readSecondsTotal)
        assertEquals(Long.MAX_VALUE, summary.readMinutesTotal)
    }

    @Test
    fun `清空分组统计被清空的分组个数未分组不计`() {
        // 红点：未分组条目被计入分组数，或同组重复计数，本用例分组数断言会红。
        val books = listOf(
            book("g1", groupId = "古典"),
            book("g2", groupId = "古典"),
            book("g3", groupId = "诗词"),
            book("g4", groupId = null),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.CLEAR_GROUP)
        val summary = summaryOf(result)
        assertEquals(3, summary.bookCount)
        assertEquals(2, summary.affectedGroupCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(SkipReason.NOT_IN_GROUP, summary.skipped.first().reason)
    }

    @Test
    fun `清空分组选择为空落 EmptySelection`() {
        // 红点：空选择出零分组汇总，本用例分支断言会红。
        val result = BatchImpactEstimator.estimate(emptyList(), BatchOperation.CLEAR_GROUP)
        assertTrue(result is EstimateResult.EmptySelection)
    }

    @Test
    fun `正在读的书进单独提示位并升级强提醒`() {
        // 红点：在读书混进不可恢复清单，或级别停在普通确认，本用例清单与级别断言会红。
        val books = listOf(
            book("h1", reading = true),
            book("h2", finished = true),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(listOf("h1"), summary.activeReadingBooks)
        assertTrue(summary.unrecoverable.isEmpty())
        assertEquals(PromptLevel.STRONG_WARN, summary.level)
    }

    @Test
    fun `移出书架跳过不在书架的书`() {
        // 红点：不在书架条目被计入移出数量，或跳过原因记错，本用例计数与原因断言会红。
        val books = listOf(
            book("i1", onShelf = true),
            book("i2", onShelf = false),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.REMOVE_FROM_SHELF)
        val summary = summaryOf(result)
        assertEquals(1, summary.bookCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(SkipReason.NOT_ON_SHELF, summary.skipped.first().reason)
    }

    @Test
    fun `移出书架保留附件与统计计数为零`() {
        // 红点：移出书架把批注 / 书签 / 时长也算进清除量，本用例零值断言会红。
        val books = listOf(book("j1", annotations = 4, bookmarks = 3, seconds = 300L))
        val result = BatchImpactEstimator.estimate(books, BatchOperation.REMOVE_FROM_SHELF)
        val summary = summaryOf(result)
        assertEquals(1, summary.bookCount)
        assertEquals(0, summary.annotationCount)
        assertEquals(0, summary.bookmarkCount)
        assertEquals(0L, summary.readSecondsTotal)
        assertEquals(PromptLevel.CONFIRM, summary.level)
    }

    @Test
    fun `已读完的书删除仍计入影响面`() {
        // 红点：已读完书被单独剔除，本用例书数与附件计数断言会红。
        val books = listOf(book("k1", finished = true, annotations = 2, bookmarks = 1))
        val result = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val summary = summaryOf(result)
        assertEquals(1, summary.bookCount)
        assertEquals(2, summary.annotationCount)
        assertEquals(1, summary.bookmarkCount)
    }

    @Test
    fun `跳过清单按原因权重与 id 稳定排序`() {
        // 红点：跳过清单按输入顺序裸排，本用例顺序断言会红。
        val books = listOf(
            book("m2", groupId = null),
            book(""),
            book("m1", groupId = null),
            book("m1"),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.CLEAR_GROUP)
        // 四条全部未过准入闸（空 id / 重复 / 不在组），落 AllSkipped 分支，跳过清单在其 skipped 上。
        val allSkipped = result as EstimateResult.AllSkipped
        val reasons = allSkipped.skipped.map { it.reason }
        assertEquals(
            listOf(SkipReason.BLANK_ID, SkipReason.DUPLICATE_ID, SkipReason.NOT_IN_GROUP, SkipReason.NOT_IN_GROUP),
            reasons,
        )
        assertEquals(listOf("m1", "m2"), allSkipped.skipped.filter { it.reason == SkipReason.NOT_IN_GROUP }.map { it.bookId })
    }

    @Test
    fun `同输入两次预估逐字段一致`() {
        // 红点：预估依赖随机序 / 时钟等不稳定源，两次汇总不等，本用例相等断言会红。
        val books = listOf(
            book("n1", annotations = 1, bookmarks = 2, seconds = 90L, localFile = true, uniqueCopy = true),
            book("n2", reading = true, groupId = "史部"),
        )
        val first = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        val second = BatchImpactEstimator.estimate(books, BatchOperation.DELETE)
        assertEquals(summaryOf(first), summaryOf(second))
    }

    @Test
    fun `清空分组保留附件与统计只动分组归属`() {
        // 红点：清空分组误清附件 / 时长，本用例保留计数断言会红。
        val books = listOf(book("o1", annotations = 3, bookmarks = 4, seconds = 600L, groupId = "集部"))
        val result = BatchImpactEstimator.estimate(books, BatchOperation.CLEAR_GROUP)
        val summary = summaryOf(result)
        assertEquals(1, summary.bookCount)
        assertEquals(0, summary.annotationCount)
        assertEquals(0, summary.bookmarkCount)
        assertEquals(0L, summary.readSecondsTotal)
        assertEquals(1, summary.affectedGroupCount)
    }

    @Test
    fun `移出书架下仅本地副本不报不可恢复`() {
        // 红点：非删除操作也把本地副本拎进不可恢复清单，本用例空清单断言会红。
        val books = listOf(book("p1", localFile = true, uniqueCopy = true))
        val result = BatchImpactEstimator.estimate(books, BatchOperation.REMOVE_FROM_SHELF)
        val summary = summaryOf(result)
        assertTrue(summary.unrecoverable.isEmpty())
        assertEquals(PromptLevel.CONFIRM, summary.level)
    }

    @Test
    fun `全部条目被跳过落 AllSkipped 分支并留痕原因`() {
        // 红点：全跳过被当成正常空汇总 Estimated，本用例分支与跳过清单断言会红。
        val books = listOf(
            book("q1", onShelf = false),
            book("q2", onShelf = false),
        )
        val result = BatchImpactEstimator.estimate(books, BatchOperation.REMOVE_FROM_SHELF)
        assertTrue(result is EstimateResult.AllSkipped)
        val allSkipped = result as EstimateResult.AllSkipped
        assertEquals(2, allSkipped.skipped.size)
        assertTrue(allSkipped.skipped.all { it.reason == SkipReason.NOT_ON_SHELF })
    }
}
