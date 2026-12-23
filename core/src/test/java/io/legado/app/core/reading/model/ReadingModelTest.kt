package io.legado.app.core.reading.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 位置模型纯 JVM 单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：[ChapterRef.length] 与端点命中、[ReadingPosition.normalized] 三级夹取与
 * percent 重算、空表兜底、[ReadingSettings.clamped] 边界、书签字段快照。每条用例
 * 标注改坏哪条生产规则会让它红。
 */
class ReadingModelTest {

    /** 夹具章表：0 章 0..10，1 章 10..25，2 章 25..40；总字数 40。 */
    private val chapters: List<ChapterRef> = listOf(
        ChapterRef(0, "首章", 0, 10),
        ChapterRef(1, "中章", 10, 25),
        ChapterRef(2, "末章", 25, 40),
    )

    private fun ref(index: Int, start: Int, end: Int) = ChapterRef(index, "第$index 章", start, end)

    @Test
    fun `章长度按半开区间计算`() {
        assertEquals(10, ref(0, 0, 10).length)
    }

    @Test
    fun `反转区间长度记 0 不出现负长章`() {
        assertEquals(0, ref(9, 30, 20).length)
    }

    @Test
    fun `包含判定命中左端点`() {
        assertTrue(ref(0, 0, 10).contains(0))
    }

    @Test
    fun `包含判定不含右端点`() {
        assertFalse(ref(0, 0, 10).contains(10))
    }

    @Test
    fun `包含判定命中章内偏移`() {
        assertTrue(ref(0, 0, 10).contains(5))
    }

    @Test
    fun `包含判定章外偏移不命中`() {
        assertFalse(ref(0, 0, 10).contains(-1))
        assertFalse(ref(0, 0, 10).contains(25))
    }

    @Test
    fun `归一化章号夹到下限`() {
        val pos = ReadingPosition(-1, 3, 0f).normalized(chapters)
        assertEquals(0, pos.chapterIndex)
    }

    @Test
    fun `归一化章号夹到上限`() {
        val pos = ReadingPosition(99, 3, 0f).normalized(chapters)
        assertEquals(2, pos.chapterIndex)
    }

    @Test
    fun `归一化偏移夹到章内下限`() {
        val pos = ReadingPosition(0, -5, 0f).normalized(chapters)
        assertEquals(0, pos.charOffset)
    }

    @Test
    fun `归一化偏移夹到章内上限`() {
        val pos = ReadingPosition(2, 999, 0f).normalized(chapters)
        assertEquals(15, pos.charOffset)
    }

    @Test
    fun `归一化 percent 按全文字符位置重算`() {
        // 1 章首字：全局偏移 10 / 总字数 40 = 0.25
        val pos = ReadingPosition(1, 0, 0.99f).normalized(chapters)
        assertEquals(0.25f, pos.percent, 1e-6f)
    }

    @Test
    fun `空章表归一化兜底为书首`() {
        val pos = ReadingPosition(3, 8, 0.5f).normalized(emptyList())
        assertEquals(0, pos.chapterIndex)
        assertEquals(0, pos.charOffset)
        assertEquals(0f, pos.percent, 1e-6f)
    }

    @Test
    fun `字号倍率夹到下限`() {
        assertEquals(0.8f, ReadingSettings(fontScale = 0.5f).clamped().fontScale, 1e-6f)
    }

    @Test
    fun `字号倍率夹到上限`() {
        assertEquals(1.6f, ReadingSettings(fontScale = 2f).clamped().fontScale, 1e-6f)
    }

    @Test
    fun `行距倍率夹到上下限`() {
        assertEquals(1.0f, ReadingSettings(lineSpacing = 0.2f).clamped().lineSpacing, 1e-6f)
        assertEquals(2.0f, ReadingSettings(lineSpacing = 3.0f).clamped().lineSpacing, 1e-6f)
    }

    @Test
    fun `合法排版值夹取后不变`() {
        val settings = ReadingSettings(fontScale = 1f, lineSpacing = 1.5f).clamped()
        assertEquals(1f, settings.fontScale, 1e-6f)
        assertEquals(1.5f, settings.lineSpacing, 1e-6f)
    }

    @Test
    fun `书签字段快照原样保留`() {
        val bookmark = ReadingBookmark(id = "b1", chapterIndex = 2, charOffset = 7, note = "留痕", createdAt = 1_700L)
        assertEquals("b1", bookmark.id)
        assertEquals(2, bookmark.chapterIndex)
        assertEquals(7, bookmark.charOffset)
        assertEquals("留痕", bookmark.note)
        assertEquals(1_700L, bookmark.createdAt)
    }
}
