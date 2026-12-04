package io.legado.app.core.text.layout.wordcount

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字数口径与折算内核单测：字符归类、三套口径、连续词 / 数归并、小注折算、汇总开关留痕、
 * 坏章跳过、统计快照。纯 JVM 夹具，不读资产、不联网、不引用 core 任何兄弟包。
 */
class WordCountTest {

    /** ① 未知字符判 OTHER 标 assumed，不当汉字计入正文。 */
    @Test
    fun `unknown char falls back to other with assumed mark`() {
        val result = Count.count("가")
        assertEquals(CharKind.OTHER, CharKind.of('가'))
        assertEquals(1, result.rawCount)
        assertEquals(0, result.bodyCount)
        assertEquals(1, result.assumedCount)
        assertFalse(result.empty)
    }

    /** ② 全角空格与半角空格都归 SPACE。 */
    @Test
    fun `fullwidth and halfwidth space are both space`() {
        assertEquals(CharKind.SPACE, CharKind.of(' '))
        assertEquals(CharKind.SPACE, CharKind.of('　'))
    }

    /** ③ 空文本三套均 0 并标 empty。 */
    @Test
    fun `empty text yields zeroed triple with empty mark`() {
        val result = Count.count("")
        assertTrue(result.empty)
        assertEquals(0, result.rawCount)
        assertEquals(0, result.bodyCount)
        assertEquals(0, result.weighted)
        assertEquals(0, result.assumedCount)
    }

    /** ④ rawCount 含标点空白，bodyCount 不含标点空白。 */
    @Test
    fun `raw keeps punctuation and space, body drops them`() {
        val result = Count.count("你好， world")
        assertEquals(9, result.rawCount)
        assertEquals(7, result.bodyCount)
        assertEquals(CharKind.PUNCT, CharKind.of('，'))
    }

    /** ⑤ HAN 计 1，连续 LATIN 词计 1，连续 DIGIT 计 1。 */
    @Test
    fun `han one each, latin word one, digit run one`() {
        val result = Count.count("abc123汉")
        assertEquals(7, result.bodyCount)
        assertEquals(3, result.weighted)
    }

    /** ⑥ 切半分别 count 的加权和 ≥ 整体加权（跨切口连续段拆开后各计一次）。 */
    @Test
    fun `split halves weighted sum is at least whole`() {
        val whole = Count.count("hello").weighted
        val left = Count.count("hel").weighted
        val right = Count.count("lo").weighted
        assertTrue(left + right >= whole)
        assertEquals(1, whole)
        assertEquals(2, left + right)
    }

    /** ⑦ INLINE 小注按半字 ceil 折算，BLOCK 不折算。 */
    @Test
    fun `inline note halves with ceil, block note keeps count`() {
        assertEquals(3, Note.note(5, NoteKind.INLINE).count)
        assertEquals(2, Note.note(4, NoteKind.INLINE).count)
        assertEquals(4, Note.note(4, NoteKind.BLOCK).count)
    }

    /** ⑧ 未知 note kind 归 BLOCK 标 assumed；charCount <0 判 invalid 返 0 标 clamped。 */
    @Test
    fun `unknown note kind defaults block assumed, negative clamps to zero`() {
        val unknown = Note.note(3, "GARBAGE")
        assertEquals(3, unknown.count)
        assertTrue(unknown.assumed)
        assertFalse(unknown.invalid)

        val negative = Note.note(-1, "INLINE")
        assertEquals(0, negative.count)
        assertTrue(negative.invalid)
        assertTrue(negative.clamped)
    }

    /** ⑨ sum 按开关排除小注与标题并给 excludedCount；开关打开则计入正文。 */
    @Test
    fun `sum excludes notes and titles with excluded trace`() {
        val chapter = ChapterEntry(body = Count.count("正文"), noteCount = 4, titleCount = 2)

        val off = Sum.sum(listOf(chapter), SumSpec(countNotes = false, countTitles = false))
        assertEquals(6, off.excludedCount)
        assertEquals(0, off.includedNotes)
        assertEquals(0, off.includedTitles)

        val on = Sum.sum(listOf(chapter), SumSpec(countNotes = true, countTitles = true))
        assertEquals(0, on.excludedCount)
        assertEquals(4, on.includedNotes)
        assertEquals(2, on.includedTitles)
    }

    /** ⑩ 空章表标 empty；单章三套数有负数跳过标 skipped，不污染总数。 */
    @Test
    fun `empty chapter list marked empty, negative chapter skipped`() {
        val empty = Sum.sum(emptyList(), SumSpec())
        assertTrue(empty.empty)
        assertEquals(0, empty.chapterCount)

        val badBody = CountResult(rawCount = -1, bodyCount = 0, weighted = 0, empty = false, assumedCount = 0)
        val skipped = Sum.sum(listOf(ChapterEntry(badBody)), SumSpec())
        assertFalse(skipped.empty)
        assertEquals(1, skipped.skipped)
        assertEquals(0, skipped.chapterCount)
        assertEquals(0, skipped.bodyCount)
    }

    /** ⑪ 统计快照与输入一致：章数、三套总数、标记次数、折算注数、排除字数、章均正文。 */
    @Test
    fun `stats snapshot matches inputs`() {
        val collector = WordCountStatsCollector()
        val first = Count.count("正文abc")
        val second = Count.count("")
        collector.recordChapter(first)
        collector.recordChapter(second)
        collector.recordNote(Note.note(4, NoteKind.INLINE), converted = true)
        collector.recordNote(Note.note(-3, "INLINE"), converted = false)
        collector.addExcluded(6)

        val stats = collector.snapshot()
        assertEquals(2, stats.chapterCount)
        assertEquals(first.rawCount + second.rawCount, stats.rawCount)
        assertEquals(first.bodyCount + second.bodyCount, stats.bodyCount)
        assertEquals(first.weighted + second.weighted, stats.weighted)
        assertEquals(1, stats.emptyCount)
        assertEquals(1, stats.convertedNoteCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(6, stats.excludedCount)
        assertEquals(stats.bodyCount / stats.chapterCount, stats.averageBodyPerChapter)
    }
}
