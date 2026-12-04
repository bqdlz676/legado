package io.legado.app.core.text.layout.excerpt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书摘归并内核单测：非法区间判定、相邻 / 间隔合并、负阈值钳制、批注拼接与最早时刻、
 * 同区间去重保留位、三种排序口径、统计对账。纯 JVM 夹具，只用 org.junit，不读资产、不联网。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ExcerptKernelTest {

    /** 夹具：一条划线；时刻默认 0，便于用例单独覆盖。 */
    private fun mark(
        chapter: Int,
        start: Int,
        end: Int,
        note: String? = null,
        createdAt: Long = 0L,
    ) = Mark(chapterIndex = chapter, charStart = start, charEnd = end, note = note, createdAt = createdAt)

    /** ① end ≤ start 判 invalid：相等为空区间，颠倒为反向区间，都不算有效摘录。 */
    @Test
    fun `invalid when end less than or equal start`() {
        val empty = mark(0, 5, 5, createdAt = 1L)
        val reversed = mark(0, 5, 3, createdAt = 2L)
        val valid = mark(0, 3, 5, createdAt = 3L)

        assertTrue(empty.invalid)
        assertTrue(reversed.invalid)
        assertFalse(valid.invalid)
        assertEquals(0, empty.length)
        assertEquals(-2, reversed.length)
        assertEquals(2, valid.length)
    }

    /** ② 相邻划线（首尾相接，间隔 0）合并成一条，区间取并集，记 1 个合并组。 */
    @Test
    fun `adjacent marks merge into one`() {
        val a = mark(0, 0, 4, createdAt = 10L)
        val b = mark(0, 4, 6, createdAt = 20L)

        val result = MarkMerge.merge(listOf(a, b), maxGapChars = 0)

        assertEquals(1, result.marks.size)
        assertEquals(1, result.mergeGroupCount)
        assertEquals(0, result.invalidCount)
        assertEquals(0, result.marks[0].charStart)
        assertEquals(6, result.marks[0].charEnd)
    }

    /** ③ 间隔大于 maxGapChars 不合并：两段各自保留，不计合并组。 */
    @Test
    fun `gap larger than max gap chars stays separate`() {
        val a = mark(0, 0, 3, createdAt = 10L)
        val b = mark(0, 8, 10, createdAt = 20L)

        val result = MarkMerge.merge(listOf(a, b), maxGapChars = 2)

        assertEquals(2, result.marks.size)
        assertEquals(0, result.mergeGroupCount)
    }

    /** ④ maxGapChars < 0 钳到 0 并标 clamped；钳后按间隔 0 判，跨 3 字的两段不再相连。 */
    @Test
    fun `negative max gap chars clamps to zero and flags clamped`() {
        val a = mark(0, 0, 3, createdAt = 10L)
        val b = mark(0, 6, 8, createdAt = 20L)

        val result = MarkMerge.merge(listOf(a, b), maxGapChars = -3)

        assertTrue(result.clamped)
        assertEquals(2, result.marks.size)
        assertEquals(0, result.mergeGroupCount)
    }

    /** ⑤ 合并后批注按顺序用「；」拼接，时刻取组内最早。 */
    @Test
    fun `merged notes joined with separator and earliest createdAt kept`() {
        val a = mark(0, 0, 2, note = "甲", createdAt = 200L)
        val b = mark(0, 4, 6, note = "乙", createdAt = 100L)

        val result = MarkMerge.merge(listOf(a, b), maxGapChars = 2)

        assertEquals(1, result.marks.size)
        assertEquals("甲；乙", result.marks[0].note)
        assertEquals(100L, result.marks[0].createdAt)
    }

    /** ⑥ 同区间去重：带批注那条优先保留，无批注的被替换下来。 */
    @Test
    fun `dedup keeps the annotated mark`() {
        val plain = mark(0, 1, 3, note = null, createdAt = 100L)
        val annotated = mark(0, 1, 3, note = "注", createdAt = 200L)

        val result = MarkDedup.dedup(listOf(plain, annotated))

        assertEquals(1, result.marks.size)
        assertTrue(result.marks[0].hasNote)
        assertEquals("注", result.marks[0].note)
    }

    /** ⑦ 同区间重复两条以上：被丢弃条数 = 入参条数 - 保留条数。 */
    @Test
    fun `dropped count accounts for every discarded duplicate`() {
        val first = mark(0, 0, 4, note = null, createdAt = 10L)
        val second = mark(0, 0, 4, note = null, createdAt = 20L)
        val third = mark(0, 0, 4, note = "补注", createdAt = 30L)

        val result = MarkDedup.dedup(listOf(first, second, third))

        assertEquals(1, result.marks.size)
        assertEquals(2, result.dropped)
        assertEquals("补注", result.marks[0].note)
    }

    /** ⑧ BY_CHAPTER：章节升序，同章内按字位升序。 */
    @Test
    fun `by chapter orders chapter then start offset`() {
        val marks = listOf(
            mark(2, 0, 2, createdAt = 1L),
            mark(0, 5, 7, createdAt = 2L),
            mark(0, 1, 3, createdAt = 3L),
            mark(1, 0, 1, createdAt = 4L),
        )

        val sorted = MarkSort.sort(marks, MarkOrder.BY_CHAPTER)

        assertEquals(listOf(0, 0, 1, 2), sorted.map { it.chapterIndex })
        assertEquals(listOf(1, 5), sorted.filter { it.chapterIndex == 0 }.map { it.charStart })
    }

    /** ⑨ BY_LENGTH 降序；字数相同时按章节、字位兜底，不回退入参顺序。 */
    @Test
    fun `by length descends and ties break by chapter then offset`() {
        val ch0Short = mark(0, 0, 4, createdAt = 1L)
        val ch1Short = mark(1, 0, 4, createdAt = 2L)
        val ch0Long = mark(0, 0, 10, createdAt = 3L)

        val sorted = MarkSort.sort(listOf(ch0Short, ch1Short, ch0Long), MarkOrder.BY_LENGTH)

        assertEquals(listOf(10, 4, 4), sorted.map { it.length })
        assertEquals(listOf(0, 1), sorted.drop(1).map { it.chapterIndex })
    }

    /** ⑩ 含批注条数统计：纯划线不计，空白批注也不计。 */
    @Test
    fun `annotated count counts only non blank notes`() {
        val stats = ExcerptStats()
        val withNote = mark(0, 0, 2, note = "一", createdAt = 1L)
        val plain = mark(0, 3, 5, note = null, createdAt = 2L)
        val blankNote = mark(1, 0, 2, note = "   ", createdAt = 3L)

        stats.recordOutput(withNote)
        stats.recordOutput(plain)
        stats.recordOutput(blankNote)

        val snapshot = stats.snapshot()
        assertEquals(3, snapshot.outputCount)
        assertEquals(1, snapshot.annotatedCount)
    }

    /** ⑪ 全链路统计与输入一致：合并组、非法、去重丢弃、批注条数、输出字数逐项对账。 */
    @Test
    fun `pipeline stats reconcile with input`() {
        val stats = ExcerptStats()
        val marks = listOf(
            mark(0, 0, 2, note = "一", createdAt = 100L),
            mark(0, 2, 4, note = null, createdAt = 200L),
            mark(1, 0, 3, note = null, createdAt = 300L),
            mark(1, 0, 3, note = "注", createdAt = 150L),
            mark(2, 9, 5, note = "坏段", createdAt = 400L),
        )

        marks.forEach { stats.recordInput(it) }
        val deduped = MarkDedup.dedup(marks)
        stats.recordDedupDropped(deduped.dropped)
        val merged = MarkMerge.merge(deduped.marks, maxGapChars = 0)
        stats.recordMergeCall(merged.clamped, merged.mergeGroupCount)
        val sorted = MarkSort.sort(merged.marks, MarkOrder.BY_CHAPTER)
        sorted.forEach { stats.recordOutput(it) }

        val snapshot = stats.snapshot()
        assertEquals(5, snapshot.inputCount)
        assertEquals(2, snapshot.outputCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(0, snapshot.clampedCount)
        assertEquals(1, snapshot.dedupDropped)
        assertEquals(1, snapshot.mergeGroupCount)
        assertEquals(2, snapshot.annotatedCount)
        assertEquals(7, snapshot.outputChars)
    }

    /** 边界：空输入链路全零，不抛空指针。 */
    @Test
    fun `empty input yields zeroed results`() {
        val merged = MarkMerge.merge(emptyList(), maxGapChars = 1)
        val deduped = MarkDedup.dedup(merged.marks)
        val sorted = MarkSort.sort(deduped.marks, MarkOrder.BY_TIME)
        val stats = ExcerptStats()

        assertEquals(0, merged.marks.size)
        assertEquals(0, merged.mergeGroupCount)
        assertEquals(0, merged.invalidCount)
        assertFalse(merged.clamped)
        assertEquals(0, deduped.dropped)
        assertTrue(sorted.isEmpty())
        assertEquals(0, stats.snapshot().outputCount)
    }

    /** BY_TIME：时刻早的在前；同刻落章节、字位兜底。 */
    @Test
    fun `by time orders earliest first with stable tie break`() {
        val later = mark(0, 0, 2, createdAt = 20L)
        val earlier = mark(1, 0, 2, createdAt = 5L)
        val sameTime = mark(0, 3, 5, createdAt = 5L)

        val sorted = MarkSort.sort(listOf(later, earlier, sameTime), MarkOrder.BY_TIME)

        assertEquals(listOf(5L, 5L, 20L), sorted.map { it.createdAt })
        assertEquals(listOf(0, 1), sorted.take(2).map { it.chapterIndex })
    }

    /** 重叠区间合并取并集：被包含的一段不向外扩端点。 */
    @Test
    fun `overlapping marks union extents`() {
        val outer = mark(0, 0, 10, createdAt = 1L)
        val inner = mark(0, 3, 5, createdAt = 2L)

        val result = MarkMerge.merge(listOf(outer, inner), maxGapChars = 0)

        assertEquals(1, result.marks.size)
        assertEquals(0, result.marks[0].charStart)
        assertEquals(10, result.marks[0].charEnd)
        assertEquals(1, result.mergeGroupCount)
    }

    /** 全空批注的合并结果 note 为 null，不拼出空串。 */
    @Test
    fun `merged note stays null when no input has note`() {
        val a = mark(0, 0, 2, note = null, createdAt = 1L)
        val b = mark(0, 2, 4, note = "  ", createdAt = 2L)

        val result = MarkMerge.merge(listOf(a, b), maxGapChars = 0)

        assertEquals(1, result.marks.size)
        assertNull(result.marks[0].note)
    }
}
