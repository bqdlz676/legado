package io.legado.app.core.source

import io.legado.app.core.source.clean.ChapterText
import io.legado.app.core.source.merge.ChapterDedup
import io.legado.app.core.source.merge.ChapterMerge
import io.legado.app.core.source.merge.healthOf
import io.legado.app.core.source.merge.report
import io.legado.app.core.source.rule.parseChain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 合并层单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：同名非相邻保留长正文、相邻同标题拼接、顺序保持、按内容前缀去重、
 * health 三项计数、report 单行摘要与缺失变量文案。
 */
class SourceMergeTest {

    // —— ChapterMerge ——

    @Test
    fun `非相邻同名章节保留正文较长者`() {
        val list = listOf(
            ChapterText("第一章", "短"),
            ChapterText("第二章", "正文乙"),
            ChapterText("第一章", "长得多的正文内容"),
        )
        val out = ChapterMerge.merge(list)
        assertEquals(2, out.size)
        assertEquals("第一章", out[0].title)
        assertEquals("长得多的正文内容", out[0].body)
    }

    @Test
    fun `非相邻同名章节短者被丢弃先到者保留`() {
        val list = listOf(
            ChapterText("第一章", "原始正文较长"),
            ChapterText("第二章", "正文乙"),
            ChapterText("第一章", "更短"),
        )
        val out = ChapterMerge.merge(list)
        assertEquals(2, out.size)
        assertEquals("原始正文较长", out[0].body)
    }

    @Test
    fun `相邻同标题正文拼接为一章`() {
        val list = listOf(
            ChapterText("第一章", "上半"),
            ChapterText("第一章", "下半"),
        )
        val out = ChapterMerge.merge(list)
        assertEquals(1, out.size)
        assertEquals("上半\n下半", out[0].body)
    }

    @Test
    fun `合并后首次出现顺序保持`() {
        val list = listOf(
            ChapterText("B", "b1"),
            ChapterText("A", "a1"),
            ChapterText("C", "c1"),
        )
        val out = ChapterMerge.merge(list)
        assertEquals(listOf("B", "A", "C"), out.map { it.title })
    }

    @Test
    fun `正文为空的相邻章节拼接不空转`() {
        val list = listOf(
            ChapterText("第一章", ""),
            ChapterText("第一章", "仅有下半"),
        )
        val out = ChapterMerge.merge(list)
        assertEquals(1, out.size)
        assertEquals("仅有下半", out[0].body)
    }

    // —— ChapterDedup ——

    @Test
    fun `正文前缀相同判同章保留首次`() {
        val prefix = "甲".repeat(70)
        val list = listOf(
            ChapterText("第一章", prefix + "后文甲"),
            ChapterText("第一章", prefix + "后文乙"),
        )
        val out = ChapterDedup.dedupByContent(list)
        assertEquals(1, out.size)
        assertEquals("后文甲", out[0].body.takeLast(3))
    }

    @Test
    fun `采样字数内前缀相同即去重`() {
        val list = listOf(
            ChapterText("甲", "甲乙丙"),
            ChapterText("乙", "甲乙丁"),
        )
        val out = ChapterDedup.dedupByContent(list, sampleLen = 2)
        assertEquals(1, out.size)
    }

    @Test
    fun `正文开头不同则两章都保留`() {
        val list = listOf(
            ChapterText("甲", "完全不同的开头一"),
            ChapterText("乙", "另一个开头二"),
        )
        assertEquals(2, ChapterDedup.dedupByContent(list).size)
    }

    // —— SourceHealth ——

    @Test
    fun `health 总章数计数`() {
        val chapters = listOf(
            ChapterText("一", "正文"),
            ChapterText("二", "正文"),
            ChapterText("三", "正文"),
        )
        val health = healthOf(parseChain("@css:a"), chapters)
        assertEquals(3, health.total)
    }

    @Test
    fun `health 降级步数按 Literal 计数`() {
        val chain = parseChain("@css:a >> 裸文本 >> @json:x")
        val health = healthOf(chain, emptyList())
        assertEquals(1, health.degraded)
    }

    @Test
    fun `health 空章计数`() {
        val chapters = listOf(
            ChapterText("一", ""),
            ChapterText("二", "   "),
            ChapterText("三", "有正文"),
        )
        val health = healthOf(parseChain(""), chapters)
        assertEquals(2, health.empty)
    }

    @Test
    fun `空清单健康度全零`() {
        val health = healthOf(parseChain(""), emptyList())
        assertEquals(0, health.total)
        assertEquals(0, health.degraded)
        assertEquals(0, health.empty)
    }

    // —— SourceReport ——

    @Test
    fun `report 摘要不含换行`() {
        val health = healthOf(parseChain("@css:a"), listOf(ChapterText("一", "正文")))
        val text = report(health, listOf("q"))
        assertFalse(text.contains("\n"))
    }

    @Test
    fun `report 罗列缺失变量`() {
        val health = healthOf(parseChain(""), emptyList())
        val text = report(health, listOf("a", "b", "a"))
        assertEquals(
            "书源健康：共 0 章，规则降级 0 步，空章 0 章，缺失变量 2 个（a、b）",
            text,
        )
    }

    @Test
    fun `report 无缺失变量写零`() {
        val health = healthOf(parseChain(""), emptyList())
        val text = report(health, emptyList())
        assertEquals(
            "书源健康：共 0 章，规则降级 0 步，空章 0 章，缺失变量 0 个",
            text,
        )
    }
}
