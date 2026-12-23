package io.legado.app.core.articlediff.align

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ArticleAligner] 段落级对齐纯函数单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：LCS 配对命中 / 左右独有、空段跳过计数、超长截断留痕、
 * 规模封顶位置兜底、nowMs 留存、序号可回源。
 */
class AlignTest {

    @Test
    fun `两侧逐字一致时全部配对命中`() {
        val left = listOf("第一章 山河", "第二节 故人")
        val result = ArticleAligner.align(left, left, 1L)
        assertEquals(2, result.matchedCount)
        assertEquals(0, result.leftOnlyCount)
        assertEquals(0, result.rightOnlyCount)
    }

    @Test
    fun `左侧多出的段落记左侧独有`() {
        val result = ArticleAligner.align(listOf("甲", "乙"), listOf("甲"), 2L)
        assertEquals(1, result.leftOnlyCount)
        assertEquals(1, result.matchedCount)
    }

    @Test
    fun `右侧多出的段落记右侧独有`() {
        val result = ArticleAligner.align(listOf("甲"), listOf("甲", "丙"), 3L)
        assertEquals(1, result.rightOnlyCount)
        assertEquals(1, result.matchedCount)
    }

    @Test
    fun `空白段跳过并分别计数`() {
        val result = ArticleAligner.align(
            listOf("甲", "  ", ""),
            listOf("甲", "\t"),
            4L,
        )
        assertEquals(2, result.skippedEmptyLeft)
        assertEquals(1, result.skippedEmptyRight)
        assertEquals(1, result.pairs.size)
    }

    @Test
    fun `超长段截断并留痕截断标记与字数`() {
        val long = "字".repeat(ArticleAligner.MAX_PARAGRAPH_CHARS + 10)
        val result = ArticleAligner.align(listOf(long), listOf(long), 5L)
        assertTrue(result.pairs.first().truncated)
        assertEquals(1, result.truncatedCount)
        assertEquals(ArticleAligner.MAX_PARAGRAPH_CHARS, result.pairs.first().leftText.length)
    }

    @Test
    fun `双侧空清单产出空配对`() {
        val result = ArticleAligner.align(emptyList(), emptyList(), 6L)
        assertTrue(result.pairs.isEmpty())
        assertEquals(0, result.matchedCount)
    }

    @Test
    fun `nowMs 原样留存不取系统钟`() {
        val result = ArticleAligner.align(listOf("甲"), listOf("甲"), 1700000000000L)
        assertEquals(1700000000000L, result.nowMs)
    }

    @Test
    fun `乱序段落由 LCS 配出公共命中并补齐独有条目`() {
        val result = ArticleAligner.align(listOf("甲", "乙", "丙"), listOf("乙", "甲"), 7L)
        assertTrue(result.matchedCount >= 1)
        // LCS 配对外的条目都进独有：总条目 = n + m - 命中数
        assertEquals(5 - result.matchedCount, result.pairs.size)
    }

    @Test
    fun `超段落规模上限走位置兜底并标 capped`() {
        val big = List(ArticleAligner.MAX_PARAGRAPHS + 1) { "段$it" }
        val result = ArticleAligner.align(big, big, 8L)
        assertTrue(result.capped)
        assertEquals(big.size, result.pairs.size)
    }

    @Test
    fun `兜底配对序号可回源不为负越界`() {
        val result = ArticleAligner.align(listOf("甲"), listOf("乙"), 9L)
        assertTrue(result.pairs.all { it.leftIndex >= -1 && it.rightIndex >= -1 })
    }

    @Test
    fun `短段不标截断`() {
        val result = ArticleAligner.align(listOf("短"), listOf("短"), 10L)
        assertFalse(result.pairs.first().truncated)
        assertEquals(0, result.truncatedCount)
    }
}
