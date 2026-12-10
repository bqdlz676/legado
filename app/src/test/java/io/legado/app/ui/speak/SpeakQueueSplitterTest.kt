package io.legado.app.ui.speak

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SpeakQueueSplitter] 纯函数单测：逐 sealed 分支与六类边界推演句末切句、超长句二次切分、
 * 段间停顿插入、切点不跨句、全角半角混排与确定性序。纯 JVM，不引平台 / 视图类型；
 * 断言都打到状态类型、原因码、条目类别、序号与文本，可失败。
 */
class SpeakQueueSplitterTest {

    private fun queued(state: SpeakQueueState): SpeakQueueState.Queued =
        state as SpeakQueueState.Queued

    private fun rejected(state: SpeakQueueState): SpeakQueueState.Rejected =
        state as SpeakQueueState.Rejected

    private fun sentenceTexts(state: SpeakQueueState): List<String> =
        queued(state).entries.filter { it.kind == SpeakEntryKind.SENTENCE }.map { it.text }

    @Test
    fun `two sentences split at ender and pause inserted between`() {
        val state = SpeakQueueSplitter.split("第一句。第二句！")
        val queued = queued(state)

        assertEquals(2, queued.sentenceCount)
        assertEquals(1, queued.pauseCount)
        assertEquals(
            listOf(SpeakEntryKind.SENTENCE, SpeakEntryKind.PAUSE, SpeakEntryKind.SENTENCE),
            queued.entries.map { it.kind },
        )
        assertEquals("第一句。", queued.entries[0].text)
        assertEquals("第二句！", queued.entries[2].text)
    }

    @Test
    fun `pause entry carries requested pause millis`() {
        val state = SpeakQueueSplitter.split("甲。乙。", pauseMillis = 200)
        val pause = queued(state).entries.first { it.kind == SpeakEntryKind.PAUSE }

        assertEquals(200, pause.pauseMillis)
        assertEquals("", pause.text)
    }

    @Test
    fun `last sentence has no trailing pause entry`() {
        val state = SpeakQueueSplitter.split("一句。两句。三句。")
        val queued = queued(state)

        assertEquals(SpeakEntryKind.SENTENCE, queued.entries.last().kind)
        assertEquals(3, queued.sentenceCount)
        assertEquals(2, queued.pauseCount)
    }

    @Test
    fun `punctuation stays attached to preceding sentence`() {
        val state = SpeakQueueSplitter.split("窗前明月光。疑是地上霜。")

        assertEquals(listOf("窗前明月光。", "疑是地上霜。"), sentenceTexts(state))
    }

    @Test
    fun `mixed full and half width enders are all recognized`() {
        val state = SpeakQueueSplitter.split("甲。乙!丙?丁；戊;")

        assertEquals(5, queued(state).sentenceCount)
        assertEquals(
            listOf("甲。", "乙!", "丙?", "丁；", "戊;"),
            sentenceTexts(state),
        )
    }

    @Test
    fun `comma pause splits long clause at secondary boundary`() {
        val state = SpeakQueueSplitter.split("一二三四五六，七八九十十一，十二。", maxSentenceChars = 4)
        val clauses = sentenceTexts(state)

        assertTrue(clauses.size >= 3)
        assertTrue(clauses.any { it.endsWith("，") })
        assertEquals("一二三四五六，七八九十十一，十二。", clauses.joinToString(""))
    }

    @Test
    fun `single overlong punctuation free sentence cuts deterministically without losing chars`() {
        val body = "甲".repeat(300)
        val first = SpeakQueueSplitter.split(body, maxSentenceChars = 120)
        val second = SpeakQueueSplitter.split(body, maxSentenceChars = 120)

        val chunks = sentenceTexts(first)
        assertEquals(3, chunks.size)
        assertEquals(120, chunks[0].length)
        assertEquals(120, chunks[1].length)
        assertEquals(60, chunks[2].length)
        assertEquals(body, chunks.joinToString(""))
        assertEquals(queued(second).entries, queued(first).entries)
    }

