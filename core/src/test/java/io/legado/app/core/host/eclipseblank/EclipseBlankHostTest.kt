package io.legado.app.core.host.eclipseblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * eclipseblank 宿主测试。
 * 覆盖：六种空态正例、非法值清洗（NaN/无穷/负值/负计数）、兜底标记、幂等与统计聚合。
 */
class EclipseBlankHostTest {

    private val host = EclipseBlankHost()
    private val stats = EclipseBlankStatsCalculator()

    @Test
    fun `空采样报告亮度时长归零并标记兜底`() {
        val report = host.empty().report
        assertEquals("空采样", report.caseTag)
        assertEquals(0, report.sampleCount)
        assertEquals(0.0, report.safeBrightness, 1.0e-9)
        assertEquals(0.0, report.safeDuration, 1.0e-9)
        assertTrue(report.fallbackApplied)
    }

    @Test
    fun `单点报告时长记零亮度保留夹取`() {
        val report = host.single(1, 0.6, 9.0).report
        assertEquals("单点", report.caseTag)
        assertEquals(0.0, report.safeDuration, 1.0e-9)
        assertEquals(0.6, report.safeBrightness, 1.0e-9)
    }

    @Test
    fun `静止报告标记位移为零并保留时长`() {
        val report = host.stationary(4, 0.4, 12.0).report
        assertEquals("静止目标", report.levelTag)
        assertEquals(12.0, report.safeDuration, 1.0e-9)
    }

    @Test
    fun `角度全 NaN 报告亮度时长归零`() {
        val report = host.allNaN(3).report
        assertEquals("角度无效", report.levelTag)
        assertEquals(0.0, report.safeBrightness, 1.0e-9)
        assertEquals(0.0, report.safeDuration, 1.0e-9)
    }

    @Test
    fun `极亮报告截断到上限一`() {
        val report = host.extremeBright(2, 1.5, 8.0).report
        assertEquals("极亮截断", report.levelTag)
        assertEquals(1.0, report.safeBrightness, 1.0e-9)
    }

    @Test
    fun `极暗报告亮度归零`() {
        val report = host.extremeDark(2, -0.2, 8.0).report
        assertEquals("极暗归零", report.levelTag)
        assertEquals(0.0, report.safeBrightness, 1.0e-9)
    }

    @Test
    fun `解析结果永不为 null`() {
        val state = host.resolve(
            EclipseBlankInput(EclipseBlankCase.STATIONARY, 2, 0.3, 5.0)
        )
        assertNotNull(state)
        assertNotNull(state.report)
    }

    @Test
    fun `NaN 亮度清洗为零`() {
        val report = host.stationary(2, Double.NaN, 5.0).report
        assertEquals(0.0, report.safeBrightness, 1.0e-9)
    }

    @Test
    fun `无穷时长清洗为零`() {
        val report = host.stationary(2, 0.3, Double.POSITIVE_INFINITY).report
        assertEquals(0.0, report.safeDuration, 1.0e-9)
    }

    @Test
    fun `负采样计数归零`() {
        val report = host.single(-3, 0.3, 5.0).report
        assertEquals(0, report.sampleCount)
    }

    @Test
    fun `空态与无效角度均启用兜底`() {
        val empty = host.empty().report
        val nan = host.allNaN(2).report
        assertTrue(empty.fallbackApplied)
        assertTrue(nan.fallbackApplied)
    }

    @Test
    fun `每份报告都带处置说明`() {
        val reports = listOf(
            host.empty().report,
            host.single(1, 0.5, 3.0).report,
            host.stationary(2, 0.5, 4.0).report,
            host.allNaN(2).report,
            host.extremeBright(2, 1.2, 4.0).report,
            host.extremeDark(2, -0.1, 4.0).report
        )
        assertTrue(reports.all { it.notes.isNotEmpty() })
    }

    @Test
    fun `重复解析结果幂等`() {
        val first = host.stationary(3, 0.4, 7.0).report
        val second = host.stationary(3, 0.4, 7.0).report
        assertEquals(first.caseTag, second.caseTag)
        assertEquals(first.safeBrightness, second.safeBrightness, 1.0e-9)
        assertEquals(first.safeDuration, second.safeDuration, 1.0e-9)
    }

    @Test
    fun `统计聚合兜底计数与处置情形`() {
        val reports = listOf(
            host.empty().report,
            host.allNaN(2).report,
            host.extremeBright(2, 1.4, 5.0).report
        )
        val snapshot = stats.summarize(reports)
        assertEquals(3, snapshot.resolvedCount)
        assertEquals(3, snapshot.fallbackCount)
        assertEquals(3, snapshot.casesHandled.size)
    }

    @Test
    fun `极亮报告保留清洗后的时长`() {
        val report = host.extremeBright(2, 1.8, 6.5).report
        assertEquals(6.5, report.safeDuration, 1.0e-9)
    }

    @Test
    fun `统计均值按清洗后亮度计算`() {
        val reports = listOf(
            host.extremeBright(1, 1.8, 5.0).report,
            host.extremeDark(1, -0.4, 5.0).report
        )
        val snapshot = stats.summarize(reports)
        assertEquals(0.5, snapshot.averageSafeBrightness, 1.0e-9)
    }

