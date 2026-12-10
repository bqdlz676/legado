package io.legado.app.core.host.mineshaftform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

/**
 * 矿硐形制宿主测试：覆盖正常估算、边界值、非法入参、幂等、空态与统计聚合。
 * 口径说明：断言只对本模块内已定的常量与公式生效，不依赖外部包的实现。
 */
class MineshaftformHostTest {

    private val host = MineshaftformHost()
    private val stats = MineshaftformStats()

    @Test
    fun normalCompute_returnsPositiveValues() {
        // 常规三段参数：直径 4 米、深 20 米、每米一架支护，三项体量都应为正
        val result = host.evaluate(4.0, 20.0, 1.0)
        assertTrue(result.isOk)
        assertTrue(result.area > 0.0)
        assertTrue(result.ventilation > 0.0)
        assertTrue(result.oreVolume > 0.0)
        assertNotNull(result.message)
    }

    @Test
    fun areaFormula_diameterTwo_equalsPi() {
        // 直径 2 米时半径 1 米，断面面积恰为 π；据此校验圆形断面公式未被写偏
        val result = host.evaluate(2.0, 10.0, 0.0)
        assertEquals(PI, result.area, 1e-9)
    }

    @Test
    fun ventilation_usesDesignWindSpeed() {
        // 通风量等于断面面积乘 0.5 m/s；直径 2 米时面积为 π，通风量即 π/2
        val result = host.evaluate(2.0, 10.0, 0.0)
        assertEquals(PI / 2.0, result.ventilation, 1e-9)
    }

    @Test
    fun zeroDiameter_returnsErrorCode1001() {
        // 零硐径：断面不成立，错误码 1001，体量字段为零
        val result = host.evaluate(0.0, 10.0, 1.0)
        assertFalse(result.isOk)
        assertEquals(1001, result.errorCode)
        assertEquals(0.0, result.area, 1e-9)
    }

    @Test
    fun negativeDiameter_returnsErrorCode1001() {
        // 负硐径与零硐径同口径，均按非法断面拦截
        val result = host.evaluate(-3.0, 10.0, 1.0)
        assertEquals(1001, result.errorCode)
    }

    @Test
    fun negativeDepth_returnsErrorCode1002() {
        // 负硐深：巷道没有走向长度，错误码 1002
        val result = host.evaluate(4.0, -5.0, 1.0)
        assertEquals(1002, result.errorCode)
        assertEquals(0.0, result.oreVolume, 1e-9)
    }

    @Test
    fun zeroDepth_returnsErrorCode1002() {
        // 零硐深与负硐深同口径，体积兜底为零
        val result = host.evaluate(4.0, 0.0, 1.0)
        assertEquals(1002, result.errorCode)
    }

    @Test
    fun nanDiameter_returnsErrorCode1004() {
        // 硐径为 NaN：必须在公式之前拦截，避免污染出 NaN 面积
        val result = host.evaluate(Double.NaN, 10.0, 1.0)
        assertEquals(1004, result.errorCode)
        assertFalse(result.area.isNaN())
    }

    @Test
    fun nanDepth_returnsErrorCode1004() {
        // 硐深为 NaN 同属非有限值，按 1004 兜底
        val result = host.evaluate(4.0, Double.NaN, 1.0)
        assertEquals(1004, result.errorCode)
    }

    @Test
    fun nonPositiveDensity_returnsErrorCode1003() {
        // 支护密度为零：解释为无支护但记 1003，提示来源记述缺失
        val result = host.evaluate(4.0, 20.0, 0.0)
        assertEquals(1003, result.errorCode)
        assertTrue(result.oreVolume > 0.0)
    }

    @Test
    fun invalidResult_fieldsAreZeroAndNonNull() {
        // 非法结果也必须是确定对象：数值为零、说明非空，不出现 null 或异常逃逸
        val result = host.evaluate(-1.0, -2.0, -3.0)
        assertNotNull(result.message)
        assertEquals(0.0, result.area, 1e-9)
        assertEquals(0.0, result.ventilation, 1e-9)
        assertEquals(0.0, result.oreVolume, 1e-9)
    }

    @Test
    fun evaluateTwice_isIdempotent() {
        // 幂等：同一入参连续算两次，错误码与三项体量完全一致
        val first = host.evaluate(4.0, 20.0, 1.0)
        val second = host.evaluate(4.0, 20.0, 1.0)
        assertEquals(first.errorCode, second.errorCode)
        assertEquals(first.area, second.area, 1e-9)
        assertEquals(first.ventilation, second.ventilation, 1e-9)
        assertEquals(first.oreVolume, second.oreVolume, 1e-9)
    }

