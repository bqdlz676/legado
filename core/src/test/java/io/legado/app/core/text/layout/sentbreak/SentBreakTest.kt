package io.legado.app.core.text.layout.sentbreak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 句读切分与锚点单测：标记判定、断句时机、收尾符并入、西文句点保护、未闭合引号、
 * 逐字回源、锚点反查与钳制、短句合并与拒绝、统计一致。
 *
 * 用例名即行为口径；每条注释标注改坏哪条生产规则会让它红。
 */
class SentBreakTest {

    /** ①三类标记判正确：终止 / 收尾 / 开头各归各位，普通字判 none 不当句界。 */
    @Test
    fun `marker classifies terminal closer opener and ordinary char none`() {
        val terminals = listOf('。', '！', '？', '…', '；', '：', '.', '!', '?')
        assertTrue(terminals.all { Marker.isTerminal(it) })

        val closers = listOf('」', '』', '）', '】', '》')
        assertTrue(closers.all { Marker.isCloser(it) })

        val openers = listOf('「', '『', '（', '【', '《')
        assertTrue(openers.all { Marker.isOpener(it) })

        val ordinary = listOf('春', '风', 'A', '5', ' ', '好')
        ordinary.forEach {
            assertEquals(MarkerKind.NONE, Marker.category(it))
            assertFalse(Marker.isTerminal(it))
            assertFalse(Marker.isCloser(it))
            assertFalse(Marker.isOpener(it))
        }
    }

    /** ②遇终止符立即断句：两个句号切成两句，切片区间首尾相接。 */
    @Test
    fun `breaks immediately on terminal`() {
        val result = Split.split("春天来了。桃花开了。")
        assertEquals(2, result.size)
        assertEquals("春天来了。", result[0].text)
        assertEquals("桃花开了。", result[1].text)
        assertEquals(0, result[0].start)
        assertEquals(result[0].end, result[1].start)
    }

    /** ③终止符后收尾引号括号并入本句：后半引号不丢到下一句。 */
    @Test
    fun `closer after terminal joins current sentence`() {
        val result = Split.split("他叹道：「归去来兮。」")
        assertEquals(2, result.size)
        assertEquals("「归去来兮。」", result[1].text)
        assertTrue(result[1].text.endsWith("。」"))
        assertFalse(result[1].text.startsWith('」'))
    }

    /** ④西文句点后无空格不断句：3.14 不被拆成两句，数字原样保留。 */
    @Test
    fun `western dot without space does not split number`() {
        val result = Split.split("数值3.14。")
        assertEquals(1, result.size)
        assertEquals("数值3.14。", result[0].text)
        assertTrue(result[0].text.contains("3.14"))
    }

    /** ⑤开标点未闭合：整段并入本句标 unclosed，不切出孤立引号。 */
    @Test
    fun `unclosed opener keeps whole segment flagged unclosed`() {
        val result = Split.split("「论语云：学而时习之")
        assertEquals(1, result.size)
        assertEquals("「论语云：学而时习之", result[0].text)
        assertTrue(SentenceFlag.UNCLOSED in result[0].flags)
    }

    /** ⑥所有句子拼接逐字等于原文：不丢字、不加字、不改字。 */
    @Test
    fun `joined sentences equal original verbatim`() {
        val source = "春风又绿江南岸。明月何时照我还？「阙疑未注」一段。3.14 与 5.67。"
        val result = Split.split(source)
        assertEquals(source, result.joinToString("") { it.text })
        assertTrue(result.zipWithNext().all { it.first.end == it.second.start })
    }

    /** ⑦anchor 反查：句号前后偏移落在正确句与句内序号。 */
    @Test
    fun `anchor resolves sentence index and in sentence offset`() {
        val sentences = Split.split("春天来了。桃花开了。")
        val atZero = Anchor.anchor(sentences, 0)
        assertEquals(0, atZero?.sentenceIndex)
        assertEquals(0, atZero?.charIndex)

        val atBoundary = Anchor.anchor(sentences, 5)
        assertEquals(1, atBoundary?.sentenceIndex)
        assertEquals(0, atBoundary?.charIndex)

        val inside = Anchor.anchor(sentences, 7)
        assertEquals(1, inside?.sentenceIndex)
        assertEquals(2, inside?.charIndex)
    }

