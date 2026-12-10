package io.legado.app.core.host.loomshuttleform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 构件核算 Host 自测：覆盖正常投影、角度边界、非法入参、幂等与空态兜底。
 */
class FormHostTest {

    private val host = FormHost()

    @Test
    fun `零角有效冲程等于构件原长`() {
        val result = host.analyze(FormModel(100.0, 40.0, 0.0))
        assertEquals(FormModel.FormCode.OK, result.code)
        assertEquals(100.0, result.stats.effectiveStrokeMm, 1.0E-9)
    }

    @Test
    fun `零角纵向偏摆为零`() {
        val result = host.analyze(FormModel(100.0, 40.0, 0.0))
        assertEquals(0.0, result.stats.longitudinalSwingMm, 1.0E-9)
        assertEquals(0.0, result.stats.lateralSwingMm, 1.0E-9)
    }

    @Test
    fun `有效冲程不超过构件原长`() {
        val result = host.analyze(FormModel(100.0, 40.0, 30.0))
        assertTrue(result.stats.strokeWithinLength(100.0))
    }

    @Test
    fun `直角边界冲程趋零偏摆趋全长`() {
        val result = host.analyze(FormModel(100.0, 40.0, 90.0))
        assertEquals(0.0, result.stats.effectiveStrokeMm, 1.0E-6)
        assertEquals(100.0, result.stats.longitudinalSwingMm, 1.0E-6)
    }

    @Test
    fun `三十度横向偏摆按宽度正弦投影`() {
        val result = host.analyze(FormModel(100.0, 40.0, 30.0))
        val expected = 40.0 * sin(Math.toRadians(30.0))
        assertEquals(expected, result.stats.lateralSwingMm, 1.0E-9)
    }

    @Test
    fun `三十度冲程按长度余弦投影`() {
        val result = host.analyze(FormModel(100.0, 40.0, 30.0))
        val expected = 100.0 * cos(Math.toRadians(30.0))
        assertEquals(expected, result.stats.effectiveStrokeMm, 1.0E-9)
    }

    @Test
    fun `负长度返回非法长度码不抛异常`() {
        val result = host.analyze(FormModel(-10.0, 40.0, 0.0))
        assertEquals(FormModel.FormCode.INVALID_LENGTH, result.code)
    }

    @Test
    fun `负宽度返回非法宽度码`() {
        val result = host.analyze(FormModel(100.0, -4.0, 0.0))
        assertEquals(FormModel.FormCode.INVALID_WIDTH, result.code)
    }

    @Test
    fun `角度超九十度返回非法角度码`() {
        val result = host.analyze(FormModel(100.0, 40.0, 120.0))
        assertEquals(FormModel.FormCode.INVALID_ANGLE, result.code)
    }

    @Test
    fun `长度为 NaN 返回 NaN 入参码`() {
        val result = host.analyze(FormModel(Double.NaN, 40.0, 0.0))
        assertEquals(FormModel.FormCode.NAN_INPUT, result.code)
    }

    @Test
    fun `尺寸超上限返回越界码`() {
        val result = host.analyze(FormModel(200000.0, 40.0, 0.0))
        assertEquals(FormModel.FormCode.DIM_OUT_OF_RANGE, result.code)
    }

    @Test
    fun `非法入参结果对象非空且数值为兜底零值`() {
        val result = host.analyze(FormModel(-1.0, -1.0, 200.0))
        assertNotNull(result.stats)
        assertEquals(0.0, result.stats.effectiveStrokeMm, 1.0E-9)
    }

    @Test
    fun `同一入参两次核算结果一致幂等`() {
        val first = host.analyze(FormModel(100.0, 40.0, 30.0))
        val second = host.analyze(FormModel(100.0, 40.0, 30.0))
        assertEquals(first.stats.effectiveStrokeMm, second.stats.effectiveStrokeMm, 1.0E-12)
        assertEquals(first.stats.toleranceMarginMm, second.stats.toleranceMarginMm, 1.0E-12)
    }

    @Test
    fun `裸值入口与模型入口结果一致`() {
        val byModel = host.analyze(FormModel(100.0, 40.0, 15.0))
        val byRaw = host.analyzeRaw(100.0, 40.0, 15.0)
        assertEquals(byModel.code, byRaw.code)
        assertEquals(byModel.stats.effectiveStrokeMm, byRaw.stats.effectiveStrokeMm, 1.0E-12)
    }

