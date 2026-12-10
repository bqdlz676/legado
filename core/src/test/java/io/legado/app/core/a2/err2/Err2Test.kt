package io.legado.app.core.a2.err2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * err2 三包件（ErrorKind / ErrorExplain / ErrStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件口径：六类按关键词命中，判不出落 UNKNOWN 并保留原消息；
 * 中文词同串命中、英文不区分大小写；分类定序窄词优先；文案不含技术栈名，
 * 未分类走 fallback 原文；统计分项计数、兜底计数与平均长度对账。
 */
class Err2Test {

    /** 正常：英文网络关键词命中 NETWORK。 */
    @Test
    fun networkEnglishKeyword() {
        val result = ErrorKind.classify("read timeout while waiting")
        assertEquals(ErrorCategory.NETWORK, result.category)
    }

    /** 正常：中文网络关键词命中 NETWORK，原消息保留。 */
    @Test
    fun networkChineseKeyword() {
        val message = "网络连接中途断开"
        val result = ErrorKind.classify(message)
        assertEquals(ErrorCategory.NETWORK, result.category)
        assertEquals(message, result.message)
    }

    /** 正常：解析关键词命中 PARSE。 */
    @Test
    fun parseKeyword() {
        val result = ErrorKind.classify("failed to parse the incoming text")
        assertEquals(ErrorCategory.PARSE, result.category)
    }

    /** 正常：编码关键词命中 ENCODING。 */
    @Test
    fun encodingKeyword() {
        val result = ErrorKind.classify("unsupported charset for this bytes")
        assertEquals(ErrorCategory.ENCODING, result.category)
    }

    /** 正常：权限关键词命中 PERMISSION。 */
    @Test
    fun permissionKeyword() {
        val result = ErrorKind.classify("permission denied by the source")
        assertEquals(ErrorCategory.PERMISSION, result.category)
    }

    /** 正常：存储关键词命中 STORAGE。 */
    @Test
    fun storageKeyword() {
        val result = ErrorKind.classify("file not found on disk")
        assertEquals(ErrorCategory.STORAGE, result.category)
    }

    /** 边界：判不出的消息落 UNKNOWN，原文一字不改保留。 */
    @Test
    fun unknownPreservesOriginal() {
        val message = "the thing wobbled sideways at dusk"
        val result = ErrorKind.classify(message)
        assertEquals(ErrorCategory.UNKNOWN, result.category)
        assertEquals(message, result.message)
    }

    /** 非法输入：null 消息落 UNKNOWN，消息为空串不抛空指针。 */
    @Test
    fun nullMessageIsUnknownEmpty() {
        val result = ErrorKind.classify(null)
        assertEquals(ErrorCategory.UNKNOWN, result.category)
        assertEquals("", result.message)
    }

    /** 非法输入：纯空白消息无可命中词，落 UNKNOWN。 */
    @Test
    fun blankMessageIsUnknown() {
        val result = ErrorKind.classify("   ")
        assertEquals(ErrorCategory.UNKNOWN, result.category)
    }

    /** 正常：英文大写关键词同样命中，匹配不区分大小写。 */
    @Test
    fun uppercaseKeywordMatches() {
        val result = ErrorKind.classify("CONNECTION RESET BY PEER")
        assertEquals(ErrorCategory.NETWORK, result.category)
    }

    /** 定序：编码窄词先于解析宽词命中，复合消息归 ENCODING。 */
    @Test
    fun encodingTakesPrecedence() {
        val result = ErrorKind.classify("charset format not recognized")
        assertEquals(ErrorCategory.ENCODING, result.category)
    }

    /** 正常：已分类解释带定性短句与动作，fallback 为空。 */
    @Test
    fun explainKnownCategoryHasNoFallback() {
        val explanation = ErrorExplain.explainMessage("timeout reaching host")
        assertEquals(ErrorCategory.NETWORK, explanation.category)
        assertTrue(explanation.headline.isNotEmpty())
        assertTrue(explanation.action.isNotEmpty())
        assertEquals("", explanation.fallback)
    }

    /** 边界：未分类解释把原消息放进 fallback 供上层原文展示。 */
    @Test
    fun explainUnknownFallsBackToOriginal() {
        val message = "odd wobble"
        val explanation = ErrorExplain.explainMessage(message)
        assertEquals(ErrorCategory.UNKNOWN, explanation.category)
        assertEquals(message, explanation.fallback)
    }

    /** 正常：混合记录后六类计数与总条数对账。 */
    @Test
    fun statsCountByCategory() {
        val recorder = ErrStatsRecorder()
        recorder.record(ErrorKind.classify("timeout"))
        recorder.record(ErrorKind.classify("timeout"))
        recorder.record(ErrorKind.classify("parse fault"))
        recorder.record(ErrorKind.classify("charset issue"))
        recorder.record(ErrorKind.classify("odd wobble"))
        val stats = recorder.snapshot()
        assertEquals(2L, stats.network)
        assertEquals(1L, stats.parse)
        assertEquals(1L, stats.encoding)
        assertEquals(1L, stats.unknown)
        assertEquals(5L, stats.total)
    }

    /** 边界：UNKNOWN 同时计入 unknown 与 fallback，两者相等。 */
    @Test
    fun fallbackEqualsUnknown() {
        val recorder = ErrStatsRecorder()
        recorder.record(ErrorKind.classify("mystery one"))
        recorder.record(ErrorKind.classify("mystery two"))
        val stats = recorder.snapshot()
        assertEquals(stats.unknown, stats.fallback)
        assertEquals(2L, stats.fallback)
    }

    /** 正常：平均消息长度等于长度总和除以条数。 */
    @Test
    fun statsAverageMessageLength() {
        val recorder = ErrStatsRecorder()
        recorder.record(ClassifiedError(ErrorCategory.NETWORK, "ab"))
        recorder.record(ClassifiedError(ErrorCategory.UNKNOWN, "abcde"))
        val stats = recorder.snapshot()
        assertEquals(3.5, stats.avgMessageLength, 1e-9)
    }

    /** 边界：空累加器快照各项归零，平均长度不除零。 */
    @Test
    fun emptyRecorderSnapshotIsZero() {
        val stats = ErrStatsRecorder().snapshot()
        assertEquals(0L, stats.total)
        assertEquals(0.0, stats.avgMessageLength, 1e-9)
        assertEquals(ErrStats.Empty, stats)
    }

    /** 正常：分类表版本号非空，表内关键词总数可对账。 */
    @Test
    fun tableVersionAndSize() {
        assertTrue(ErrorKind.TABLE_VERSION.isNotEmpty())
        assertTrue(ErrorKind.tableSize() >= 6)
        assertFalse(ErrorKind.tableSize() == 0)
    }
}
