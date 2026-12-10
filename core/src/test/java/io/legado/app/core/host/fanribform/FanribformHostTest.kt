package io.legado.app.core.host.fanribform

import kotlin.math.PI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * fanribform 形制估算测试：覆盖正常折算、边界值、非法入参、
 * 非有限数、幂等与空台账汇总。断言用容差比对浮点，不做严格相等。
 */
class FanribformHostTest {

    private val host = FanribformHost()

    @Test
    fun `正常入参三件数值均可算出`() {
        val r = host.evaluate(FanribformInput(20, 200.0, 90.0))
        assertTrue(r.ok)
        assertEquals(100.0 * PI, r.arcLengthMm, 1e-6)
        assertEquals(10000.0 * PI, r.paperAreaSqMm, 1e-3)
        assertEquals(29.44, r.closedThicknessMm, 1e-6)
    }

    @Test
    fun `弧长按骨长乘弧度折算`() {
        val r = host.evaluate(FanribformInput(16, 150.0, 60.0))
        val rad = 60.0 * PI / 180.0
        assertEquals(150.0 * rad, r.arcLengthMm, 1e-6)
    }

    @Test
    fun `用纸面积按半圆扇形公式折算`() {
        val r = host.evaluate(FanribformInput(16, 150.0, 60.0))
        val rad = 60.0 * PI / 180.0
        assertEquals(0.5 * 150.0 * 150.0 * rad, r.paperAreaSqMm, 1e-3)
    }

    @Test
    fun `收合厚度随骨数线性累加`() {
        val r = host.evaluate(FanribformInput(32, 180.0, 120.0))
        val single = 180.0 * FANRIB_BONE_THICK_RATIO
        assertEquals(32.0 * single * FANRIB_CLOSED_PACK_FACTOR, r.closedThicknessMm, 1e-6)
    }

    @Test
    fun `骨数下限两股成立`() {
        val r = host.evaluate(FanribformInput(2, 120.0, 90.0))
        assertTrue(r.ok)
    }

    @Test
    fun `骨数一股判越界`() {
        val r = host.evaluate(FanribformInput(1, 120.0, 90.0))
        assertEquals(FANRIB_ERR_BONE_COUNT, r.errorCode)
        assertFalse(r.ok)
    }

    @Test
    fun `骨数上限六十四股成立`() {
        val r = host.evaluate(FanribformInput(64, 120.0, 90.0))
        assertTrue(r.ok)
    }

    @Test
    fun `骨数超六十五股判越界`() {
        val r = host.evaluate(FanribformInput(65, 120.0, 90.0))
        assertEquals(FANRIB_ERR_BONE_COUNT, r.errorCode)
    }

    @Test
    fun `骨长下限十毫米成立`() {
        val r = host.evaluate(FanribformInput(12, 10.0, 90.0))
        assertTrue(r.ok)
    }

    @Test
    fun `骨长低于下限判越界`() {
        val r = host.evaluate(FanribformInput(12, 9.9, 90.0))
        assertEquals(FANRIB_ERR_BONE_LENGTH, r.errorCode)
    }

    @Test
    fun `骨长上限一千毫米成立`() {
        val r = host.evaluate(FanribformInput(12, 1000.0, 90.0))
        assertTrue(r.ok)
    }

    @Test
    fun `开度角一百八十度成立`() {
        val r = host.evaluate(FanribformInput(12, 120.0, 180.0))
        assertTrue(r.ok)
    }

    @Test
    fun `开度角零度判越界`() {
        val r = host.evaluate(FanribformInput(12, 120.0, 0.0))
        assertEquals(FANRIB_ERR_ANGLE, r.errorCode)
    }

    @Test
    fun `负开度角判越界`() {
        val r = host.evaluate(FanribformInput(12, 120.0, -30.0))
        assertEquals(FANRIB_ERR_ANGLE, r.errorCode)
    }

    @Test
    fun `骨长 NaN 判非有限数`() {
        val r = host.evaluate(FanribformInput(12, Double.NaN, 90.0))
        assertEquals(FANRIB_ERR_NON_FINITE, r.errorCode)
    }

    @Test
    fun `开度角无穷大判非有限数`() {
        val r = host.evaluate(FanribformInput(12, 120.0, Double.POSITIVE_INFINITY))
        assertEquals(FANRIB_ERR_NON_FINITE, r.errorCode)
    }

    @Test
    fun `非法结果三件数值回退零`() {
        val r = host.evaluate(FanribformInput(0, 0.0, -1.0))
        assertEquals(0.0, r.arcLengthMm, 1e-9)
        assertEquals(0.0, r.paperAreaSqMm, 1e-9)
        assertEquals(0.0, r.closedThicknessMm, 1e-9)
    }