    @Test
    fun `批量核算顺序与入参一致`() {
        val models = listOf(
            FormModel(100.0, 40.0, 0.0),
            FormModel(-1.0, 40.0, 0.0),
            FormModel(80.0, 30.0, 45.0)
        )
        val results = host.analyzeAll(models)
        assertEquals(3, results.size)
        assertEquals(FormModel.FormCode.OK, results[0].code)
        assertEquals(FormModel.FormCode.INVALID_LENGTH, results[1].code)
        assertTrue(abs(results[2].stats.effectiveStrokeMm - 80.0 * cos(Math.PI / 4)) < 1.0E-9)
    }

    @Test
    fun `批量汇总分流合法非法与适配分级`() {
        val models = listOf(
            FormModel(100.0, 40.0, 0.0),
            FormModel(80.0, 30.0, 45.0),
            FormModel(-1.0, 40.0, 0.0)
        )
        val summary = host.summarize(models)
        assertEquals(2, summary.validCount)
        assertEquals(1, summary.invalidCount)
        assertEquals(1, summary.adequateCount)
        assertEquals(1, summary.gradeACount)
        assertEquals(1, summary.gradeCCount)
    }

    @Test
    fun `空批汇总全部归零`() {
        val summary = host.summarize(emptyList())
        assertEquals(0, summary.validCount)
        assertEquals(0, summary.adequateCount)
        assertEquals(0.0, summary.adequateRatio, 1.0E-9)
    }

    @Test
    fun `两条合法构件冲程差按入参回减`() {
        val delta = host.strokeDelta(
            FormModel(100.0, 40.0, 0.0),
            FormModel(80.0, 30.0, 0.0)
        )
        assertEquals(20.0, delta, 1.0E-9)
    }

    @Test
    fun `诊断同时列出多处命中错误码`() {
        val hits = FormModel(-1.0, -4.0, 120.0).diagnostics()
        assertTrue(hits.contains(FormModel.FormCode.INVALID_LENGTH))
        assertTrue(hits.contains(FormModel.FormCode.INVALID_WIDTH))
        assertTrue(hits.contains(FormModel.FormCode.INVALID_ANGLE))
        assertEquals(3, hits.size)
    }

    @Test
    fun `长宽比形状分长件近方宽件`() {
        assertEquals(FormModel.FormShape.LONG, FormModel(200.0, 40.0, 0.0).shape())
        assertEquals(FormModel.FormShape.SQUARE, FormModel(60.0, 60.0, 0.0).shape())
        assertEquals(FormModel.FormShape.WIDE, FormModel(40.0, 100.0, 0.0).shape())
    }

    @Test
    fun `适配评级按余量分三段`() {
        assertEquals("A", FormStats.gradeOf(6.0))
        assertEquals("B", FormStats.gradeOf(2.0))
        assertEquals("C", FormStats.gradeOf(-1.0))
    }

    @Test
    fun `负角与正角冲程偏摆对称`() {
        val plus = host.analyze(FormModel(100.0, 40.0, 30.0))
        val minus = host.analyze(FormModel(100.0, 40.0, -30.0))
        assertEquals(plus.stats.effectiveStrokeMm, minus.stats.effectiveStrokeMm, 1.0E-9)
        assertEquals(plus.stats.longitudinalSwingMm, minus.stats.longitudinalSwingMm, 1.0E-9)
    }

    @Test
    fun `loss label three bands by loss ratio`() {
        fun stats(ratio: Double) = FormStats(
            0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, ratio, "", "C", ""
        )
        assertEquals("损耗轻微", stats(0.1).lossLabel())
        assertEquals("损耗明显", stats(0.3).lossLabel())
        assertEquals("损耗严重", stats(0.6).lossLabel())
    }

    @Test
    fun `elongated and wide shape predicates`() {
        assertTrue(FormModel(200.0, 40.0, 0.0).isElongated())
        assertTrue(FormModel(40.0, 100.0, 0.0).isWide())
    }

    @Test
    fun `stroke delta returns zero when either invalid`() {
        val delta = host.strokeDelta(FormModel(-1.0, 40.0, 0.0), FormModel(80.0, 30.0, 0.0))
        assertEquals(0.0, delta, 1.0E-9)
    }

    @Test
    fun `summary max swing min margin and grade b count`() {
        val models = listOf(
            FormModel(100.0, 40.0, 0.0),
            FormModel(80.0, 30.0, 45.0),
            FormModel(-1.0, 40.0, 0.0)
        )
        val summary = host.summarize(models)
        assertEquals(80.0 * sin(Math.PI / 4), summary.maxSwingMm, 1.0E-9)
        val bMargin = 30.0 - 80.0 * sin(Math.PI / 4) - FormHost.WEAR_ALLOWANCE_MM
        assertEquals(bMargin, summary.minMarginMm, 1.0E-9)
        assertEquals(0, summary.gradeBCount)
    }
}
