package io.legado.app.core.source

import io.legado.app.core.source.clean.AdFilter
import io.legado.app.core.source.clean.ChapterText
import io.legado.app.core.source.clean.DuplicateLineRemover
import io.legado.app.core.source.clean.TextCleaner
import io.legado.app.core.source.clean.normalize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 清洗层单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：去标签、br 转换行、全角空格与连续空白折叠、首尾空行剥离、广告子串命中、
 * 短行无汉字兜底、相邻去重与非相邻保留、clean→filter→dedupe 流水线顺序。
 */
class SourceCleanTest {

    // —— TextCleaner ——

    @Test
    fun `清洗剔除 HTML 标签留纯文本`() {
        assertEquals(
            "正文一段",
            TextCleaner.clean("<p>正文<span>一段</span></p>"),
        )
    }

    @Test
    fun `br 标签变换行`() {
        assertEquals("甲\n乙", TextCleaner.clean("甲<br>乙"))
    }

    @Test
    fun `自闭合 br 与带空格 br 都变换行`() {
        assertEquals("甲\n乙\n丙", TextCleaner.clean("甲<br/>乙<br />丙"))
    }

    @Test
    fun `全角空格折半角空格`() {
        assertEquals("甲 乙", TextCleaner.clean("甲　乙"))
    }

    @Test
    fun `连续空白折叠为单个空格`() {
        assertEquals("甲 乙 丙", TextCleaner.clean("甲  乙\t　丙"))
    }

    @Test
    fun `剥离首尾空行`() {
        assertEquals("正文", TextCleaner.clean("\n\n  正文  \n\n"))
    }

    @Test
    fun `空串输入返回空串`() {
        assertEquals("", TextCleaner.clean(""))
    }

    // —— AdFilter ——

    @Test
    fun `命中广告子串判丢弃`() {
        val ads = AdFilter(listOf("广告"))
        assertTrue(ads.shouldDrop("本章末尾广告推广"))
    }

    @Test
    fun `正常正文行保留`() {
        val ads = AdFilter(listOf("广告"))
        assertFalse(ads.shouldDrop("这是一段正常正文内容"))
    }

    @Test
    fun `短行无汉字判碎渣丢弃`() {
        val ads = AdFilter(emptyList())
        assertTrue(ads.shouldDrop("!"))
        assertTrue(ads.shouldDrop(""))
    }

    @Test
    fun `含汉字的独字短行保留`() {
        val ads = AdFilter(emptyList())
        assertFalse(ads.shouldDrop("一"))
    }

    @Test
    fun `批量过滤保序剔行`() {
        val ads = AdFilter(listOf("广告"))
        assertEquals(
            listOf("正常段落", "再来一段"),
            ads.filter(listOf("正常段落", "!", "广告专场", "再来一段")),
        )
    }

    // —— DuplicateLineRemover ——

    @Test
    fun `相邻重复行合并保留首次`() {
        assertEquals(
            listOf("甲", "乙", "丙"),
            DuplicateLineRemover.dedupe(listOf("甲", "甲", "乙", "乙", "乙", "丙")),
        )
    }

    @Test
    fun `非相邻重复行不去重`() {
        assertEquals(
            listOf("甲", "乙", "甲"),
            DuplicateLineRemover.dedupe(listOf("甲", "乙", "甲")),
        )
    }

    @Test
    fun `空列表与单行原样返回`() {
        assertEquals(emptyList<String>(), DuplicateLineRemover.dedupe(emptyList()))
        assertEquals(listOf("唯一"), DuplicateLineRemover.dedupe(listOf("唯一")))
    }

    // —— ChapterText.normalize ——

    @Test
    fun `标题去首尾半角全角空白`() {
        val chapter = normalize(
            ChapterText("　第一章　", "正文内容"),
            AdFilter(emptyList()),
        )
        assertEquals("第一章", chapter.title)
    }

    @Test
    fun `正文按 clean filter dedupe 顺序流水线处理`() {
        val raw = ChapterText(
            title = "  第一章 ",
            body = "<p>第一行</p><br>广告推广<br>第二行\n第二行",
        )
        val chapter = normalize(raw, AdFilter(listOf("广告")))
        assertEquals("第一行\n第二行", chapter.body)
    }
}