    @Test
    fun `capacity cut does not split surrogate pair`() {
        val body = "a".repeat(119) + "😀" + "b".repeat(119)
        val state = SpeakQueueSplitter.split(body, maxSentenceChars = 120)
        val chunks = sentenceTexts(state)

        assertEquals(body, chunks.joinToString(""))
        assertFalse(chunks.any { it.last().isHighSurrogate() })
        assertFalse(chunks.any { it.first().isLowSurrogate() })
    }

    @Test
    fun `plain short single sentence has no pause entry`() {
        val state = SpeakQueueSplitter.split("一句短话。")
        val queued = queued(state)

        assertEquals(1, queued.sentenceCount)
        assertEquals(0, queued.pauseCount)
        assertEquals(1, queued.entries.size)
    }

    @Test
    fun `empty text rejected as empty body`() {
        val state = SpeakQueueSplitter.split("")

        val rejected = rejected(state)
        assertEquals(SpeakRejectReason.EMPTY_TEXT, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `blank whitespace only rejected as empty body`() {
        val state = SpeakQueueSplitter.split("   \t\n  ")

        assertEquals(SpeakRejectReason.EMPTY_TEXT, rejected(state).reason)
    }

    @Test
    fun `punctuation only text rejected`() {
        val state = SpeakQueueSplitter.split("。！？，、；,.!")

        val rejected = rejected(state)
        assertEquals(SpeakRejectReason.ONLY_PUNCTUATION, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `negative pause millis rejected`() {
        val state = SpeakQueueSplitter.split("一句话。", pauseMillis = -1)

        val rejected = rejected(state)
        assertEquals(SpeakRejectReason.NEGATIVE_PAUSE, rejected.reason)
        assertTrue(rejected.message.contains("-1"))
    }

    @Test
    fun `zero and negative sentence limit rejected as invalid limit`() {
        val zero = SpeakQueueSplitter.split("一句话。", maxSentenceChars = 0)
        val negative = SpeakQueueSplitter.split("一句话。", maxSentenceChars = -5)

        assertEquals(SpeakRejectReason.INVALID_LIMIT, rejected(zero).reason)
        assertEquals(SpeakRejectReason.INVALID_LIMIT, rejected(negative).reason)
    }

    @Test
    fun `chunk over engine ceiling rejected`() {
        val body = "无标点长句".repeat(120)
        val state = SpeakQueueSplitter.split(body, maxSentenceChars = 600)

        val rejected = rejected(state)
        assertEquals(SpeakRejectReason.SENTENCE_OVER_ENGINE_LIMIT, rejected.reason)
        assertTrue(rejected.message.isNotBlank())
    }

    @Test
    fun `half width comma and period mixed order keeps original text`() {
        val state = SpeakQueueSplitter.split("hello,world.foo,bar.")

        assertEquals("hello,world.foo,bar.", sentenceTexts(state).joinToString(""))
        assertEquals(2, queued(state).sentenceCount)
    }

    @Test
    fun `enqueue event delegates to split`() {
        val event = SpeakQueueEvent.Enqueue(text = "事件入队。", maxSentenceChars = 120, pauseMillis = 200)
        val byEvent = SpeakQueueSplitter.split(event)
        val byDirect = SpeakQueueSplitter.split("事件入队。", 120, 200)

        assertEquals(queued(byDirect).entries, queued(byEvent).entries)
    }

    @Test
    fun `queued entry sequence numbers are monotonic from zero`() {
        val state = SpeakQueueSplitter.split("甲。乙。丙。")
        val entries = queued(state).entries

        assertEquals((0 until entries.size).toList(), entries.map { it.seq })
    }

    @Test
    fun `same input produces equal queued result on repeat`() {
        val first = SpeakQueueSplitter.split("床前。明月！地上？霜。")
        val second = SpeakQueueSplitter.split("床前。明月！地上？霜。")

        assertEquals(queued(first).entries, queued(second).entries)
        assertEquals(queued(first).sentenceCount, queued(second).sentenceCount)
    }

    @Test
    fun `sentence entries never merge across sentence boundary`() {
        val state = SpeakQueueSplitter.split("第一句。第二句！第三句？")
        val sentences = sentenceTexts(state)
        val enders = listOf("。", "！", "？", "；", ".", "!", "?")

        assertEquals(3, sentences.size)
        sentences.forEach { sentence ->
            assertTrue(enders.any { sentence.endsWith(it) })
        }
    }
}
