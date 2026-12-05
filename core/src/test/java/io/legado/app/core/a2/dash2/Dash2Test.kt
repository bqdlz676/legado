package io.legado.app.core.a2.dash2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dash2 四件（DashModel2 / DashGlyph2 / DashNormalizer2 / DashStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：`--` 连字补成对破折；单破折 / 单省略号语境补足记推定；
 * 间隔号异写归一中点；三点串补成对省略号；句末重复超两枚压缩；超长串丢弃记钳制；
 * 空串判非法；统计对账。
 */
class Dash2Test {

    /** 正例：双连字符连字补为成对破折号，成品串精确对账。 */
    @Test
    fun doubleHyphenLigatureToDashPair() {
        val report = DashNormalizer2.normalize("--")
        assertEquals("——", report.normalized)
        assertEquals(1, report.dashPairs)
        assertEquals(1, report.rewrites.size)
        assertEquals("--", report.rewrites.first().raw)
        assertEquals("——", report.rewrites.first().fixed)
        assertEquals(0, report.rewrites.first().dropped)
        assertEquals(DashMark2.PLAIN, report.mark)
    }

    /** 推定：单破折号补足成对，记 ASSUMED。 */
    @Test
    fun loneDashExpandedAssumed() {
        val report = DashNormalizer2.normalize("—")
        assertEquals("——", report.normalized)
        assertEquals(1, report.dashPairs)
        assertEquals(DashMark2.ASSUMED, report.mark)
    }

    /** 正例：既有成对破折号原样保留，无改写回执。 */
    @Test
    fun dashPairKeptAsIs() {
        val report = DashNormalizer2.normalize("——")
        assertEquals("——", report.normalized)
        assertEquals(1, report.dashPairs)
        assertTrue(report.rewrites.isEmpty())
        assertEquals(DashMark2.PLAIN, report.mark)
    }

    /** 正例：项目符号间隔号归一中点。 */
    @Test
    fun bulletInterpunctCanonicalized() {
        val report = DashNormalizer2.normalize("•")
        assertEquals("·", report.normalized)
        assertEquals(1, report.interpuncts)
        assertEquals("•", report.rewrites.first().raw)
        assertEquals("·", report.rewrites.first().fixed)
    }

    /** 正例：片假名中点与数学点乘一并归一中点。 */
    @Test
    fun otherInterpunctVariantsCanonicalized() {
        val report = DashNormalizer2.normalize("・∙")
        assertEquals("··", report.normalized)
        assertEquals(2, report.interpuncts)
    }

    /** 正例：三点句点串补为成对省略号。 */
    @Test
    fun threeDotsToEllipsisPair() {
        val report = DashNormalizer2.normalize("...")
        assertEquals("……", report.normalized)
        assertEquals(1, report.ellipses)
    }

    /** 推定：单省略号补足成对，记 ASSUMED。 */
    @Test
    fun loneEllipsisExpandedAssumed() {
        val report = DashNormalizer2.normalize("…")
        assertEquals("……", report.normalized)
        assertEquals(1, report.ellipses)
        assertEquals(DashMark2.ASSUMED, report.mark)
    }

    /** 正例：既有成对省略号原样保留。 */
    @Test
    fun ellipsisPairKeptAsIs() {
        val report = DashNormalizer2.normalize("……")
        assertEquals("……", report.normalized)
        assertEquals(1, report.ellipses)
        assertTrue(report.rewrites.isEmpty())
        assertEquals(DashMark2.PLAIN, report.mark)
    }

    /** 钳制：四枚感叹号压缩为两枚，丢弃两枚。 */
    @Test
    fun repeatedExclamationCompressed() {
        val report = DashNormalizer2.normalize("！！！！")
        assertEquals("！！", report.normalized)
        assertEquals(1, report.compressedRuns)
        assertEquals(2, report.rewrites.first().dropped)
        assertEquals(DashMark2.CLAMPED, report.mark)
    }

    /** 钳制：三枚问号压缩为两枚，丢弃一枚。 */
    @Test
    fun repeatedQuestionCompressed() {
        val report = DashNormalizer2.normalize("？？？")
        assertEquals("？？", report.normalized)
        assertEquals(1, report.compressedRuns)
        assertEquals(1, report.rewrites.first().dropped)
    }

    /** 钳制：三连字符超长串钳为一对破折号，丢弃一枚。 */
    @Test
    fun hyphenRunClamped() {
        val report = DashNormalizer2.normalize("---")
        assertEquals("——", report.normalized)
        assertEquals(1, report.dashPairs)
        assertEquals(1, report.rewrites.first().dropped)
        assertEquals(DashMark2.CLAMPED, report.mark)
    }

    /** 钳制：三枚破折号超长串压缩为一对，丢弃一枚。 */
    @Test
    fun emDashRunClamped() {
        val report = DashNormalizer2.normalize("———")
        assertEquals("——", report.normalized)
        assertEquals(1, report.dashPairs)
        assertEquals(1, report.rewrites.first().dropped)
        assertEquals(DashMark2.CLAMPED, report.mark)
    }

    /** 边界：混合句逐类规范化，成品串与分项计数精确对账。 */
    @Test
    fun mixedSentenceNormalized() {
        val report = DashNormalizer2.normalize("他--走了•・...！！！")
        assertEquals("他——走了··……！！", report.normalized)
        assertEquals(5, report.rewrites.size)
        assertEquals(1, report.dashPairs)
        assertEquals(2, report.interpuncts)
        assertEquals(1, report.ellipses)
        assertEquals(1, report.compressedRuns)
        assertEquals(DashMark2.CLAMPED, report.mark)
    }

    /** 非法：空串与纯空白串判非法，回执各项归零。 */
    @Test
    fun blankStringIsInvalid() {
        val empty = DashNormalizer2.normalize("")
        assertTrue(empty.invalid)
        assertEquals(DashMark2.INVALID, empty.mark)
        assertEquals("", empty.normalized)
        val whitespace = DashNormalizer2.normalize(" 　\t")
        assertTrue(whitespace.invalid)
        assertEquals(DashMark2.INVALID, whitespace.mark)
        assertEquals(0, whitespace.dashPairs)
    }

    /** 统计：累加器跨三份回执分项对账，空基线各项归零。 */
    @Test
    fun recorderAccumulatesAndEmptySnapshot() {
        val recorder = DashStats2Recorder()
        recorder.record(DashNormalizer2.normalize("--"))
        recorder.record(DashNormalizer2.normalize("…"))
        recorder.record(DashNormalizer2.normalize("   "))
        val stats = recorder.snapshot()
        assertEquals(3, stats.rounds)
        assertEquals(1, stats.dashPairs)
        assertEquals(1, stats.ellipses)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.invalidCount)
        val empty = DashStats2.Empty
        assertEquals(0, empty.rounds)
        assertEquals(0, empty.dashPairs)
        assertEquals(0, empty.interpuncts)
    }
}
