package io.legado.app.core.textmetrics.count

import org.junit.Assert.assertEquals
import org.junit.Test

/** 计数子包验收：可见/含空白字符口径、中文按字、拉丁按词、数字整词、段落分界。 */
class CharacterCounterTest {

    @Test
    fun `可见字符剔除空白与零宽`() {
        assertEquals(0, CharacterCounter.visible("")) // 空文本回 0
        assertEquals(3, CharacterCounter.visible("abc")) // 普通字母全计
        assertEquals(2, CharacterCounter.visible("a b")) // 空格不计入可见数
        assertEquals(2, CharacterCounter.visible("a\nb")) // 换行不计
        assertEquals(2, CharacterCounter.visible("a\tb")) // 制表符不计
        assertEquals(2, CharacterCounter.visible("a\u200Bb")) // 零宽空格 U+200B 剔除
        assertEquals(2, CharacterCounter.visible("\uFEFFab\uFEFF")) // BOM U+FEFF 剔除
    }

    @Test
    fun `含空白口径保留普通空白仅剔零宽`() {
        assertEquals(0, CharacterCounter.withSpace(""))
        assertEquals(3, CharacterCounter.withSpace("a b")) // 空格保留
        assertEquals(3, CharacterCounter.withSpace("a\u200B b")) // 零宽剔除、空格保留
    }

    @Test
    fun `词数口径中文按字拉丁按词数字整词`() {
        assertEquals(4, WordCounter.words("中文测试")) // 中文一字一词
        assertEquals(2, WordCounter.words("hello world")) // 拉丁连续串成词
        assertEquals(3, WordCounter.words("a 123 b")) // 连续数字合并为一个词
        assertEquals(0, WordCounter.words("，。！？")) // 标点不计词
    }

    @Test
    fun `段落连续空行只分界一次全空回零`() {
        assertEquals(2, ParagraphCounter.paragraphs("a\n\n\nb")) // 连续空行不重复成段
        assertEquals(0, ParagraphCounter.paragraphs("   \n \r\n")) // 纯空白纯换行回 0
        assertEquals(1, ParagraphCounter.paragraphs("single")) // 单段计 1
    }
}
