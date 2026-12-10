package io.legado.app.core.dedupe

import io.legado.app.core.dedupe.DuplicateBookMergeArbiter.DuplicateBookCandidate
import io.legado.app.core.dedupe.DuplicateBookMergeArbiter.MergePlan
import io.legado.app.core.dedupe.DuplicateBookMergeArbiter.MergeVerdict
import io.legado.app.core.dedupe.DuplicateBookMergeArbiter.RetainPreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DuplicateBookMergeArbiter] 重复书合并裁决纯函数单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：偏好三档择优；进度取最大留痕、书签 / 摘录取和、标签并集去重、
 * 分组冲突待定、最近阅读取最新；指纹不同拒合并；空组 / 单本 / id 重复不产动作；
 * 偏好缺失 / 字段非法落不可受理；高进度双向书签触发放弃建议；回滚快照留存被并本完整记录。
 */
class DuplicateBookMergeArbiterTest {

    /** 构造候选书；缺省字段合法，各用例只覆盖本条关心的维度。 */
    private fun book(
        id: String, fingerprint: String = "fp-same", wordCount: Long = 1000L,
        chapterCount: Int = 10, lastReadTime: Long = 0L, progress: Float = 0f,
        bookmarkCount: Int = 0, excerptCount: Int = 0, tags: Set<String> = emptySet(),
        group: String? = null, filePath: String = "/books/$id.txt",
        isLocalFile: Boolean = true, coverRef: String? = null,
    ) = DuplicateBookCandidate(id, fingerprint, wordCount, chapterCount, lastReadTime,
        progress, bookmarkCount, excerptCount, tags, group, filePath, isLocalFile, coverRef)

    /** 从可合并 / 需确认结论取计划；其余结论直接断言类型。 */
    private fun planOf(verdict: MergeVerdict): MergePlan = when (verdict) {
        is MergeVerdict.Mergeable -> verdict.plan
        is MergeVerdict.NeedsConfirmation -> verdict.plan
        else -> throw AssertionError("期望可合并或需确认，实际：${verdict::class.simpleName}")
    }

