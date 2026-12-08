package io.legado.app.core.summary.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主链路 / 兜底摘要 / 关键词提取单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：空文本空结果不抛异常、链路串联有序、usedChars 对账、
 * 预算截断标记、fallback 开头截断、停用词剔除、topK 兜底。
 */
class SummaryBuilderTest {

    private val sample = "苹果花开了。香蕉很甜。橙子金黄。葡萄挂架。"

    @Test
    fun `空文本构建回空结果不抛异常`() {
        // 红点：空串抛异常或产出占位句，本用例红。
        val result = SummaryBuilder.build("", setOf("苹果"), 3, 100, 0L)
        assertTrue(result.sentences.isEmpty())
        assertEquals(0, result.usedChars)
        assertFalse(result.truncated)
    }

    @Test
    fun `纯空白文本构建回空结果`() {
        // 红点：空白文本被当成正文切句，本用例红。
        val result = SummaryBuilder.build("   \n ", setOf("苹果"), 3, 100, 0L)
        assertTrue(result.sentences.isEmpty())
    }

    @Test
    fun `正常构建选出多句且顺序还原`() {
        // 红点：链路未串联、输出乱序或选句数量异常，本用例红。
        val result = SummaryBuilder.build(sample, setOf("苹果"), 3, 100, 0L)
        assertEquals(3, result.sentences.size)
        assertEquals(0, result.sentences[0].index)
        assertEquals(1, result.sentences[1].index)
        assertEquals(2, result.sentences[2].index)
    }

    @Test
    fun `usedChars 等于保留句字数之和`() {
        // 红点：占用字数漏算或重复计算，本用例红。
        val result = SummaryBuilder.build(sample, setOf("苹果"), 3, 100, 0L)
        val expected = result.sentences.sumOf { it.text.length }
        assertEquals(expected, result.usedChars)
    }

    @Test
    fun `预算内截断标记为 false`() {
        // 红点：预算充足却标记截断，本用例红。
        val result = SummaryBuilder.build(sample, setOf("苹果"), 3, 100, 0L)
        assertFalse(result.truncated)
    }

    @Test
    fun `预算裁剪后截断标记为 true`() {
        // 红点：尾部丢句后仍未置截断，本用例红。
        val result = SummaryBuilder.build(sample, setOf("苹果"), 3, 4, 0L)
        assertTrue(result.truncated)
        assertEquals(1, result.sentences.size)
    }

    @Test
    fun `兜底开头预算内不截断`() {
        // 红点：预算内被误截或标记错误，本用例红。
        val result = SummaryFallback.fromHead("abcdefgh", 100)
        assertFalse(result.truncated)
        assertEquals(8, result.usedChars)
    }

    @Test
    fun `兜底开头超预算截断且长度等于预算`() {
        // 红点：截断长度不对或标记缺失，本用例红。
        val result = SummaryFallback.fromHead("abcdefgh", 3)
        assertTrue(result.truncated)
        assertEquals(3, result.usedChars)
        assertEquals("abc", result.sentences[0].text)
    }

    @Test
    fun `兜底不限预算保留完整开头`() {
        // 红点：maxChars<=0 被当成 0 预算，本用例红。
        val result = SummaryFallback.fromHead("abcdefgh", 0)
        assertFalse(result.truncated)
        assertEquals(8, result.usedChars)
    }

    @Test
    fun `兜底空文本回空结果`() {
        // 红点：空白文本产出占位句，本用例红。
        val result = SummaryFallback.fromHead("   ", 10)
        assertTrue(result.sentences.isEmpty())
        assertFalse(result.truncated)
    }

    @Test
    fun `关键词提取剔除停用词`() {
        // 红点：停用词混入候选，本用例红。
        val tokens = SummaryTokens.keywordsFrom("苹果 香蕉 苹果 橙子 橙子 橙子", setOf("香蕉"), 2)
        assertEquals(2, tokens.size)
        assertTrue(tokens.contains("橙子"))
        assertFalse(tokens.contains("香蕉"))
    }

    @Test
    fun `关键词提取按 topK 限量`() {
        // 红点：topK 限额未生效，本用例红。
        val tokens = SummaryTokens.keywordsFrom("甲 乙 丙 丁", emptySet(), 2)
        assertTrue(tokens.size <= 2)
    }

    @Test
    fun `topK 非正回空集`() {
        // 红点：<=0 仍给词，本用例红。
        assertTrue(SummaryTokens.keywordsFrom("甲 乙 丙", emptySet(), 0).isEmpty())
        assertTrue(SummaryTokens.keywordsFrom("甲 乙 丙", emptySet(), -1).isEmpty())
    }

    @Test
    fun `空文本提取回空集`() {
        // 红点：空白文本产出空串词条，本用例红。
        assertTrue(SummaryTokens.keywordsFrom("   ", setOf("甲"), 5).isEmpty())
    }
}
