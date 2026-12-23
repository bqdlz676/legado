package io.legado.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朗读停顿策略与断句器字典感知停顿的纯 JVM 验收（规格切片-03:119-123）。
 *
 * 覆盖：典故优先于人名同字面、人名后 200、地名前后 150、虚词前 100、
 * 句末标点 400 / 逗号 200、空输入与纯标点兜底、UTF-16 代理对不切断。
 */
class TtsPausePolicyTest {

    /** 用给定命中列表构造测试词典；命中区间直接按入参下标生效。 */
    private fun dictOf(vararg hits: TtsPauseHit): TtsPauseDictionary = object : TtsPauseDictionary {
        override fun lookup(text: String, start: Int, end: Int): List<TtsPauseHit> = hits.toList()
    }

    @Test
    fun allusionOutranksNameAtSameLiteral() {
        val dict = dictOf(
            TtsPauseHit(0, 4, PauseKind.ALLUSION),
            TtsPauseHit(0, 4, PauseKind.NAME),
        )
        val segments = TtsSegmenter.segment("四面楚歌", dict)
        assertEquals(1, segments.size)
        val segment = segments.first()
        assertEquals(TtsPausePolicy.ALLUSION_PAUSE_MS, segment.pauseBeforeMs)
        assertEquals(TtsPausePolicy.ALLUSION_PAUSE_MS, segment.pauseAfterMs)
        assertEquals(PauseKind.ALLUSION, segment.pauseKind)
    }

    @Test
    fun namePauseAfterOnly() {
        val dict = dictOf(TtsPauseHit(0, 2, PauseKind.NAME))
        val segments = TtsSegmenter.segment("郑伯", dict)
        assertEquals(1, segments.size)
        val segment = segments.first()
        assertEquals(0, segment.pauseBeforeMs)
        assertEquals(TtsPausePolicy.NAME_PAUSE_MS, segment.pauseAfterMs)
        assertEquals(PauseKind.NAME, segment.pauseKind)
    }

    @Test
    fun placePauseBeforeAndAfter() {
        val dict = dictOf(TtsPauseHit(0, 1, PauseKind.PLACE))
        val segments = TtsSegmenter.segment("鄢", dict)
        assertEquals(1, segments.size)
        val segment = segments.first()
        assertEquals(TtsPausePolicy.PLACE_PAUSE_MS, segment.pauseBeforeMs)
        assertEquals(TtsPausePolicy.PLACE_PAUSE_MS, segment.pauseAfterMs)
        assertEquals(PauseKind.PLACE, segment.pauseKind)
    }

    @Test
    fun functionWordPauseBeforeOnly() {
        val segments = TtsSegmenter.segment("于鄢")
        assertEquals(1, segments.size)
        val segment = segments.first()
        assertEquals(TtsPausePolicy.FUNCTION_WORD_PAUSE_MS, segment.pauseBeforeMs)
        assertEquals(0, segment.pauseAfterMs)
        assertEquals(PauseKind.FUNCTION_WORD, segment.pauseKind)
    }

    @Test
    fun sentenceEndPauseFourHundredAndCommaTwoHundred() {
        val sentenceEnd = TtsSegmenter.segment("你好。")
        assertEquals(1, sentenceEnd.size)
        assertEquals(TtsPausePolicy.SENTENCE_END_PAUSE_MS, sentenceEnd.first().pauseAfterMs)
        assertEquals(PauseKind.PUNCTUATION, sentenceEnd.first().pauseKind)

        val comma = TtsSegmenter.segment("你好，")
        assertEquals(1, comma.size)
        assertEquals(TtsPausePolicy.COMMA_PAUSE_MS, comma.first().pauseAfterMs)
        assertEquals(PauseKind.PUNCTUATION, comma.first().pauseKind)
    }

    @Test
    fun emptyAndPurePunctuationFallback() {
        assertTrue(TtsSegmenter.segment("").isEmpty())
        assertTrue(TtsSegmenter.segment("。，！").isEmpty())
        assertTrue(TtsSegmenter.segment("   \n\t ").isEmpty())
    }

    @Test
    fun surrogatePairNotSplit() {
        // U+1F600 = 高代理 D83D + 低代理 DE00；逗号与句号为边界，代理对必须整体留在切片内。
        val text = "A😀B，C😀D。"
        val segments = TtsSegmenter.segment(text)
        assertTrue(segments.size >= 2)
        assertEquals(text, segments.joinToString("") { it.text })
        segments.forEach { segment ->
            assertTrue(Character.isHighSurrogate(segment.text.first()) ||
                !Character.isLowSurrogate(segment.text.first()))
            assertTrue(Character.isLowSurrogate(segment.text.last()) ||
                !Character.isHighSurrogate(segment.text.last()))
        }
        val joined = segments.joinToString("") { it.text }
        val emoji = "😀"
        assertTrue(joined.contains(emoji))
        assertEquals(2, joined.split(emoji).size - 1)
    }

    @Test
    fun defaultDictionaryLeavesZeroPauseWithoutPunctuation() {
        val segments = TtsSegmenter.segment("郑伯克段")
        assertEquals(1, segments.size)
        val segment = segments.first()
        assertEquals(0, segment.pauseBeforeMs)
        assertEquals(0, segment.pauseAfterMs)
        assertNull(segment.pauseKind)
    }
}