    @Test
    fun `空组落数据不足且不产合并计划`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(emptyList(), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.InsufficientData)
    }

    @Test
    fun `单本组不产生任何合并动作`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(listOf(book("b-1")), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.InsufficientData)
        assertTrue((verdict as MergeVerdict.InsufficientData).reason.contains("b-1"))
    }

    @Test
    fun `偏好缺失落不可受理`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(listOf(book("b-1"), book("b-2")), null)
        assertTrue(verdict is MergeVerdict.Unacceptable)
        assertTrue((verdict as MergeVerdict.Unacceptable).reason.contains("偏好"))
    }

    @Test
    fun `组内标识重复落数据不足`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("dup"), book("dup", lastReadTime = 9L)), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.InsufficientData)
        assertTrue((verdict as MergeVerdict.InsufficientData).reason.contains("dup"))
    }

    @Test
    fun `指纹不同落不可合并并列出不一致标识`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", fingerprint = "fp-a"), book("b-2", fingerprint = "fp-b")),
            RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.NotMergeable)
        assertEquals(listOf("b-2"), (verdict as MergeVerdict.NotMergeable).mismatchedIds)
    }

    @Test
    fun `偏好最新阅读保留时间戳最大者`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-old", lastReadTime = 100L), book("b-new", lastReadTime = 900L)),
            RetainPreference.LATEST_READ)
        val plan = planOf(verdict)
        assertEquals("b-new", plan.retainedId)
        assertEquals(listOf("b-old"), plan.absorbedIds)
    }

    @Test
    fun `偏好进度领先保留进度最大者`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-slow", progress = 0.2f), book("b-far", progress = 0.7f)),
            RetainPreference.EARLIEST_PROGRESS)
        assertEquals("b-far", planOf(verdict).retainedId)
    }

    @Test
    fun `偏好体量最大保留字数最多者`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-short", wordCount = 800L), book("b-long", wordCount = 8000L)),
            RetainPreference.LARGEST_FILE)
        val plan = planOf(verdict)
        assertEquals("b-long", plan.retainedId)
        assertEquals(8000L, plan.merged.wordCount)
    }

    @Test
    fun `进度取最大并留痕来源书`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-ret", progress = 0.3f, lastReadTime = 10L),
                book("b-far", progress = 0.85f, lastReadTime = 20L)),
            RetainPreference.LATEST_READ)
        val merged = planOf(verdict).merged
        assertEquals(0.85f, merged.progress, 1e-6f)
        assertEquals("b-far", merged.progressSourceId)
    }

    @Test
    fun `书签计数两本求和不丢书签`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", bookmarkCount = 3), book("b-2", bookmarkCount = 5)),
            RetainPreference.LATEST_READ)
        assertEquals(8, planOf(verdict).merged.bookmarkCount)
    }

    @Test
    fun `摘录计数两本求和`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", excerptCount = 4), book("b-2", excerptCount = 6)),
            RetainPreference.LATEST_READ)
        assertEquals(10, planOf(verdict).merged.excerptCount)
    }

    @Test
    fun `标签取并集保序去重不丢标签`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", tags = setOf("左传", "史部")),
                book("b-2", tags = setOf("史部", "编年"))),
            RetainPreference.LATEST_READ)
        assertEquals(setOf("左传", "史部", "编年"), planOf(verdict).merged.tags)
    }

    @Test
    fun `标签都为空归并标签集为空`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1"), book("b-2")), RetainPreference.LATEST_READ)
        assertTrue(planOf(verdict).merged.tags.isEmpty())
    }

    @Test
    fun `分组不一致列待定并产出分组冲突`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", group = "史部"), book("b-2", group = "集部")),
            RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.NeedsConfirmation)
        val plan = planOf(verdict)
        assertNull(plan.merged.group)
        val groupConflicts = plan.conflicts.filter { it.field == DuplicateBookMergeArbiter.FIELD_GROUP }
        assertEquals(1, groupConflicts.size)
        assertEquals("史部", groupConflicts.first().leftValue)
        assertEquals("集部", groupConflicts.first().rightValue)
    }

    @Test
    fun `分组一致不产分组冲突`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", group = "史部"), book("b-2", group = "史部")),
            RetainPreference.LATEST_READ)
        val plan = planOf(verdict)
        assertEquals("史部", plan.merged.group)
        assertFalse(plan.conflicts.any { it.field == DuplicateBookMergeArbiter.FIELD_GROUP })
    }

    @Test
    fun `最近阅读取时间戳最新者`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", lastReadTime = 300L), book("b-2", lastReadTime = 1200L)),
            RetainPreference.LATEST_READ)
        assertEquals(1200L, planOf(verdict).merged.lastReadTime)
    }

    @Test
    fun `最近阅读时间全为零归并时间为零`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1"), book("b-2")), RetainPreference.LATEST_READ)
        assertEquals(0L, planOf(verdict).merged.lastReadTime)
    }

    @Test
    fun `两本高进度且书签非空建议放弃合并`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", progress = 0.8f, bookmarkCount = 2),
                book("b-2", progress = 0.9f, bookmarkCount = 3)),
            RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.NeedsConfirmation)
        val plan = planOf(verdict)
        assertTrue(plan.recommendAbort)
        assertTrue((verdict as MergeVerdict.NeedsConfirmation).reasons.isNotEmpty())
    }

    @Test
    fun `仅一本高进度带书签不触发放弃建议`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", progress = 0.9f, bookmarkCount = 3),
                book("b-2", progress = 0.1f, bookmarkCount = 0)),
            RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.Mergeable)
        assertFalse(planOf(verdict).recommendAbort)
    }

    @Test
    fun `组内十本保留一本被并九本且计数归并正确`() {
        val books = (1..10).map { index ->
            book(id = "b-$index", wordCount = 1000L + index, bookmarkCount = index,
                excerptCount = index * 2, lastReadTime = index.toLong())
        }
        val plan = planOf(DuplicateBookMergeArbiter.arbitrate(books, RetainPreference.LARGEST_FILE))
        assertEquals(9, plan.absorbedIds.size)
        assertEquals((1..10).sum(), plan.merged.bookmarkCount)
        assertEquals((1..10).sumOf { it * 2 }, plan.merged.excerptCount)
    }

    @Test
    fun `路径相同不记路径冲突`() {
        val samePath = "/books/shared.txt"
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", filePath = samePath), book("b-2", filePath = samePath)),
            RetainPreference.LATEST_READ)
        val plan = planOf(verdict)
        assertFalse(plan.conflicts.any { it.field == DuplicateBookMergeArbiter.FIELD_FILE_PATH })
        assertEquals(samePath, plan.merged.retainedFilePath)
    }

    @Test
    fun `全本地文件沿用保留书本地标记`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1"), book("b-2")), RetainPreference.LATEST_READ)
        assertTrue(planOf(verdict).merged.retainedLocalFile)
    }

    @Test
    fun `进度越界落不可受理`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", progress = 1.2f), book("b-2")), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.Unacceptable)
    }

    @Test
    fun `书签数为负落不可受理`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", bookmarkCount = -1), book("b-2")), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.Unacceptable)
    }

    @Test
    fun `字数差十倍同指纹仍可合并且取大字数`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-lite", wordCount = 500L, chapterCount = 5),
                book("b-full", wordCount = 5000L, chapterCount = 48)),
            RetainPreference.LARGEST_FILE)
        val merged = planOf(verdict).merged
        assertEquals("b-full", planOf(verdict).retainedId)
        assertEquals(5000L, merged.wordCount)
        assertEquals(48, merged.chapterCount)
    }

    @Test
    fun `两本进度都满并列按最近阅读时间兜底决胜`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-a", progress = 1.0f, lastReadTime = 10L),
                book("b-b", progress = 1.0f, lastReadTime = 90L)),
            RetainPreference.EARLIEST_PROGRESS)
        assertEquals("b-b", planOf(verdict).retainedId)
    }

    @Test
    fun `路径冲突清单含两侧值与处置建议`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", filePath = "/books/a.txt"), book("b-2", filePath = "/books/b.txt")),
            RetainPreference.LATEST_READ)
        val conflict = planOf(verdict).conflicts
            .first { it.field == DuplicateBookMergeArbiter.FIELD_FILE_PATH }
        assertEquals("b-1", conflict.leftId)
        assertEquals("/books/a.txt", conflict.leftValue)
        assertEquals("b-2", conflict.rightId)
        assertEquals("/books/b.txt", conflict.rightValue)
        assertTrue(conflict.suggestion.isNotBlank())
    }

    @Test
    fun `回滚快照留存被并本完整记录与复原字段清单`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", tags = setOf("史部")),
                book("b-2", tags = setOf("编年"), excerptCount = 2)),
            RetainPreference.LATEST_READ)
        val rollback = planOf(verdict).rollback
        assertEquals("b-1", rollback.retainedId)
        assertEquals(1, rollback.absorbed.size)
        assertEquals("b-2", rollback.absorbed.first().id)
        assertTrue(rollback.preservedFieldNames.contains("bookmarks"))
        assertTrue(rollback.preservedFieldNames.contains("excerpts"))
        assertTrue(rollback.preservedFieldNames.contains("tags"))
    }

    @Test
    fun `同输入两次裁决结论逐字段一致`() {
        val books = listOf(
            book("b-1", progress = 0.4f, tags = setOf("史部"), lastReadTime = 30L),
            book("b-2", progress = 0.6f, tags = setOf("编年"), lastReadTime = 80L))
        val first = planOf(DuplicateBookMergeArbiter.arbitrate(books, RetainPreference.LATEST_READ))
        val second = planOf(DuplicateBookMergeArbiter.arbitrate(books, RetainPreference.LATEST_READ))
        assertEquals(first.retainedId, second.retainedId)
        assertEquals(first.absorbedIds, second.absorbedIds)
        assertEquals(first.merged.tags, second.merged.tags)
        assertEquals(first.merged.progress, second.merged.progress, 1e-6f)
    }

    @Test
    fun `负章节数落不可受理`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", chapterCount = -3), book("b-2")), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.Unacceptable)
    }

    @Test
    fun `封面标识沿用保留书不迁移被并本封面`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", coverRef = "cover-ret"), book("b-2", coverRef = "cover-abs")),
            RetainPreference.LATEST_READ)
        assertEquals("cover-ret", planOf(verdict).merged.retainedCoverRef)
    }

    @Test
    fun `负最近阅读时间戳落不可受理`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", lastReadTime = -1L), book("b-2")), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.Unacceptable)
    }

    @Test
    fun `负摘录数落不可受理`() {
        val verdict = DuplicateBookMergeArbiter.arbitrate(
            listOf(book("b-1", excerptCount = -2), book("b-2")), RetainPreference.LATEST_READ)
        assertTrue(verdict is MergeVerdict.Unacceptable)
    }
}
