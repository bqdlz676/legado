package io.legado.app.core.host.doutext

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 断句契约：偏移、句数、最长句、退化分支，逐条断言。
 */
class DoutextHostTest {

    private val host = DoutextHost()

    @Test
    fun twoSentencesKeepOffsets() {
        val r = host.split("学而时习之。不亦说乎？") as DoutextResult.Ready
        assertEquals(2, r.sentences.size)
        assertEquals(0, r.sentences[0].start)
        assertEquals(6, r.sentences[0].end)
        assertEquals(6, r.sentences[1].start)
        // 原句「学而时习之。不亦说乎？」共 11 字，末句 end=11、charCount=11（DoutextHost:62）
        assertEquals(11, r.sentences[1].end)
        assertEquals(11, r.charCount)
    }

    @Test
    fun terminatorRecordedPerSentence() {
        val r = host.split("学而时习之。不亦说乎？") as DoutextResult.Ready
        assertEquals('。', r.sentences[0].terminator)
        assertEquals('？', r.sentences[1].terminator)
    }

    @Test
    fun consecutiveTerminatorsStayInOneSentence() {
        val r = host.split("好！！善。") as DoutextResult.Ready
        assertEquals(2, r.sentences.size)
        assertEquals('！', r.sentences[0].terminator)
    }

    @Test
    fun tailWithoutTerminatorIsKept() {
        val r = host.split("甲乙丙") as DoutextResult.Ready
        assertEquals(1, r.sentences.size)
        assertEquals(' ', r.sentences[0].terminator)
        assertEquals(3, r.sentences[0].end)
    }

    @Test
    fun longestSentenceIndexIsReported() {
        val r = host.split("甲。乙乙乙乙乙。") as DoutextResult.Ready
        assertEquals(1, r.longestIndex)
    }

    @Test
    fun emptyTextGivesEmptyState() {
        val r = host.split("")
        assertTrue(r is DoutextResult.Empty)
        assertEquals("dou.text.empty", (r as DoutextResult.Empty).reasonKey)
    }

    @Test
    fun onlyTerminatorsGivesNoSentence() {
        val r = host.split("。。。")
        assertTrue(r is DoutextResult.Empty)
    }

    @Test
    fun tooLongTextFails() {
        val big = "甲".repeat(DoutextHost.MAX_CHARS + 1)
        val r = host.split(big)
        assertTrue(r is DoutextResult.Failed)
        assertEquals(1, (r as DoutextResult.Failed).code)
    }

    @Test
    fun colonsAndSemicolonsAlsoSplit() {
        val r = host.split("甲；乙：丙") as DoutextResult.Ready
        assertEquals(3, r.sentences.size)
    }

    @Test
    fun countWorksOnReadyAndEmpty() {
        assertEquals(2, host.count(host.split("甲。乙。")))
        assertEquals(0, host.count(host.split("")))
    }

    @Test
    fun statsAccumulateSentences() {
        val s = DoutextStats.of(host.split("甲。乙。"))
        assertEquals(1, s.readyCount)
        assertEquals(2, s.sentenceTotal)
        assertEquals(4, s.charTotal)
        assertEquals(2, s.avgLength)
    }

    @Test
    fun longestTextReturnsLongestSentence() {
        val r = host.split("甲。乙乙乙乙。")
        assertEquals("乙乙乙乙。", host.longestText(r))
    }

    @Test
    fun estimateMsCountsCharacters() {
        val r = host.split("甲。乙。")
        assertEquals(8L, host.estimateMs(r, 2))
        assertEquals(0L, host.estimateMs(host.split(""), 2))
        assertEquals(0L, host.estimateMs(r, 0))
    }

    @Test
    fun stateNamesAreFixed() {
        assertEquals("Ready", DoutextStats.stateOf(host.split("甲。")))
        assertEquals("Empty", DoutextStats.stateOf(host.split("")))
    }

    // 对账 · 空句与超长分别进 empty/failed 计数。
    @Test
    fun `stats empty and failed counts`() {
        val empty = DoutextStats.of(host.split(""))
        val failed = DoutextStats.of(host.split("甲".repeat(DoutextHost.MAX_CHARS + 1)))
        assertEquals(1, empty.emptyCount)
        assertEquals(1, failed.failedCount)
    }

    // 对账 · 无可断内容时最长句文本回空串，不伪造句面。
    @Test
    fun `longestText empty result returns blank`() {
        assertEquals("", host.longestText(host.split("")))
    }
}
