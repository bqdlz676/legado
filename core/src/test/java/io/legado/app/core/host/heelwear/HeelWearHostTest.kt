package io.legado.app.core.host.heelwear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试：六类异常输入各返确定对象，另覆盖正常对照、钳位、幂等与空态统计。
 * 断言不接受 null 与异常；安全值口径按 Model/Host 注释核对。
 */
class HeelWearHostTest {

    private val host = HeelWearHost()

    @Test
    fun `空屐板三参全零归 empty board`() {
        val outcome = host.resolve(0.0, 0.0, 0.0)
        assertEquals(BlankKind.EMPTY_BOARD, outcome.kind)
        assertEquals(BlankCode.FALLBACK, outcome.code)
        assertTrue(outcome.safeLength > 0.0)
    }

    @Test
    fun `零齿高归 zero tooth`() {
        val outcome = host.resolve(200.0, 80.0, 0.0)
        assertEquals(BlankKind.ZERO_TOOTH, outcome.kind)
        assertEquals(BlankCode.FALLBACK, outcome.code)
    }

    @Test
    fun `负屐长归 negative length`() {
        val outcome = host.resolve(-12.0, 80.0, 20.0)
        assertEquals(BlankKind.NEGATIVE_LENGTH, outcome.kind)
        assertTrue(outcome.safeLength >= HeelWearSpec.MIN_DIM)
    }

    @Test
    fun `参数全 NaN 归 all nan`() {
        val outcome = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankKind.ALL_NAN, outcome.kind)
        assertTrue(outcome.safeWidth > 0.0)
    }

    @Test
    fun `极巨超长料归 oversize`() {
        val outcome = host.resolve(9000.0, 80.0, 20.0)
        assertEquals(BlankKind.OVERSIZE, outcome.kind)
        assertTrue(outcome.safeLength <= HeelWearSpec.MAX_LENGTH)
    }

    @Test
    fun `极微小料归 tiny`() {
        val outcome = host.resolve(0.5, 80.0, 20.0)
        assertEquals(BlankKind.TINY, outcome.kind)
        assertTrue(outcome.safeLength >= HeelWearSpec.MIN_DIM)
    }

    @Test
    fun `正常件原值回带 code 为 ok`() {
        val outcome = host.resolve(220.0, 85.0, 25.0)
        assertEquals(BlankKind.NORMAL, outcome.kind)
        assertEquals(BlankCode.OK, outcome.code)
        assertEquals(220.0, outcome.safeLength, 1e-9)
    }

    @Test
    fun `兜底安全值恒非负`() {
        val outcomes = listOf(
            host.resolve(-5.0, -4.0, -3.0),
            host.resolve(Double.POSITIVE_INFINITY, 90.0, 20.0),
            host.resolve(0.2, 0.2, 0.2)
        )
        outcomes.forEach {
            assertTrue(it.safeLength >= 0.0)
            assertTrue(it.safeWidth >= 0.0)
            assertTrue(it.safeHeight >= 0.0)
        }
    }

    @Test
    fun `全 NaN 回默认安全料`() {
        val outcome = host.resolve(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(HeelWearSpec.DEFAULT_LENGTH, outcome.safeLength, 1e-9)
        assertEquals(HeelWearSpec.DEFAULT_WIDTH, outcome.safeWidth, 1e-9)
        assertEquals(HeelWearSpec.DEFAULT_HEIGHT, outcome.safeHeight, 1e-9)
    }

    @Test
    fun `同输入两次兜底同类幂等`() {
        val first = host.resolve(-8.0, 70.0, 18.0)
        val second = host.resolve(-8.0, 70.0, 18.0)
        assertEquals(first.kind, second.kind)
        assertEquals(first.safeLength, second.safeLength, 1e-9)
    }

    @Test
    fun `正无穷按极巨支路收口`() {
        val outcome = host.resolve(200.0, Double.POSITIVE_INFINITY, 20.0)
        assertEquals(BlankKind.OVERSIZE, outcome.kind)
        assertTrue(outcome.safeWidth <= HeelWearSpec.MAX_WIDTH)
    }

    @Test
    fun `负宽兜底钳回下限`() {
        val outcome = host.resolve(200.0, -6.0, 20.0)
        assertEquals(BlankKind.NEGATIVE_LENGTH, outcome.kind)
        assertEquals(HeelWearSpec.MIN_DIM, outcome.safeWidth, 1e-9)
    }

    @Test
    fun `空统计快照归零且比率不除零`() {
        val stats = HeelWearStats.Empty
        assertEquals(0, stats.resolvedCount)
        assertEquals(0.0, stats.fallbackRatio, 1e-9)
        assertEquals(0.0, stats.normalRatio, 1e-9)
    }

    @Test
    fun `记录仪按六类与正常件分别挂账`() {
        val recorder = HeelWearStats.Recorder()
        recorder.record(host.resolve(0.0, 0.0, 0.0))
        recorder.record(host.resolve(200.0, 80.0, 0.0))
        recorder.record(host.resolve(-9.0, 80.0, 20.0))
        recorder.record(host.resolve(Double.NaN, Double.NaN, Double.NaN))
        recorder.record(host.resolve(9000.0, 80.0, 20.0))
        recorder.record(host.resolve(0.4, 80.0, 20.0))
        recorder.record(host.resolve(220.0, 85.0, 25.0))
        val snapshot = recorder.snapshot()
        assertEquals(7, snapshot.resolvedCount)
        assertEquals(1, snapshot.countOf(BlankKind.EMPTY_BOARD))
        assertEquals(1, snapshot.countOf(BlankKind.ZERO_TOOTH))
        assertEquals(1, snapshot.countOf(BlankKind.NEGATIVE_LENGTH))
        assertEquals(1, snapshot.countOf(BlankKind.ALL_NAN))
        assertEquals(1, snapshot.countOf(BlankKind.OVERSIZE))
        assertEquals(1, snapshot.countOf(BlankKind.TINY))
        assertEquals(1, snapshot.countOf(BlankKind.NORMAL))
    }

    @Test
    fun `回执注记文案非空`() {
        val outcome = host.resolve(10.0, 10.0, 10.0)
        assertTrue(outcome.note.isNotBlank())
    }

    @Test
    fun `兜底命中率派生值非负`() {
        val recorder = HeelWearStats.Recorder()
        recorder.record(host.resolve(Double.NaN, Double.NaN, Double.NaN))
        recorder.record(host.resolve(220.0, 85.0, 25.0))
        val snapshot = recorder.snapshot()
        assertTrue(snapshot.fallbackRatio >= 0.0)
        assertTrue(snapshot.normalRatio >= 0.0)
    }

    // 对账 · 批量报告兜底数与正常数各计一条。
    @Test
    fun `batch report splits fallback and normal counts`() {
        val report = host.batchReport(
            listOf(
                Triple(220.0, 85.0, 25.0),
                Triple(0.0, 0.0, 0.0)
            )
        )
        assertEquals(1, report.fallbackCount)
        assertEquals(1, report.normalCount)
        assertEquals(2, report.outcomes.size)
    }

    // 对账 · 类别清单七类、异常六类；回执码按正常/兜底分流。
    @Test
    fun `kind list sizes and code mapping`() {
        assertEquals(7, host.kindList().size)
        assertEquals(6, host.fallbackKindList().size)
        assertEquals(BlankCode.OK, host.codeOf(BlankKind.NORMAL))
        assertEquals(BlankCode.FALLBACK, host.codeOf(BlankKind.OVERSIZE))
    }
}