    @Test
    fun stats_summarizeAggregatesValidOnly() {
        // 两条有效一条无效：合计只累加有效条目，错误数单列
        val okA = host.evaluate(2.0, 10.0, 0.0)
        val okB = host.evaluate(4.0, 20.0, 0.0)
        val bad = host.evaluate(0.0, 10.0, 0.0)
        val summary = stats.summarize(listOf(okA, okB, bad))
        assertEquals(3, summary.count)
        assertEquals(2, summary.okCount)
        assertEquals(1, summary.errorCount)
        assertEquals(okA.area + okB.area, summary.totalArea, 1e-9)
        assertEquals(okA.oreVolume + okB.oreVolume, summary.totalVolume, 1e-9)
    }

    @Test
    fun stats_emptyList_returnsZeroStats() {
        // 空态：全零统计，均值分母为零处返回 0.0，不抛异常
        val summary = stats.empty()
        assertEquals(0, summary.count)
        assertEquals(0.0, summary.totalArea, 1e-9)
        assertEquals(0.0, summary.averageVolume, 1e-9)
    }

    @Test
    fun stats_oneInvalid_countedAsError() {
        // 单条无效：计入错误数，均值保持零，不被零值体量拉低
        val summary = stats.summarizeOne(host.evaluate(0.0, 0.0, 0.0))
        assertEquals(1, summary.count)
        assertEquals(1, summary.errorCount)
        assertEquals(0.0, summary.averageArea, 1e-9)
    }

    @Test
    fun highDensity_occupancyCapped_volumeNonNegative() {
        // 支护密度极大：占用份额被上限截断，可采体积不为负、不趋近于负无穷
        val result = host.evaluate(4.0, 20.0, 1000.0)
        assertTrue(result.isOk)
        assertTrue(result.oreVolume >= 0.0)
        assertTrue(result.oreVolume <= result.area * 20.0)
    }

    @Test
    fun sectionSizeLabelMapsByDiameterBoundary() {
        assertEquals("小断面", host.sectionSizeLabel(1.0))
        assertEquals("中断面", host.sectionSizeLabel(2.0))
        assertEquals("中断面", host.sectionSizeLabel(4.0))
        assertEquals("大断面", host.sectionSizeLabel(5.0))
        assertEquals("断面不明", host.sectionSizeLabel(0.0))
    }

    @Test
    fun comparePrefersLargerVolumeAndTie() {
        val left = host.evaluate(4.0, 20.0, 1.0)
        val right = host.evaluate(2.0, 10.0, 0.0)
        val comparison = host.compare(left, right)
        assertEquals("left", comparison.largerId)
        val tie = host.compare(left, left)
        assertEquals("tie", tie.largerId)
    }

    @Test
    fun issuesListsMultipleInvalidCodes() {
        val codes = host.issues(FormInput(0.0, 0.0, 0.0))
        assertTrue(codes.contains(1001))
        assertTrue(codes.contains(1002))
        assertTrue(codes.contains(1003))
        assertTrue(host.issues(FormInput(4.0, 20.0, 1.0)).isEmpty())
    }

    @Test
    fun geometryReportsPerimeterWallAndSupports() {
        val geometry = host.geometry(FormInput(4.0, 20.0, 1.0))
        assertEquals(PI * 4.0, geometry.perimeter, 1e-9)
        assertEquals(20, geometry.supportCount)
    }

    @Test
    fun damageLevelByErrorRate() {
        val full = stats.summarize(listOf(host.evaluate(2.0, 10.0, 0.0)))
        val mild = stats.summarize(listOf(host.evaluate(2.0, 10.0, 0.0), host.evaluate(0.0, 0.0, 0.0), host.evaluate(2.0, 10.0, 0.0), host.evaluate(2.0, 10.0, 0.0)))
        val heavy = stats.summarize(listOf(host.evaluate(0.0, 0.0, 0.0), host.evaluate(0.0, 0.0, 0.0), host.evaluate(0.0, 0.0, 0.0), host.evaluate(2.0, 10.0, 0.0)))
        assertEquals("完整", stats.damageLevel(full))
        assertEquals("轻度残缺", stats.damageLevel(mild))
        assertEquals("重度残缺", stats.damageLevel(heavy))
    }

    @Test
    fun volumePerAreaReturnsZeroWhenAreaEmpty() {
        assertEquals(0.0, stats.volumePerArea(stats.empty()), 1e-9)
    }

    @Test
    fun evaluateBatchPreservesOrderAndLength() {
        val inputs = listOf(FormInput(4.0, 20.0, 1.0), FormInput(0.0, 10.0, 1.0))
        val results = host.evaluateBatch(inputs)
        assertEquals(2, results.size)
        assertTrue(results[0].isOk)
        assertFalse(results[1].isOk)
    }
}
