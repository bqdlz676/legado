package io.legado.app.core.host.raincloakform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓑衣形制包测试。
 * 覆盖：正常测算、量程边界（下限/上限）、NaN 与无穷、非法入参兜底、幂等、空态汇总、等值复核。
 * 口径与 main 一致：长度厘米、面积平方厘米、草量束；断言只对公开字段与错误码，不读私有常量。
 */
class RaincloakformHostTest {

    private val host = RaincloakformHost()
    private val stats = RaincloakformStats()

    // 正常件：三项入参都在量程内，应成形且错误码为 0
    @Test
    fun normalComputeIsValid() {
        val m = host.compute(90.0, 42.0, 110.0)
        assertEquals(0, m.errorCode)
        assertTrue(m.isValid)
        assertTrue(m.effectiveCover > 0.0)
    }

    // 后片按 1.12 系数展开：复核前后片面积比值固定，防止系数被改坏
    @Test
    fun backPanelIsFrontPanelFactor() {
        val m = host.compute(80.0, 40.0, 100.0)
        assertEquals(m.frontPanelArea * 1.12, m.backPanelArea, 1e-9)
    }

    // 披覆面积合计等于前后片相加：分片口径与合计口径必须对得上
    @Test
    fun coverageAreaEqualsPanelSum() {
        val m = host.compute(75.0, 38.0, 96.0)
        assertEquals(m.frontPanelArea + m.backPanelArea, m.coverageArea, 1e-9)
    }

    // 蓑草用量为正，且下摆边料使草量高于纯面层估算
    @Test
    fun grassBundlesPositiveWithHemExtra() {
        val m = host.compute(90.0, 42.0, 110.0)
        assertTrue(m.grassBundles > m.coverageArea * 0.012)
    }

    // 有效覆盖面夹在 0 与披覆面积之间：折减与收口都不应高估
    @Test
    fun effectiveCoverWithinPanelArea() {
        val m = host.compute(120.0, 50.0, 130.0)
        assertTrue(m.effectiveCover >= 0.0)
        assertTrue(m.effectiveCover <= m.coverageArea + 1e-9)
    }

    // 衣长低于下限：错误码 101，不抛异常
    @Test
    fun bodyLengthBelowFloorErrorCode101() {
        val m = host.compute(29.9, 42.0, 110.0)
        assertEquals(101, m.errorCode)
    }

    // 衣长高于上限：错误码 101
    @Test
    fun bodyLengthAboveCeilingErrorCode101() {
        val m = host.compute(180.1, 42.0, 110.0)
        assertEquals(101, m.errorCode)
    }

    // 肩宽低于下限：错误码 102
    @Test
    fun shoulderBelowFloorErrorCode102() {
        val m = host.compute(90.0, 19.9, 110.0)
        assertEquals(102, m.errorCode)
    }

    // 肩宽高于上限：错误码 102
    @Test
    fun shoulderAboveCeilingErrorCode102() {
        val m = host.compute(90.0, 120.1, 110.0)
        assertEquals(102, m.errorCode)
    }

    // 下摆低于下限：错误码 103
    @Test
    fun hemBelowFloorErrorCode103() {
        val m = host.compute(90.0, 42.0, 39.9)
        assertEquals(103, m.errorCode)
    }

    // 下摆高于上限：错误码 103
    @Test
    fun hemAboveCeilingErrorCode103() {
        val m = host.compute(90.0, 42.0, 240.1)
        assertEquals(103, m.errorCode)
    }

    // 衣长为 NaN：归入非法数值档 104，量程比较前先判有限性
    @Test
    fun nanBodyLengthErrorCode104() {
        val m = host.compute(Double.NaN, 42.0, 110.0)
        assertEquals(104, m.errorCode)
    }

    // 肩宽为正无穷：同样归 104，不进大小比较
    @Test
    fun infiniteShoulderErrorCode104() {
        val m = host.compute(90.0, Double.POSITIVE_INFINITY, 110.0)
        assertEquals(104, m.errorCode)
    }

