package io.legado.app.core.host.chimeframeform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 架形测算测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态与错误快照自洽。
 */
class ChimeframeFormHostTest {

    private val host = ChimeframeFormHost()
    private val summarizer = ChimeframeFormStatsSummarizer()

    @Test
    fun `正常输入单枚均距为架长除以枚数`() {
        val model = host.evaluate(2000.0, 400.0, 10)
        assertTrue(model.isValid)
        assertEquals(200.0, model.perBellSpacingMm, 1.0e-9)
    }

    @Test
    fun `正常输入刚度落在零一区间`() {
        val model = host.evaluate(2000.0, 400.0, 10)
        assertTrue(model.frameStiffness in 0.0..1.0)
    }

    @Test
    fun `正常输入悬挂面利用率落在零一区间`() {
        val model = host.evaluate(2000.0, 400.0, 10)
        assertTrue(model.hangerFaceUtilization in 0.0..1.0)
    }

    @Test
    fun `架长为零返回长度非法错误码`() {
        val model = host.evaluate(0.0, 400.0, 10)
        assertEquals(ChimeframeFormModel.CODE_LENGTH_INVALID, model.errorCode)
        assertFalse(model.isValid)
    }

    @Test
    fun `架高为零返回高度非法错误码`() {
        val model = host.evaluate(2000.0, 0.0, 10)
        assertEquals(ChimeframeFormModel.CODE_HEIGHT_INVALID, model.errorCode)
    }

    @Test
    fun `枚数为零返回枚数非法错误码`() {
        val model = host.evaluate(2000.0, 400.0, 0)
        assertEquals(ChimeframeFormModel.CODE_COUNT_INVALID, model.errorCode)
    }

    @Test
    fun `长度为 NaN 返回非有限错误码`() {
        val model = host.evaluate(Double.NaN, 400.0, 10)
        assertEquals(ChimeframeFormModel.CODE_NON_FINITE, model.errorCode)
    }

    @Test
    fun `高度为无穷返回非有限错误码`() {
        val model = host.evaluate(2000.0, Double.POSITIVE_INFINITY, 10)
        assertEquals(ChimeframeFormModel.CODE_NON_FINITE, model.errorCode)
    }

    @Test
    fun `架长极巨返回超量程错误码`() {
        val model = host.evaluate(2.0e10, 400.0, 10)
        assertEquals(ChimeframeFormModel.CODE_OUT_OF_RANGE, model.errorCode)
    }

    @Test
    fun `负架长返回长度非法错误码`() {
        val model = host.evaluate(-500.0, 400.0, 10)
        assertEquals(ChimeframeFormModel.CODE_LENGTH_INVALID, model.errorCode)
    }

    @Test
    fun `同批入参两次测算结果一致即幂等`() {
        val first = host.evaluate(1800.0, 360.0, 9)
        val second = host.evaluate(1800.0, 360.0, 9)
        assertEquals(first, second)
    }

