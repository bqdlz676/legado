package io.legado.app.core.a2.indent2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * indent2 三件（IndentKernel2 / Model / Indent2Stats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：空格单位取 gcd；纯制表单位 1；全空行推定；混用基准未知；
 * 超宽单位夹回 4；层级跳变收回上一层 +1；宽度残差推定；行宽四档直方。
 */
class Indent2Test {

    /** 正例：纯空格 4/8 深度，gcd 推断单位 4，基准空格，PLAIN。 */
    @Test
    fun inferUnitFourSpacesPlain() {
        val unit = IndentKernel2.inferUnit(listOf("aaa", "    bbb", "        ccc"))
        assertEquals(4, unit.unit)
        assertEquals(' ', unit.basis)
        assertEquals(Indent2Probe2.PLAIN, unit.mark)
    }

    /** 正例：2/4 深度推断单位 2。 */
    @Test
    fun inferUnitTwoSpacesPlain() {
        val unit = IndentKernel2.inferUnit(listOf("x", "  y", "    z"))
        assertEquals(2, unit.unit)
        assertEquals(' ', unit.basis)
        assertEquals(Indent2Probe2.PLAIN, unit.mark)
    }

    /** 正例：纯制表符缩进，单位 1，基准制表符。 */
    @Test
    fun inferUnitTabsPlain() {
        val unit = IndentKernel2.inferUnit(listOf("a", "\tb", "\t\tc"))
        assertEquals(1, unit.unit)
        assertEquals('\t', unit.basis)
        assertEquals(Indent2Probe2.PLAIN, unit.mark)
    }

    /** 兜底：全部无缩进深度，单位无法推定，ASSUMED，单位回 0。 */
    @Test
    fun inferUnitAllBlankAssumed() {
        val unit = IndentKernel2.inferUnit(listOf("", ""))
        assertEquals(0, unit.unit)
        assertEquals('?', unit.basis)
        assertEquals(Indent2Probe2.ASSUMED, unit.mark)
    }

    /** 边界：空格与制表同时出现，基准未知，按 gcd 推定 ASSUMED。 */
    @Test
    fun inferUnitMixedBasisAssumed() {
        val unit = IndentKernel2.inferUnit(listOf(" a", "\tb", "\t\tc"))
        assertEquals('?', unit.basis)
        assertEquals(Indent2Probe2.ASSUMED, unit.mark)
    }

    /** 钳制：gcd 12 超出常见带 8，夹回标准档 4，标 CLAMPED。 */
    @Test
    fun inferUnitWideGcdClamped() {
        val unit = IndentKernel2.inferUnit(
            listOf("a", "            b", "                        c")
        )
        assertEquals(4, unit.unit)
        assertEquals(Indent2Probe2.CLAMPED, unit.mark)
    }

    /** 非法：空行表推断单位回 0，标 INVALID。 */
    @Test
    fun inferUnitEmptyInvalid() {
        val unit = IndentKernel2.inferUnit(emptyList())
        assertEquals(0, unit.unit)
        assertEquals(Indent2Probe2.INVALID, unit.mark)
    }

    /** 正例：正常三层嵌套层级 0/1/2，全 PLAIN。 */
    @Test
    fun repairLevelsNormalNesting() {
        val lines = IndentKernel2.repairLevels(listOf("root", "    child", "        grand"), 4)
        assertEquals(0, lines[0].level)
        assertEquals(1, lines[1].level)
        assertEquals(2, lines[2].level)
        assertTrue(lines.all { it.mark == Indent2Probe2.PLAIN })
    }

    /** 边界：一层直跳两层，收回为上一层 +1，标 CLAMPED。 */
    @Test
    fun repairLevelsOverJumpClamped() {
        val lines = IndentKernel2.repairLevels(listOf("root", "        deep"), 4)
        assertEquals(0, lines[0].level)
        assertEquals(1, lines[1].level)
        assertEquals(Indent2Probe2.CLAMPED, lines[1].mark)
    }

    /** 边界：缩进宽度不能被单位整除，层级向下取整，标 ASSUMED。 */
    @Test
    fun repairLevelsResidualAssumed() {
        val lines = IndentKernel2.repairLevels(listOf("root", "      mix"), 4)
        assertEquals(1, lines[1].level)
        assertEquals(Indent2Probe2.ASSUMED, lines[1].mark)
    }

    /** 非法：单位非正时层级全部回 0，逐行标 INVALID。 */
    @Test
    fun repairLevelsInvalidUnit() {
        val lines = IndentKernel2.repairLevels(listOf("root", "    child"), 0)
        assertTrue(lines.all { it.level == 0 && it.mark == Indent2Probe2.INVALID })
    }

    /** 正例：行宽三档与四档直方对账；1 / 20 / 60 字符。 */
    @Test
    fun widthDistributionBuckets() {
        val longLine = "x".repeat(60)
        val dist = IndentKernel2.widthDistribution(listOf("a", "01234567890123456789", longLine))
        assertEquals(3, dist.lineCount)
        assertEquals(60, dist.maxWidth)
        assertEquals(27.0, dist.avgWidth, 0.0)
        assertEquals(1, dist.shortCount)
        assertEquals(1, dist.mediumCount)
        assertEquals(1, dist.longCount)
        assertEquals(listOf(1, 1, 0, 1), dist.buckets)
    }

    /** 正例：空格制表同时出现在行首记混用；纯空格行不算混用。 */
    @Test
    fun mixedAnnotationCount() {
        val report = IndentKernel2.analyze(listOf(" \tb", "  plain"))
        assertEquals(1, report.mixedCount)
        assertTrue(report.lines[0].mixed)
        assertFalse(report.lines[1].mixed)
    }

    /** 边界：整份标记按 INVALID > CLAMPED > ASSUMED > PLAIN 收口，跳变优先于残差。 */
    @Test
    fun analyzeReportMarkPriority() {
        val report = IndentKernel2.analyze(listOf("root", "        deep", "      mid"))
        assertEquals(3, report.width.lineCount)
        assertEquals(Indent2Probe2.CLAMPED, report.mark)
        assertTrue(report.repairedCount >= 1)
    }

    /** 正常：累加器对账分析轮次、行数与三态分桶；Empty 基线全零。 */
    @Test
    fun recorderSnapshotCountersAndEmptyBaseline() {
        val report = IndentKernel2.analyze(listOf("root", "    child"))
        val recorder = Indent2Stats2Recorder()
        recorder.recordReport(report)
        recorder.recordUnit(IndentKernel2.inferUnit(listOf("a", "  b")))
        recorder.recordLine(report.lines[0])
        val snap = recorder.snapshot()
        assertEquals(3, snap.rounds)
        assertEquals(1, snap.analyzeCount)
        assertEquals(3, snap.lineCount)
        assertEquals(0, snap.mixedCount)
        assertEquals(0, snap.repairedCount)
        assertEquals(0, snap.assumedCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(0, Indent2Stats2.Empty.rounds)
        assertEquals(0, Indent2Stats2.Empty.invalidCount)
    }
}
