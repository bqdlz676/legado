package io.legado.app.core.host.sinkweightblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 兜底模块测试：六类异常各落确定分支、回填安全、幂等与统计空态。 */
class SinkweightBlankHostTest {

    private val host = SinkweightBlankHost()

    @Test
    fun `空网身归入空网身分支`() {
        val result = host.resolve(BlankSpec(0.0, 0.0, 0.0))
        assertEquals(BlankCase.EMPTY_BODY, result.case)
    }

    @Test
    fun `零网高归入零网高分支`() {
        val result = host.resolve(BlankSpec(100.0, 0.0, 10.0))
        assertEquals(BlankCase.ZERO_HEIGHT, result.case)
    }

    @Test
    fun `负网目归入负网目分支`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, -3.0))
        assertEquals(BlankCase.NEGATIVE_MESH, result.case)
    }

    @Test
    fun `参数全 NaN 归入全 NaN 分支`() {
        val result = host.resolve(BlankSpec(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankCase.ALL_NAN, result.case)
    }

    @Test
    fun `极巨尺寸归入超巨分支`() {
        val result = host.resolve(BlankSpec(2_000_000.0, 50.0, 10.0))
        assertEquals(BlankCase.OVERSIZE, result.case)
    }

    @Test
    fun `极微目径归入过微分支`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 0.05))
        assertEquals(BlankCase.UNDERSIZE, result.case)
    }

    @Test
    fun `正常输入归入正常分支原值通过`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 10.0))
        assertEquals(BlankCase.NORMAL, result.case)
        assertEquals(100.0, result.recoveredLengthMm, 1e-9)
    }

    // 边界值恰好等于下限：判定式为 ` < MIN` 才判极微（Host:48-51），等于下限不命中；
    // 手算：长/高/目径均为 0.1，非零非负、未超上限、未低于下限 → NORMAL，原值通过。
    @Test
    fun `边界等于下限归入正常分支`() {
        val result = host.resolve(BlankSpec(BlankLimits.MIN_DIM_MM, BlankLimits.MIN_DIM_MM, BlankLimits.MIN_MESH_MM))
        assertEquals(BlankCase.NORMAL, result.case)
        assertEquals(BlankLimits.MIN_DIM_MM, result.recoveredLengthMm, 1e-9)
        assertEquals(BlankLimits.MIN_DIM_MM, result.recoveredHeightMm, 1e-9)
        assertEquals(BlankLimits.MIN_MESH_MM, result.recoveredMeshMm, 1e-9)
    }

    // 边界值恰好等于上限：判定式为 ` > MAX` 才判极巨（Host:42-45），等于上限不命中；
    // 手算：长/高=1_000_000、目径=500，未超上限、未低于下限 → NORMAL，原值通过。
    @Test
    fun `边界等于上限归入正常分支`() {
        val result = host.resolve(BlankSpec(BlankLimits.MAX_DIM_MM, BlankLimits.MAX_DIM_MM, BlankLimits.MAX_MESH_MM))
        assertEquals(BlankCase.NORMAL, result.case)
        assertEquals(BlankLimits.MAX_DIM_MM, result.recoveredLengthMm, 1e-9)
        assertEquals(BlankLimits.MAX_DIM_MM, result.recoveredHeightMm, 1e-9)
        assertEquals(BlankLimits.MAX_MESH_MM, result.recoveredMeshMm, 1e-9)
    }

    // 紧邻维度上界外第一值：1_000_000.0 + 1 > MAX_DIM_MM，越出闭区间，归极巨。
    @Test
    fun `紧邻维度上界外判极巨`() {
        val result = host.resolve(BlankSpec(BlankLimits.MAX_DIM_MM + 1.0, 50.0, 10.0))
        assertEquals(BlankCase.OVERSIZE, result.case)
    }

    // 紧邻目径上界外第一值：500.01 > MAX_MESH_MM=500.0，越出闭区间，归极巨。
    @Test
    fun `紧邻目径上界外判极巨`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 500.01))
        assertEquals(BlankCase.OVERSIZE, result.case)
    }

    // 紧邻目径下界外第一值：0.09 < MIN_MESH_MM=0.1，越出闭区间，归极微。
    @Test
    fun `紧邻目径下界外判极微`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 0.09))
        assertEquals(BlankCase.UNDERSIZE, result.case)
    }

    @Test
    fun `兜底结果字段全部有限且为正`() {
        val result = host.resolve(BlankSpec(Double.NaN, -2.0, 0.0))
        assertNotNull(result)
        assertTrue(result.recoveredLengthMm.isFinite())
        assertTrue(result.recoveredHeightMm.isFinite())
        assertTrue(result.recoveredMeshMm.isFinite())
        assertTrue(result.recoveredLengthMm > 0.0)
        assertTrue(result.recoveredHeightMm > 0.0)
        assertTrue(result.recoveredMeshMm > 0.0)
    }

    @Test
    fun `超巨回填压回上限`() {
        val result = host.resolve(BlankSpec(2_000_000.0, 999_999.0, 600.0))
        assertEquals(BlankLimits.MAX_DIM_MM, result.recoveredLengthMm, 1e-9)
        assertEquals(BlankLimits.MAX_MESH_MM, result.recoveredMeshMm, 1e-9)
    }

    @Test
    fun `过微回填抬到下限`() {
        val result = host.resolve(BlankSpec(0.05, 0.05, 0.05))
        assertEquals(BlankLimits.MIN_DIM_MM, result.recoveredLengthMm, 1e-9)
        assertEquals(BlankLimits.MIN_MESH_MM, result.recoveredMeshMm, 1e-9)
    }

    @Test
    fun `同输入两次兜底幂等一致`() {
        val spec = BlankSpec(80.0, 0.0, -1.0)
        assertEquals(host.resolve(spec), host.resolve(spec))
    }

    @Test
    fun `分类结果与结果类别一致`() {
        val spec = BlankSpec(10.0, 20.0, 30.0)
        assertEquals(host.classify(spec), host.resolve(spec).case)
    }

    @Test
    fun `单项 NaN 回填安全值不抛异常`() {
        val result = host.resolve(BlankSpec(Double.NaN, 40.0, 8.0))
        assertTrue(result.recoveredLengthMm.isFinite())
        assertTrue(host.recoveredIsSafe(result))
    }

    @Test
    fun `超粗目径归入超巨分支`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 800.0))
        assertEquals(BlankCase.OVERSIZE, result.case)
    }

    @Test
    fun `统计聚合器记录六类且空态基线非空`() {
        val accumulator = BlankStatsAccumulator()
        assertTrue(accumulator.isEmpty())
        val cases = listOf(
            BlankSpec(0.0, 0.0, 0.0),
            BlankSpec(100.0, 0.0, 10.0),
            BlankSpec(100.0, 50.0, -3.0),
            BlankSpec(Double.NaN, Double.NaN, Double.NaN),
            BlankSpec(2_000_000.0, 50.0, 10.0),
            BlankSpec(100.0, 50.0, 0.05)
        )
        cases.forEach { accumulator.record(host.resolve(it)) }
        val stats = accumulator.snapshot()
        assertEquals(6, stats.resolvedCount)
        assertEquals(1, accumulator.countOf(BlankCase.EMPTY_BODY))
        assertNotNull(BlankStats.Empty)
        assertTrue(accumulator.fallbackRatio() in 0.0..1.0)
    }

    @Test
    fun `正常样本原样通过 辅助判定全为真`() {
        val result = host.resolve(BlankSpec(100.0, 50.0, 10.0))
        assertEquals(BlankCase.NORMAL, result.case)
        assertFalse(host.needsRecovery(result))
        assertTrue(host.passThrough(result))
        assertTrue(host.recoveredIsSafe(result))
        assertTrue(host.recoveredAllPositive(result))
        assertTrue(host.recoveryDetermined(result))
        assertEquals("低风险", host.riskLevel(result))
        assertEquals("网身", host.firstBadField(BlankSpec(100.0, 50.0, 10.0)))
        assertEquals(0.0, host.recoveryGap(BlankSpec(100.0, 50.0, 10.0), result), 1e-9)
        assertEquals("正常｜低风险", host.summary(result))
        assertEquals(6, host.caseCode(result))
        assertEquals("输入正常，原值通过", host.recoveryNote(result))
        assertEquals("轻修", host.gapLevel(BlankSpec(100.0, 50.0, 10.0), result))
        assertEquals("正常/低风险/轻修", host.auditTag(BlankSpec(100.0, 50.0, 10.0), result))
        assertFalse(host.meshIssue(result))
        assertFalse(host.dimensionIssue(result))
        assertFalse(host.isEmptyBody(result))
        assertEquals(100.0, host.recoveredLength(result), 1e-9)
        assertEquals(50.0, host.recoveredHeight(result), 1e-9)
        assertEquals(10.0, host.recoveredMesh(result), 1e-9)
        assertEquals("长=100.0 高=50.0 目=10.0", host.specText(BlankSpec(100.0, 50.0, 10.0)))
        assertEquals(listOf("长=100.0", "高=50.0", "目=10.0"), host.fieldNotes(result))
        assertFalse(host.anyNotFinite(BlankSpec(100.0, 50.0, 10.0)))
        assertFalse(host.isOversize(BlankSpec(100.0, 50.0, 10.0)))
        assertFalse(host.isUndersize(BlankSpec(100.0, 50.0, 10.0)))
    }

    @Test
    fun `超巨样本重修兜底 不计放行`() {
        val spec = BlankSpec(2_000_000.0, 50.0, 10.0)
        val result = host.resolve(spec)
        assertEquals(BlankCase.OVERSIZE, result.case)
        assertTrue(host.needsRecovery(result))
        assertFalse(host.passThrough(result))
        assertTrue(host.isOversize(spec))
        assertTrue(host.dimensionIssue(result))
        assertFalse(host.meshIssue(result))
        assertEquals("高风险", host.riskLevel(result))
        assertEquals("超上限", host.firstBadField(spec))
        assertEquals(BlankLimits.MAX_DIM_MM, result.recoveredLengthMm, 1e-9)
        assertEquals("重修", host.gapLevel(spec, result))
        assertFalse(host.recoveryAcceptable(result, spec))
        assertEquals("极巨｜高风险", host.summary(result))
        assertEquals("极巨/高风险/重修", host.auditTag(spec, result))
    }

    @Test
    fun `零高负目分属中风险两类问题`() {
        val zeroHeight = host.resolve(BlankSpec(100.0, 0.0, 10.0))
        assertEquals(BlankCase.ZERO_HEIGHT, zeroHeight.case)
        assertTrue(host.dimensionIssue(zeroHeight))
        assertFalse(host.meshIssue(zeroHeight))
        assertEquals("中风险", host.riskLevel(zeroHeight))
        assertEquals("网高", host.firstBadField(BlankSpec(100.0, 0.0, 10.0)))

        val negMesh = host.resolve(BlankSpec(100.0, 50.0, -3.0))
        assertEquals(BlankCase.NEGATIVE_MESH, negMesh.case)
        assertTrue(host.meshIssue(negMesh))
        assertFalse(host.dimensionIssue(negMesh))
        assertEquals("中风险", host.riskLevel(negMesh))
        assertEquals("网目", host.firstBadField(BlankSpec(100.0, 50.0, -3.0)))
    }

    @Test
    fun `六类异常全命中 统计分布取具体值`() {
        val accumulator = BlankStatsAccumulator()
        val cases = listOf(
            BlankSpec(0.0, 0.0, 0.0),
            BlankSpec(100.0, 0.0, 10.0),
            BlankSpec(100.0, 50.0, -3.0),
            BlankSpec(Double.NaN, Double.NaN, Double.NaN),
            BlankSpec(2_000_000.0, 50.0, 10.0),
            BlankSpec(100.0, 50.0, 0.05)
        )
        cases.forEach { accumulator.record(host.resolve(it)) }

        assertEquals(0, accumulator.normalCount())
        assertEquals(6, accumulator.abnormalCount())
        assertEquals(1.0, accumulator.fallbackRatio(), 1e-9)
        assertEquals(0.0, accumulator.normalRatio(), 1e-9)
        assertTrue(accumulator.lastIsFallback())
        assertFalse(accumulator.lastPassed())
        assertTrue(accumulator.lastFellBack())
        assertEquals(3, accumulator.highRiskCount())
        assertEquals(2, accumulator.midRiskCount())
        assertEquals("高压", accumulator.pressureBand())
        assertEquals("需关注", accumulator.healthLabel())
        assertEquals(BlankCase.EMPTY_BODY, accumulator.topFallbackCase())
        assertEquals(6, accumulator.activeFallbackKinds())
        assertTrue(accumulator.coversAllFallbackCases())
        assertTrue(accumulator.matrixComplete())
        assertEquals(
            "空网身=1 零网高=1 负网目=1 全 NaN=1 极巨=1 极微=1 正常=0",
            accumulator.caseBreakdown()
        )
        assertEquals("空网身、零网高、负网目、全 NaN、极巨、极微", accumulator.activeCaseText())
        assertEquals("100.0%", accumulator.fallbackRatioText())
        assertEquals("总数=6 异常=6 最近=极微", accumulator.auditLine())
        assertEquals("高=3 中=2 低=0", accumulator.riskBreakdown())
        assertFalse(accumulator.hasNoRecord())
    }
}
