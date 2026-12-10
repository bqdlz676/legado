package io.legado.app.core.summary.score

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 切句 / 打分 / 归一化单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：四类标点与换行切分、标点保留、空白句跳过、index 连续、
 * 关键词命中计分、长句扣分封底 0、归一化端点与全相等占位。每条用例标注改坏哪条规则会红。
 */
class SentenceSplitterTest {

    private fun sentence(index: Int, text: String): Sentence =
        Sentence(index, text, 0, text.length)

    @Test
    fun `空文本与纯空白切句均回空表`() {
        // 红点：空串或纯空白被切成占位句，本用例红。
        assertTrue(SentenceSplitter.split("").isEmpty())
        assertTrue(SentenceSplitter.split("   \t ").isEmpty())
    }

    @Test
    fun `句号切分`() {
        // 红点：句号未作为边界，两句未拆开，本用例红。
        val sentences = SentenceSplitter.split("你好。世界。")
        assertEquals(2, sentences.size)
    }

    @Test
    fun `感叹号切分`() {
        // 红点：感叹号未作为边界，本用例红。
        val sentences = SentenceSplitter.split("快走！小心！")
        assertEquals(2, sentences.size)
    }

    @Test
    fun `问号切分`() {
        // 红点：问号未作为边界，本用例红。
        val sentences = SentenceSplitter.split("是谁？在哪？")
        assertEquals(2, sentences.size)
    }

    @Test
    fun `分号切分`() {
        // 红点：分号未作为边界，本用例红。
        val sentences = SentenceSplitter.split("甲；乙；")
        assertEquals(2, sentences.size)
    }

    @Test
    fun `换行切分`() {
        // 红点：换行未作为边界，本用例红。
        val sentences = SentenceSplitter.split("第一行\n第二行")
        assertEquals(2, sentences.size)
    }

    @Test
    fun `标点保留在句尾`() {
        // 红点：切分把标点剥掉，本用例红。
        val sentences = SentenceSplitter.split("你好。世界！")
        assertEquals("你好。", sentences[0].text)
        assertEquals("世界！", sentences[1].text)
    }

    @Test
    fun `纯空白片段跳过不占位`() {
        // 红点：空白片段被切成空句，本用例红。
        val sentences = SentenceSplitter.split("甲。\n\n乙。")
        assertEquals(2, sentences.size)
        assertTrue(sentences.all { it.text.isNotBlank() })
    }

    @Test
    fun `保留句 index 连续从 0 开始`() {
        // 红点：跳句后序号断裂或不从 0 起，本用例红。
        val sentences = SentenceSplitter.split("甲。   乙。丙。")
        assertEquals(0, sentences[0].index)
        assertEquals(1, sentences[1].index)
        assertEquals(2, sentences[2].index)
    }

    @Test
    fun `start end 偏移与原文字符区间对齐`() {
        // 红点：偏移算错导致按区间回取不到原句，本用例红。
        val text = "你好。世界。"
        val sentences = SentenceSplitter.split(text)
        assertEquals(0, sentences[0].start)
        assertEquals(3, sentences[0].end)
        assertEquals("你好。", text.substring(sentences[0].start, sentences[0].end))
    }

    @Test
    fun `关键词命中计为正分`() {
        // 红点：命中句计 0 或漏计重复出现，本用例红。
        val sentences = listOf(sentence(0, "苹果花开了又落。"))
        val scores = KeywordScorer.score(sentences, setOf("苹果"))
        assertTrue(scores[0] > 0)
    }

    @Test
    fun `关键词未命中为零分`() {
        // 红点：未命中句被误加分，本用例红。
        val sentences = listOf(sentence(0, "橘子很甜。"))
        val scores = KeywordScorer.score(sentences, setOf("苹果"))
        assertEquals(0, scores[0])
    }

    @Test
    fun `长句扣分封底不为负`() {
        // 红点：超长无命中句扣成负分，本用例红。
        val longText = "啊".repeat(160)
        val sentences = listOf(sentence(0, longText))
        val scores = KeywordScorer.score(sentences, setOf("苹果"))
        assertEquals(0, scores[0])
    }

    @Test
    fun `归一化空表回空`() {
        // 红点：空表归一化出占位元素，本用例红。
        assertTrue(ScoreNormalizer.normalize(emptyList()).isEmpty())
    }

    @Test
    fun `归一化端点映射到 0f 与 1f`() {
        // 红点：最小未归 0、最大未归 1，本用例红。
        val normalized = ScoreNormalizer.normalize(listOf(2, 5, 2))
        assertEquals(0f, normalized[0], 1e-6f)
        assertEquals(1f, normalized[1], 1e-6f)
        assertEquals(0f, normalized[2], 1e-6f)
    }

    @Test
    fun `全相等分数统一归为占位 0点5f`() {
        // 红点：全相等时走了除零分支或给了别的占位值，本用例红。
        val normalized = ScoreNormalizer.normalize(listOf(3, 3, 3))
        assertEquals(0.5f, normalized[0], 1e-6f)
        assertEquals(0.5f, normalized[1], 1e-6f)
        assertEquals(0.5f, normalized[2], 1e-6f)
    }
}
