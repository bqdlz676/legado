package io.legado.app.core.a2.quote2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘句切分纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：句读断句、短句合并、超长折行标 wrapped、空段兜底、
 * 引号配对 / 配不平三态。非法类用例断言「不抛异常且落到 Invalid 或 Clamped」。
 * 每条标注改坏哪条规则会让它红。
 */
class Quote2BatchTest {

    @Test
    fun `①句读边界各成一句`() {
        // 红点：句号 / 问号处没断开，或句序错位，断言会红。
        val outcome = QuoteSplitter.split("春眠不觉晓，处处闻啼鸟。夜来风雨声，花落知多少。")
        assertTrue(outcome is QuoteSplitter.SplitOutcome.Assumed)
        val sentences = (outcome as QuoteSplitter.SplitOutcome.Assumed).sentences
        assertEquals(2, sentences.size)
        assertEquals("春眠不觉晓，处处闻啼鸟。", sentences[0].text)
    }

    @Test
    fun `②上限内相邻小句合并为一句`() {
        // 红点：可合并的短句被硬拆，句数偏多，断言会红。
        val outcome = QuoteSplitter.split("你好。世界。", maxChars = 20)
        assertTrue(outcome is QuoteSplitter.SplitOutcome.Assumed)
        assertEquals(1, (outcome as QuoteSplitter.SplitOutcome.Assumed).sentences.size)
    }

    @Test
    fun `③超长摘句折行且各片标 wrapped 回执 Clamped`() {
        // 红点：超长句不折行，或折行片未标 wrapped，断言会红。
        val outcome = QuoteSplitter.split("字".repeat(100), maxChars = 40)
        assertTrue(outcome is QuoteSplitter.SplitOutcome.Clamped)
        val clamped = outcome as QuoteSplitter.SplitOutcome.Clamped
        assertEquals(3, clamped.sentences.size)
        assertTrue(clamped.sentences.all { it.wrapped })
        assertEquals(3, clamped.wrappedCount)
    }

    @Test
    fun `④纯空白段落判 Invalid 兜底空表`() {
        // 红点：空白段落仍切出空句，断言会红。
        val outcome = QuoteSplitter.split("   \n\t ")
        assertTrue(outcome is QuoteSplitter.SplitOutcome.Invalid)
        assertTrue((outcome as QuoteSplitter.SplitOutcome.Invalid).fallback.isEmpty())
    }

    @Test
    fun `⑤空字符串判 Invalid`() {
        // 红点：空串走进分句循环出零长句，断言会红。
        val outcome = QuoteSplitter.split("")
        assertTrue(outcome is QuoteSplitter.SplitOutcome.Invalid)
    }

    @Test
    fun `⑥字数上限非正回落默认上限`() {
        // 红点：非正上限把所有句判成超长，断言会红。
        val outcome = QuoteSplitter.split("短。短。", maxChars = 0)
        assertTrue(outcome is QuoteSplitter.SplitOutcome.Assumed)
        assertEquals(1, (outcome as QuoteSplitter.SplitOutcome.Assumed).sentences.size)
    }

    @Test
    fun `⑦长文本折片按上限切片`() {
        // 红点：折片边界错位，断言会红。
        val chunks = QuoteSplitter.wrapLong("abcdefghij", maxChars = 3)
        assertEquals(listOf("abc", "def", "ghi", "j"), chunks)
    }

    @Test
    fun `⑧摘句是否在上限内判定`() {
        // 红点：上限内 / 超长判定反了，断言会红。
        assertTrue(QuoteSplitter.fitsWithin("短", maxChars = 10))
        assertFalse(QuoteSplitter.fitsWithin("长句".repeat(20), maxChars = 10))
    }

    @Test
    fun `⑨折行片计数只数 wrapped 标记`() {
        // 红点：折行计数混入普通句，断言会红。
        val sentences = listOf(
            QuoteSplitter.QuoteSentence("甲", 0, wrapped = false),
            QuoteSplitter.QuoteSentence("乙", 1, wrapped = true),
            QuoteSplitter.QuoteSentence("丙", 2, wrapped = true),
        )
        assertEquals(2, QuoteSplitter.countWrapped(sentences))
        assertEquals(0, QuoteSplitter.countWrapped(emptyList()))
    }

    @Test
    fun `⑩引号配平返回 Assumed 出配对表`() {
        // 红点：配平文本被判配不平，断言会红。
        val outcome = QuotePairing.match("他说「山水有清音」，又写道“松风吹解带”。")
        assertTrue(outcome is QuotePairing.PairOutcome.Assumed)
        assertEquals(2, (outcome as QuotePairing.PairOutcome.Assumed).pairs.size)
    }

    @Test
    fun `⑪引号数量不齐返回 Clamped 带未闭合数`() {
        // 红点：悬空引号被当成配平，断言会红。
        val outcome = QuotePairing.match("只剩「开引号没有闭。")
        assertTrue(outcome is QuotePairing.PairOutcome.Clamped)
        assertEquals(1, (outcome as QuotePairing.PairOutcome.Clamped).unbalanced)
    }

    @Test
    fun `⑫空文本配对返回 Invalid`() {
        // 红点：空文本走进配对循环出空对，断言会红。
        val outcome = QuotePairing.match("")
        assertTrue(outcome is QuotePairing.PairOutcome.Invalid)
    }

    @Test
    fun `⑬配平判定开闭数量相等`() {
        // 红点：配平判定方向反了，断言会红。
        assertTrue(QuotePairing.isBalanced("「一对引号」"))
        assertFalse(QuotePairing.isBalanced("「只有开引号"))
        assertFalse(QuotePairing.isBalanced(""))
    }

    @Test
    fun `⑭配对片段提取配平时取引号内文本`() {
        // 红点：片段漏取或带引号本身，断言会红。
        val fragments = QuotePairing.quotedFragments("他说「山水有清音」。")
        assertEquals(listOf("山水有清音"), fragments)
        assertTrue(QuotePairing.quotedFragments("「不配平").isEmpty())
    }

    @Test
    fun `⑮记录器按三态分桶归集`() {
        // 红点：切分 / 配对回执混桶计数，快照各桶对不上，断言会红。
        val recorder = QuoteBlockStats.Recorder()
        recorder.recordSplit(QuoteSplitter.split("春眠不觉晓。"))
        recorder.recordSplit(QuoteSplitter.split("字".repeat(100), maxChars = 40))
        recorder.recordSplit(QuoteSplitter.split("  "))
        recorder.recordPair(QuotePairing.match("「一对引号」"))
        recorder.recordPair(QuotePairing.match(""))
        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.splitCount)
        assertEquals(4, snapshot.sentenceCount)
        assertEquals(3, snapshot.wrappedCount)
        assertEquals(1, snapshot.pairedCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(1, snapshot.emptyCount)
        assertTrue(recorder.hasValidEntry())
    }
}
