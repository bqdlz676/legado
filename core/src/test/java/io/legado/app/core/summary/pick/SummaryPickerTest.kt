package io.legado.app.core.summary.pick

import io.legado.app.core.summary.score.Sentence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 选句 / 预算裁剪 / 顺序还原单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件口径：降序取前 N、还原原文顺序、同分按 index 升序、限额兜底 3、
 * 尾部丢句至少留 1、maxChars<=0 不裁、按 start 稳定排序。
 */
class SummaryPickerTest {

    private fun sentence(index: Int, text: String, start: Int = index * 10): Sentence =
        Sentence(index, text, start, start + text.length)

    private fun three(): List<Sentence> = listOf(
        sentence(0, "第一句。", 0),
        sentence(1, "第二句。", 10),
        sentence(2, "第三句。", 20)
    )

    @Test
    fun `空句子选句预算还原均回空`() {
        // 红点：空输入产出占位句或抛异常，本用例红。
        assertTrue(SummaryPicker.pick(emptyList(), emptyList(), 3).isEmpty())
        assertTrue(BudgetGuard.trimToChars(emptyList(), 10).isEmpty())
        assertTrue(OrderRestore.restore(emptyList()).isEmpty())
    }

    @Test
    fun `按分数降序取前 N`() {
        // 红点：高分句落选或低分句入选，本用例红。
        val sentences = three()
        val picked = SummaryPicker.pick(sentences, listOf(0.9f, 0.2f, 0.5f), 2)
        assertEquals(2, picked.size)
        assertEquals(0, picked[0].index)
        assertEquals(2, picked[1].index)
    }

    @Test
    fun `选出后还原为原文顺序`() {
        // 红点：输出仍按打分乱序，本用例红。
        val sentences = three()
        val picked = SummaryPicker.pick(sentences, listOf(0.2f, 0.9f, 0.5f), 2)
        assertEquals(1, picked[0].index)
        assertEquals(2, picked[1].index)
    }

    @Test
    fun `同分按 index 升序兜底`() {
        // 红点：同分取到序号靠后的句子，本用例红。
        val sentences = listOf(sentence(0, "甲。", 0), sentence(1, "乙。", 10))
        val picked = SummaryPicker.pick(sentences, listOf(0.5f, 0.5f), 1)
        assertEquals(1, picked.size)
        assertEquals(0, picked[0].index)
    }

    @Test
    fun `限额非正兜底为三句`() {
        // 红点：maxSentences<=0 时取 0 句或沿用非法值，本用例红。
        val sentences = (0 until 5).map { sentence(it, "第${it}句。", it * 10) }
        val picked = SummaryPicker.pick(sentences, listOf(0.9f, 0.8f, 0.7f, 0.6f, 0.5f), 0)
        assertEquals(3, picked.size)
    }

    @Test
    fun `超预算从尾部丢句`() {
        // 红点：超预算时从头部丢句或不丢，本用例红。
        val picked = three()
        val trimmed = BudgetGuard.trimToChars(picked, 5)
        assertEquals(1, trimmed.size)
        assertEquals(0, trimmed[0].index)
    }

    @Test
    fun `预算裁剪至少保留一句`() {
        // 红点：单句超长也被清空，本用例红。
        val one = listOf(sentence(0, "很长很长的一句话。", 0))
        val trimmed = BudgetGuard.trimToChars(one, 2)
        assertEquals(1, trimmed.size)
    }

    @Test
    fun `maxChars 非正视为不裁`() {
        // 红点：<=0 预算被当成 0 字数裁掉句子，本用例红。
        val trimmed = BudgetGuard.trimToChars(three(), 0)
        assertEquals(3, trimmed.size)
    }

    @Test
    fun `预算内原样返回`() {
        // 红点：预算充足仍裁剪，本用例红。
        val trimmed = BudgetGuard.trimToChars(three(), 100)
        assertEquals(3, trimmed.size)
    }

    @Test
    fun `顺序还原按 start 升序`() {
        // 红点：还原后 start 逆序或次序错乱，本用例红。
        val reversed = listOf(sentence(2, "丙。", 20), sentence(0, "甲。", 0), sentence(1, "乙。", 10))
        val restored = OrderRestore.restore(reversed)
        assertEquals(0, restored[0].start)
        assertEquals(10, restored[1].start)
        assertEquals(20, restored[2].start)
    }

    @Test
    fun `选出数量不超过限额`() {
        // 红点：take 限额未生效，本用例红。
        val sentences = (0 until 6).map { sentence(it, "第${it}句。", it * 10) }
        val scores = sentences.indices.map { (it * 0.1f) }
        val picked = SummaryPicker.pick(sentences, scores, 2)
        assertTrue(picked.size <= 2)
    }
}