    @Test
    fun `空态统计常量归零`() {
        assertEquals(0, EclipseBlankStats.Empty.resolvedCount)
        assertTrue(EclipseBlankStats.Empty.casesHandled.isEmpty())
    }

    @Test
    fun `缺失采样诊断为缺失且可重试`() {
        val diagnosis = host.diagnose(
            EclipseBlankInput(EclipseBlankCase.EMPTY_SAMPLES, 0, 0.0, 0.0)
        )
        assertEquals(EclipseBlankSeverity.WARN, diagnosis.severity)
        assertTrue(diagnosis.retryable)
    }

    @Test
    fun `静止诊断为提示且不可重试`() {
        val diagnosis = host.diagnose(
            EclipseBlankInput(EclipseBlankCase.STATIONARY, 4, 0.4, 12.0)
        )
        assertEquals(EclipseBlankSeverity.INFO, diagnosis.severity)
        assertFalse(diagnosis.retryable)
    }

    @Test
    fun `标准情形共六种`() {
        assertEquals(6, host.canonicalCases().size)
        assertEquals(6, host.canonicalCaseTags().size)
    }

    @Test
    fun `极值判定按阈值夹取`() {
        assertTrue(host.isExtremeBright(1.0))
        assertTrue(host.isExtremeDark(0.0))
        assertFalse(host.isExtremeBright(0.5))
        assertFalse(host.isExtremeDark(0.5))
    }

    @Test
    fun `清洗三元组统一兜底口径`() {
        val guarded = host.guardInput(-2, Double.NaN, -3.0)
        assertEquals(0, guarded.first)
        assertEquals(0.0, guarded.second, 1.0e-9)
        assertEquals(0.0, guarded.third, 1.0e-9)
    }

    @Test
    fun `情形描述拼接标签与严重度`() {
        assertEquals("静止（提示）", host.describeCase(EclipseBlankCase.STATIONARY))
    }

    @Test
    fun `批量诊断保持入参顺序`() {
        val inputs = listOf(
            EclipseBlankInput(EclipseBlankCase.ALL_NAN, 2, Double.NaN, 0.0),
            EclipseBlankInput(EclipseBlankCase.EXTREME_DARK, 2, -0.1, 4.0)
        )
        val diagnoses = host.batchDiagnose(inputs)
        assertEquals(2, diagnoses.size)
        assertEquals("角度全NaN", diagnoses[0].caseTag)
        assertEquals("极暗", diagnoses[1].caseTag)
    }

    @Test
    fun `统计快照计入可重试与告警条数`() {
        val reports = listOf(
            host.empty().report,
            host.allNaN(2).report,
            host.extremeBright(2, 1.4, 5.0).report
        )
        val diagnoses = host.batchDiagnose(
            listOf(
                EclipseBlankInput(EclipseBlankCase.EMPTY_SAMPLES, 0, 0.0, 0.0),
                EclipseBlankInput(EclipseBlankCase.ALL_NAN, 2, Double.NaN, 0.0),
                EclipseBlankInput(EclipseBlankCase.EXTREME_BRIGHT, 2, 1.4, 5.0)
            )
        )
        val snapshot = stats.summarize(reports, diagnoses)
        assertEquals(2, snapshot.retryableCount)
        assertEquals(1, snapshot.warnCount)
        assertEquals(2.0 / 3.0, snapshot.retryableRate, 1.0e-9)
    }

    @Test
    fun `NaN 亮度既不判极亮也不判极暗`() {
        assertFalse(host.isExtremeBright(Double.NaN))
        assertFalse(host.isExtremeDark(Double.NaN))
    }

    @Test
    fun `静取报告与统计亮度极值兜底占比`() {
        val bright = host.extremeBright(1, 1.8, 5.0).report
        val dark = host.extremeDark(1, -0.4, 5.0).report
        val quiet = host.resolveQuietly(
            EclipseBlankInput(EclipseBlankCase.STATIONARY, 2, 0.3, 5.0)
        )
        assertEquals("静止", quiet.caseTag)
        val snapshot = stats.summarize(listOf(bright, dark))
        assertEquals(0.0, snapshot.minSafeBrightness, 1.0e-9)
        assertEquals(1.0, snapshot.maxSafeBrightness, 1.0e-9)
        assertEquals(1.0, snapshot.fallbackRate, 1.0e-9)
    }

    @Test
    fun `情形标签顺序严重度标签去重`() {
        assertEquals("空采样", host.canonicalCaseTags().first())
        assertEquals("提示", host.severityLabel(EclipseBlankCase.STATIONARY))
        val diagnoses = host.batchDiagnose(
            listOf(
                EclipseBlankInput(EclipseBlankCase.EMPTY_SAMPLES, 0, 0.0, 0.0),
                EclipseBlankInput(EclipseBlankCase.ALL_NAN, 2, Double.NaN, 0.0)
            )
        )
        val snapshot = stats.summarize(listOf(host.empty().report), diagnoses)
        assertEquals(listOf("缺失", "兜底"), snapshot.severityLabels)
    }
}