    /** ⑧anchor 越界钳首末句标 clamped；句首标 atStart；空句表判 invalid 返 null。 */
    @Test
    fun `anchor clamps out of range flags at start and invalid on empty`() {
        val sentences = Split.split("春天来了。桃花开了。")

        val beforeFirst = requireNotNull(Anchor.anchor(sentences, -3)) { "钳首锚点应在场" }
        assertEquals(0, beforeFirst.sentenceIndex)
        assertTrue(AnchorFlag.CLAMPED in beforeFirst.flags)

        val afterLast = requireNotNull(Anchor.anchor(sentences, 99)) { "钳末锚点应在场" }
        assertEquals(sentences.lastIndex, afterLast.sentenceIndex)
        assertTrue(AnchorFlag.CLAMPED in afterLast.flags)

        val atStart = requireNotNull(Anchor.anchor(sentences, 5)) { "句首锚点应在场" }
        assertTrue(AnchorFlag.AT_START in atStart.flags)

        assertNull(Anchor.anchor(emptyList(), 0))
    }

    /** ⑨过短句与相邻句合并标 shortMerged，被并入句计入合并数。 */
    @Test
    fun `short sentence merges with neighbor flagged short merged`() {
        val sentences = listOf(
            Sentence("好。", 0, 2),
            Sentence("春风又绿江南岸。", 2, 10),
        )
        val result = Merge.merge(sentences, maxChars = 20)
        assertEquals(1, result.sentences.size)
        assertEquals("好。春风又绿江南岸。", result.sentences[0].text)
        assertTrue(SentenceFlag.SHORT_MERGED in result.sentences[0].flags)
        assertEquals(1, result.mergedIntoCount)
        assertEquals(0, result.refusedCount)
    }

    /** ⑩合并超 maxChars 标 refused 不合并；maxChars ≤0 回落不限。 */
    @Test
    fun `merge over limit refused and non positive limit falls back unlimited`() {
        val sentences = listOf(
            Sentence("好。", 0, 2),
            Sentence("春风又绿江南岸。", 2, 10),
        )

        val tightLimit = 3
        val limitUnavailable = 0

        val refused = Merge.merge(sentences, maxChars = tightLimit)
        assertEquals(2, refused.sentences.size)
        assertEquals("好。", refused.sentences[0].text)
        assertTrue(SentenceFlag.REFUSED in refused.sentences[0].flags)
        assertEquals(1, refused.refusedCount)
        assertEquals(0, refused.mergedIntoCount)

        val unlimited = Merge.merge(sentences, maxChars = limitUnavailable)
        assertTrue(unlimited.invalid)
        assertEquals(sentences, unlimited.sentences)
        assertEquals(0, unlimited.mergedIntoCount)
    }

    /** ⑪统计与输入一致：句数、标记次数、平均 / 最长句长、被并入句数对得上。 */
    @Test
    fun `stats match input`() {
        val source = "春天来了。桃花开了。"
        val sentences = Split.split(source)
        val anchorZero = requireNotNull(Anchor.anchor(sentences, 0)) { "首句锚点应在场" }
        val anchorFive = requireNotNull(Anchor.anchor(sentences, 5)) { "句中锚点应在场" }
        val anchorEnd = requireNotNull(Anchor.anchor(sentences, 99)) { "末句锚点应在场" }
        val anchors = listOf(anchorZero, anchorFive, anchorEnd)
        val merge = Merge.merge(sentences, maxChars = 20)

        val stats = SentBreakStats.from(source, merge.sentences, anchors, merge)
        assertEquals(source.length, stats.sourceLength)
        assertEquals(2, stats.sentenceCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(2, stats.atStartCount)
        assertEquals(0, stats.unclosedCount)
        assertEquals(0, stats.shortMergedCount)
        assertEquals(0, stats.refusedCount)
        assertEquals(5.0, stats.averageLength, 0.0001)
        assertEquals(5, stats.longestLength)
        assertEquals(0, stats.mergedIntoCount)
    }
}