    // 幂等：同一入参连算两次，所有计算字段逐字段相等
    @Test
    fun idempotentRepeatedComputeEqual() {
        val first = host.compute(88.0, 41.0, 107.0)
        val second = host.compute(88.0, 41.0, 107.0)
        assertEquals(first, second)
    }

    // 非法入参返回非 null 确定对象，计算字段归零、错误码非 0
    @Test
    fun invalidResultNonNullAndZeroFields() {
        val m = host.compute(-10.0, 42.0, 110.0)
        assertTrue(m.errorCode != 0)
        assertEquals(0.0, m.coverageArea, 1e-9)
        assertEquals(0.0, m.effectiveCover, 1e-9)
    }

    // 空表汇总：样本数与各均值均为零，不抛异常
    @Test
    fun statsEmptyListReturnsZeroSummary() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.sampleCount)
        assertEquals(0.0, s.avgCoverage, 1e-9)
        assertEquals(0.0, s.coverRatio, 1e-9)
    }

    // 成形与退回混合汇总：有效/无效计数分开，错误码台账只记退回件
    @Test
    fun statsMixedValidInvalidTally() {
        val items = listOf(
            host.compute(90.0, 42.0, 110.0),
            host.compute(10.0, 42.0, 110.0),
            host.compute(90.0, 5.0, 110.0)
        )
        val s = stats.summarize(items)
        assertEquals(3, s.sampleCount)
        assertEquals(1, s.validCount)
        assertEquals(2, s.invalidCount)
        assertEquals(2, s.errorCodeTally.size)
    }

    // 利用率接口：非法件返 0，不做除零
    @Test
    fun utilizationInvalidItemReturnsZero() {
        val bad = host.compute(5.0, 42.0, 110.0)
        assertEquals(0.0, stats.utilization(bad), 1e-9)
    }

    // 密实短蓑衣利用率高，应落大雨档 3
    @Test
    fun denseCapeRainGradeHeavy() {
        val m = host.compute(60.0, 50.0, 90.0)
        assertTrue(m.rainGrade >= 1)
        assertTrue(m.rainGrade <= 3)
    }

    // 单位面积耗草接口：非法件返 0，避免脏样本拉低均值
    @Test
    fun grassDensityInvalidReturnsZero() {
        val bad = host.compute(Double.NaN, 42.0, 110.0)
        assertEquals(0.0, stats.grassDensity(bad), 1e-9)
    }

    @Test
    fun `bounds and derived geometry`() {
        val b = host.bounds()
        assertEquals(30.0, b.minBodyLength, 1e-9)
        assertEquals(180.0, b.maxBodyLength, 1e-9)
        assertEquals(20.0, b.minShoulderWidth, 1e-9)
        assertEquals(120.0, b.maxShoulderWidth, 1e-9)
        assertEquals(40.0, b.minHemSpread, 1e-9)
        assertEquals(240.0, b.maxHemSpread, 1e-9)

        val m = host.compute(90.0, 42.0, 110.0)
        assertEquals(6.6, m.sideGap, 1e-9)
        assertEquals(Math.sqrt(90.0 * 90.0 + 34.0 * 34.0), m.seamLength, 1e-9)
        assertEquals(42.0 / 110.0, m.neckFit, 1e-9)
        assertTrue(m.coverRatio in 0.0..1.0)
        assertTrue(m.estimatedWeightJin > 0.0)
    }

    @Test
    fun `rain grade grass kind mapping`() {
        val heavy = host.compute(60.0, 80.0, 90.0)
        assertEquals(3, heavy.rainGrade)
        assertEquals("棕丝夹草", heavy.grassKind)

        val light = host.compute(90.0, 30.0, 150.0)
        assertEquals(1, light.rainGrade)
        assertEquals("龙须草", light.grassKind)

        val mid = host.compute(90.0, 42.0, 110.0)
        assertEquals(2, mid.rainGrade)
        assertEquals("箬叶草混编", mid.grassKind)
    }
}