    @Test
    fun `空批次汇总全零且不崩`() {
        val stats = summarizer.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.validCount)
        assertEquals(0.0, stats.avgSpacingMm, 1.0e-9)
        assertTrue(stats.errorsByCode.isEmpty())
    }

    @Test
    fun `混合批次汇总有效与错误计数正确`() {
        val list = listOf(
            host.evaluate(2000.0, 400.0, 10),
            host.evaluate(0.0, 400.0, 10),
            host.evaluate(2000.0, 0.0, 10)
        )
        val stats = summarizer.summarize(list)
        assertEquals(3, stats.total)
        assertEquals(1, stats.validCount)
        assertEquals(2, stats.errorCount)
        assertEquals(2, stats.errorsByCode.size)
    }

    @Test
    fun `单枚边界均距等于架长`() {
        val model = host.evaluate(1500.0, 300.0, 1)
        assertTrue(model.isValid)
        assertEquals(1500.0, model.perBellSpacingMm, 1.0e-9)
    }

    @Test
    fun `错误快照派生量全部归零`() {
        val model = host.evaluate(0.0, 0.0, 0)
        assertEquals(0.0, model.perBellSpacingMm, 1.0e-9)
        assertEquals(0.0, model.frameStiffness, 1.0e-9)
        assertEquals(0.0, model.hangerFaceUtilization, 1.0e-9)
    }

    @Test
    fun `错误态文案不含派生量拼接`() {
        val model = host.evaluate(Double.NaN, 400.0, 10)
        assertTrue(host.describe(model).startsWith("测算未通过"))
    }

    @Test
    fun `快照自洽性复核通过`() {
        val valid = host.evaluate(2000.0, 400.0, 10)
        val invalid = host.evaluate(0.0, 400.0, 10)
        assertTrue(host.isConsistent(valid))
        assertTrue(host.isConsistent(invalid))
    }

    @Test
    fun `assess valid grade and invalid empty grade`() {
        val valid = host.evaluate(2000.0, 400.0, 10)
        val assess = host.assess(valid)
        assertTrue(assess.stiffnessGrade in 1..3)
        assertTrue(assess.heightSpanRatio in 0.0..1.0)
        assertTrue(assess.clearanceMm >= 0.0)
        assertTrue(assess.comment.isNotEmpty())
        val badAssess = host.assess(host.evaluate(0.0, 400.0, 10))
        assertEquals(0, badAssess.stiffnessGrade)
    }

    @Test
    fun `audit messages collects all problems`() {
        val messages = host.auditMessages(0.0, 0.0, -1)
        assertEquals(3, messages.size)
    }

    @Test
    fun `error ratio mixed and empty fallback`() {
        val mixed = summarizer.summarize(listOf(
            host.evaluate(2000.0, 400.0, 10),
            host.evaluate(0.0, 400.0, 10),
            host.evaluate(2000.0, 0.0, 10),
        ))
        assertEquals(2.0 / 3.0, summarizer.errorRatio(mixed), 1e-9)
        assertEquals(0.0, summarizer.errorRatio(ChimeframeFormStats.EMPTY), 1e-9)
    }

    @Test
    fun `stiffness range balanced and utilization comment`() {
        val list = listOf(
            host.evaluate(2000.0, 400.0, 10),
            host.evaluate(2000.0, 800.0, 10),
        )
        val stats = summarizer.summarize(list)
        assertTrue(summarizer.stiffnessRange(stats) >= 0.0)
        assertTrue(summarizer.isBalanced(stats))
        assertTrue(summarizer.utilizationComment(stats).isNotEmpty())
    }

    @Test
    fun `error code set and dominant code`() {
        val list = listOf(
            host.evaluate(0.0, 400.0, 10),
            host.evaluate(0.0, 0.0, 10),
        )
        val stats = summarizer.summarize(list)
        assertTrue(summarizer.errorCodeSet(stats).contains(ChimeframeFormModel.CODE_LENGTH_INVALID))
        assertEquals(ChimeframeFormModel.CODE_LENGTH_INVALID, summarizer.dominantErrorCode(stats))
    }

    @Test
    fun `math ratio zero length and crowded gap clamp zero`() {
        assertEquals(0.0, ChimeframeFormMath.heightSpanRatio(0.0, 400.0), 1e-12)
        assertEquals(0.0, ChimeframeFormMath.clearanceRatio(100.0, 2), 1e-12)
    }

    @Test
    fun `count and dimension upper bound equality stay valid`() {
        val byCount = host.evaluate(2000.0, 400.0, ChimeframeFormModel.MAX_BELL_COUNT)
        assertTrue(byCount.isValid)
        val byLength = host.evaluate(ChimeframeFormModel.MAX_DIMENSION_MM, 400.0, 10)
        assertTrue(byLength.isValid)
    }

    @Test
    fun `stiffness grade three bands`() {
        assertEquals(1, ChimeframeAssessMath.gradeOf(0.1))
        assertEquals(2, ChimeframeAssessMath.gradeOf(0.4))
        assertEquals(3, ChimeframeAssessMath.gradeOf(0.8))
    }

    @Test
    fun `clearance comment three bands`() {
        assertEquals("留隙偏密，需防枚枚相摩", ChimeframeAssessMath.commentOf(0.1))
        assertEquals("留隙适中", ChimeframeAssessMath.commentOf(0.5))
        assertEquals("留隙偏疏，尚有排枚余地", ChimeframeAssessMath.commentOf(0.8))
    }

    @Test
    fun `clearance mm and ratio from spacing`() {
        assertEquals(80.0, ChimeframeFormMath.clearanceMm(2000.0, 10), 1e-9)
        assertEquals(0.4, ChimeframeFormMath.clearanceRatio(2000.0, 10), 1e-9)
    }

    @Test
    fun `assess ratio and clearance read back`() {
        val assess = host.assess(host.evaluate(2000.0, 400.0, 10))
        assertEquals(0.2, assess.heightSpanRatio, 1e-9)
        assertEquals(80.0, assess.clearanceMm, 1e-9)
    }

    @Test
    fun `stats average spacing matches per-bell spacing`() {
        val stats = summarizer.summarize(listOf(host.evaluate(2000.0, 400.0, 10)))
        assertEquals(200.0, stats.avgSpacingMm, 1e-9)
    }
}
