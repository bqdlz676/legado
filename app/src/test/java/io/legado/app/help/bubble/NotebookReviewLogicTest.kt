package io.legado.app.help.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 生字本复习闭环纯逻辑单测（纯 JVM，不触 Context / Compose / Room）。
 *
 * 覆盖：到期判定三条件、遗忘曲线权重排序、reviewOnce 次数累加与满 5 次自动掌握、
 * 待复习计数、编解码往返与旧版 4 字段行兜底解码。
 */
class NotebookReviewLogicTest {

    private val now = 1_700_000_000_000L
    private val dayMs = 24L * 60 * 60 * 1000
    private val gapMs = NotebookStore.REVIEW_GAP_MS

    private fun entry(
        token: String = "克",
        bookName: String = "春秋左传",
        chapterTitle: String = "隐公元年",
        timestamp: Long = now - 8L * dayMs,
        reviewCount: Int = 0,
        lastReviewed: Long = 0L,
        mastered: Boolean = false,
    ) = NotebookStore.Entry(
        token = token,
        bookName = bookName,
        chapterTitle = chapterTitle,
        timestamp = timestamp,
        reviewCount = reviewCount,
        lastReviewed = lastReviewed,
        mastered = mastered,
    )

    // ── 到期判定 ──────────────────────────────────────────────────────────

    @Test
    fun `due when mastered false count under five and anchor older than seven days`() {
        val entry = entry(lastReviewed = now - gapMs - dayMs)
        assertTrue(NotebookStore.isDue(entry, now))
    }

    @Test
    fun `not due when already mastered`() {
        val entry = entry(mastered = true, lastReviewed = now - gapMs - dayMs)
        assertFalse(NotebookStore.isDue(entry, now))
    }

    @Test
    fun `not due when review count reached five`() {
        val entry = entry(reviewCount = NotebookStore.MAX_REVIEW_COUNT, lastReviewed = now - gapMs - dayMs)
        assertFalse(NotebookStore.isDue(entry, now))
    }

    @Test
    fun `not due when reviewed within seven days`() {
        val entry = entry(lastReviewed = now - dayMs)
        assertFalse(NotebookStore.isDue(entry, now))
    }

    @Test
    fun `never reviewed entry falls back to timestamp anchor`() {
        // 从未复习：锚点取首次落库时间；落库已超 7 天 → 到期，落库不足 7 天 → 不到期。
        val oldEntry = entry(timestamp = now - gapMs - dayMs, lastReviewed = 0L)
        assertTrue(NotebookStore.isDue(oldEntry, now))
        val freshEntry = entry(timestamp = now - dayMs, lastReviewed = 0L)
        assertFalse(NotebookStore.isDue(freshEntry, now))
    }

    // ── 排序权重 ──────────────────────────────────────────────────────────

    @Test
    fun `weight multiplies days by remaining review slots`() {
        val older = entry(token = "A", lastReviewed = now - 10L * dayMs, reviewCount = 0)
        val recent = entry(token = "B", lastReviewed = now - 2L * dayMs, reviewCount = 2)
        assertTrue(NotebookStore.reviewWeight(older, now) > NotebookStore.reviewWeight(recent, now))
    }

    @Test
    fun `due entries sorted by weight descending`() {
        // 三条均超 7 天到期；权重 = 距今天数 × (5 - 次数)，高 > 中 > 低。
        val low = entry(token = "低", lastReviewed = now - 8L * dayMs, reviewCount = 3)
        val high = entry(token = "高", lastReviewed = now - 10L * dayMs, reviewCount = 0)
        val middle = entry(token = "中", lastReviewed = now - 9L * dayMs, reviewCount = 1)
        val sorted = NotebookStore.dueEntries(listOf(low, high, middle), now)
        assertEquals(listOf("高", "中", "低"), sorted.map { it.token })
    }

    // ── 复习一次与自动掌握 ────────────────────────────────────────────────

    @Test
    fun `review once increments count and refreshes last reviewed`() {
        val start = entry(reviewCount = 1, lastReviewed = now - gapMs)
        val reviewed = NotebookStore.reviewOnce(start, now)
        assertEquals(2, reviewed.reviewCount)
        assertEquals(now, reviewed.lastReviewed)
        assertFalse(reviewed.mastered)
    }

    @Test
    fun `fifth review marks mastered automatically`() {
        val start = entry(reviewCount = NotebookStore.MAX_REVIEW_COUNT - 1, lastReviewed = now - gapMs)
        val reviewed = NotebookStore.reviewOnce(start, now)
        assertEquals(NotebookStore.MAX_REVIEW_COUNT, reviewed.reviewCount)
        assertTrue(reviewed.mastered)
    }

    @Test
    fun `mastered entry stays mastered after review once`() {
        val start = entry(mastered = true, reviewCount = 4)
        val reviewed = NotebookStore.reviewOnce(start, now)
        assertTrue(reviewed.mastered)
    }

    @Test
    fun `mark mastered sets mastered flag`() {
        assertTrue(NotebookStore.markMastered(entry()).mastered)
    }

    // ── 待复习计数 ────────────────────────────────────────────────────────

    @Test
    fun `pending count counts only due entries`() {
        val due = entry(token = "甲", lastReviewed = now - gapMs - dayMs)
        val mastered = entry(token = "乙", mastered = true, lastReviewed = now - gapMs - dayMs)
        val fresh = entry(token = "丙", lastReviewed = now - dayMs)
        assertEquals(1, NotebookStore.pendingCount(listOf(due, mastered, fresh), now))
    }

    // ── 编解码往返与旧格式兜底 ────────────────────────────────────────────

    @Test
    fun `encode decode round trip keeps review fields`() {
        val entries = listOf(
            entry(token = "重耳", reviewCount = 3, lastReviewed = now - dayMs, mastered = false),
            entry(token = "退避三舍", reviewCount = 5, lastReviewed = now, mastered = true),
        )
        val restored = NotebookStore.decode(NotebookStore.encode(entries))
        assertEquals(entries, restored)
    }

    @Test
    fun `decode legacy four field line fills review defaults`() {
        val raw = "重耳\t春秋左传\t隐公元年\t1737000000000"
        val restored = NotebookStore.decode(raw)
        assertEquals(1, restored.size)
        val item = restored.first()
        assertEquals("重耳", item.token)
        assertEquals(0, item.reviewCount)
        assertEquals(0L, item.lastReviewed)
        assertFalse(item.mastered)
    }

    @Test
    fun `decode skips lines outside field count range`() {
        val raw = buildString {
            appendLine("重耳\t春秋左传\t隐公元年\t1737000000000\t2\t1736900000000\tfalse")
            appendLine("坏行\t只有两列")
            appendLine("多列\t一\t二\t三\t四\t五\t六\t七\t八")
        }
        val restored = NotebookStore.decode(raw)
        assertEquals(1, restored.size)
        assertEquals("重耳", restored.first().token)
        assertEquals(2, restored.first().reviewCount)
    }
}