    @Test
    fun `同一入参两次估算结果一致幂等`() {
        val input = FanribformInput(20, 200.0, 90.0)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first.arcLengthMm, second.arcLengthMm, 1e-12)
        assertEquals(first.paperAreaSqMm, second.paperAreaSqMm, 1e-12)
        assertEquals(first.closedThicknessMm, second.closedThicknessMm, 1e-12)
    }

    @Test
    fun `批量估算顺序与入参一致`() {
        val inputs = listOf(
            FanribformInput(20, 200.0, 90.0),
            FanribformInput(1, 120.0, 90.0),
            FanribformInput(16, 150.0, 60.0),
        )
        val results = host.evaluateAll(inputs)
        assertEquals(3, results.size)
        assertTrue(results[0].ok)
        assertFalse(results[1].ok)
        assertTrue(results[2].ok)
    }

    @Test
    fun `空台账汇总回零值不抛异常`() {
        val stats = FanribformStats()
        val report = stats.summarize(emptyList())
        assertEquals(0, report.total)
        assertEquals(0.0, report.validRatio, 1e-9)
        assertEquals(0.0, report.totalArcMm, 1e-9)
        assertEquals(0.0, report.maxClosedMm, 1e-9)
    }

    @Test
    fun `汇总只均摊有效条目并统计错误码分布`() {
        val entries = listOf(
            FanribformEntry("a", FanribformInput(20, 200.0, 90.0), host.evaluate(FanribformInput(20, 200.0, 90.0))),
            FanribformEntry("b", FanribformInput(1, 120.0, 90.0), host.evaluate(FanribformInput(1, 120.0, 90.0))),
        )
        val report = FanribformStats().summarize(entries)
        assertEquals(2, report.total)
        assertEquals(1, report.validCount)
        assertEquals(1, report.invalidCount)
        assertEquals(0.5, report.validRatio, 1e-9)
        assertEquals(1, report.errorTally[FANRIB_OK])
        assertEquals(1, report.errorTally[FANRIB_ERR_BONE_COUNT])
    }

    @Test
    fun `骨数占比加裁面积股距轮廓与单列校验`() {
        assertEquals(1.0, host.boneCountRatio(64), 1e-9)
        assertEquals(0.0, host.boneCountRatio(0), 1e-9)
        assertEquals(12.0 / 64.0, host.boneCountRatio(12), 1e-9)
        assertEquals(0.0, host.paperAreaWithAllowance(0.0), 1e-9)
        assertEquals(31415.9265 * 1.08, host.paperAreaWithAllowance(10000.0 * PI), 1e-3)
        assertEquals(100.0 * PI / 20.0, host.arcPerBone(100.0 * PI, 20), 1e-6)
        assertEquals(host.arcPerBone(100.0 * PI, 20), host.arcSpacing(100.0 * PI, 20), 1e-12)
        assertEquals(2.0 * 200.0 + 100.0 * PI, host.outlineLength(200.0, 100.0 * PI), 1e-6)
        assertTrue(host.checkBoneCount(32))
        assertFalse(host.checkBoneCount(1))
        assertTrue(host.checkBoneLength(100.0))
        assertFalse(host.checkBoneLength(5.0))
        assertTrue(host.checkAngle(90.0))
        assertFalse(host.checkAngle(0.0))
        val spec = host.toSpec(FanribformInput(20, 200.0, 90.0))
        assertTrue(spec.feasible)
        assertEquals("n20-l200.0-a90.0", spec.slug)
    }

    @Test
    fun `外缘包边余量取规格常量且非负`() {
        assertEquals(FANRIB_EDGE_MARGIN_MM, host.edgeMarginMm(), 1e-9)
        assertTrue(host.edgeMarginMm() >= 0.0)
    }

    @Test
    fun `骨数档位疏匀密待定`() {
        assertEquals("待定", fanribDensityLabel(1))
        assertEquals("疏骨", fanribDensityLabel(16))
        assertEquals("匀骨", fanribDensityLabel(32))
        assertEquals("密骨", fanribDensityLabel(64))
    }

    @Test
    fun `台账均值极值分组与有效标签`() {
        val entries = listOf(
            FanribformEntry("a", FanribformInput(20, 200.0, 90.0), host.evaluate(FanribformInput(20, 200.0, 90.0))),
            FanribformEntry("b", FanribformInput(1, 120.0, 90.0), host.evaluate(FanribformInput(1, 120.0, 90.0))),
        )
        val stats = FanribformStats()
        assertEquals(200.0, stats.averageBoneLength(entries), 1e-9)
        assertEquals(20.0, stats.averageBoneCount(entries), 1e-9)
        assertEquals("a", stats.largestArea(entries)!!.label)
        assertEquals("a", stats.thinnestBundle(entries)!!.label)
        assertEquals("a", stats.widestArc(entries)!!.label)
        assertEquals(10000.0 * PI / 20.0, stats.areaPerBone(entries), 1e-3)
        assertEquals(listOf("a"), stats.validLabels(entries))
        assertEquals(1, stats.groupByLengthBand(entries)["middle"]!!.size)
        assertEquals(29.44, stats.totalClosedThickness(entries), 1e-6)
        assertTrue(stats.errorReasons(stats.summarize(entries).errorTally).isNotEmpty())
    }
}
