package io.legado.app.core.host.craneform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * CraneFormHost 单测：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态与等值口径。
 * 为什么断言里用 delta：几何量由浮点累加得到，只核对量级，不卡死末位小数。
 */
class CraneFormHostTest {

    private val host = CraneFormHost()

    /** 构造一帧采样：坐标集中传入，测试间互不共享可变状态。 */
    private fun sample(
        leftX: Double,
        leftY: Double,
        rightX: Double,
        rightY: Double,
        tailX: Double = 0.0,
        tailY: Double = 0.0
    ): PoseSample = PoseSample(0.0, leftX, leftY, rightX, rightY, tailX, tailY)

    @Test
    fun normalAnalyze_returnOkCode() {
        // 正常双翅采样：错误码应为 OK，三个几何量都在合理区间。
        val report = host.analyze(listOf(sample(-10.0, 0.0, 10.0, 0.0)))
        assertEquals(FormCode.OK, report.errorCode)
        assertTrue(report.span > 0.0)
        assertTrue(report.symmetry in 0.0..1.0)
    }

    @Test
    fun spanMatchesEuclideanDistance() {
        // 展幅应等于左右翅尖欧氏距离，核对直接计算公式，防止口径被改偏。
        val report = host.analyze(listOf(sample(-3.0, 4.0, 6.0, -8.0)))
        assertEquals(15.0, report.span, 1e-6)
    }

    @Test
    fun horizontalWing_tiltIsZero() {
        // 翅尖连线水平时倾角为 0；垂直向上时倾角应为 90 度，用于固定方向口径。
        val horizontal = host.analyze(listOf(sample(-10.0, 0.0, 10.0, 0.0)))
        assertEquals(0.0, horizontal.tiltDeg, 1e-6)
        val vertical = host.analyze(listOf(sample(0.0, -10.0, 0.0, 10.0)))
        assertEquals(90.0, abs(vertical.tiltDeg), 1e-6)
    }

    @Test
    fun perfectSymmetry_isOne() {
        // 左右臂长相等时对称度为 1；这是对称度公式的上界，必须守住。
        val report = host.analyze(listOf(sample(-5.0, 0.0, 5.0, 0.0)))
        assertEquals(1.0, report.symmetry, 1e-6)
    }

    @Test
    fun emptySamples_returnEmptyCode() {
        // 空采样走错误码 1，返回对象非空，展示层不得再判空崩溃。
        val report = host.analyze(emptyList())
        assertEquals(FormCode.EMPTY, report.errorCode)
        assertTrue(report.sampleCount == 0)
    }

    @Test
    fun singleSample_analyzesWithoutError() {
        // 单只采样是边界情形：只有一帧也要给出几何量，不要求至少两帧。
        val report = host.analyze(listOf(sample(-2.0, 0.0, 4.0, 0.0)))
        assertEquals(FormCode.OK, report.errorCode)
        assertEquals(1, report.sampleCount)
    }

    @Test
    fun nanCoordinate_returnNonFiniteCode() {
        // 含 NaN 的帧判 NON_FINITE；NaN 参与平均会把整批结果拖成 NaN，必须提前拦下。
        val report = host.analyze(listOf(sample(Double.NaN, 0.0, 10.0, 0.0)))
        assertEquals(FormCode.NON_FINITE, report.errorCode)
    }

    @Test
    fun infiniteCoordinate_returnNonFiniteCode() {
        // 含 Inf 的帧同样判 NON_FINITE；Inf 会让距离与倾角失去物理意义。
        val report = host.analyze(listOf(sample(0.0, 0.0, 10.0, Double.POSITIVE_INFINITY)))
        assertEquals(FormCode.NON_FINITE, report.errorCode)
    }

    @Test
    fun hugeSpan_returnOutOfRangeCode() {
        // 展幅超过物理上限打 OUT_OF_RANGE，但仍回传数值，便于上层回放排查。
        val report = host.analyze(listOf(sample(0.0, 0.0, 15000.0, 0.0)))
        assertEquals(FormCode.OUT_OF_RANGE, report.errorCode)
        assertTrue(report.span > FormBound.MAX_SPAN)
    }

    @Test
    fun skewedSymmetry_staysInUnitInterval() {
        // 左右臂长悬殊时对称度落在 (0,1)，公式不得出现负对称度。
        val report = host.analyze(listOf(sample(-2.0, 0.0, 8.0, 0.0)))
        assertEquals(0.4, report.symmetry, 1e-6)
        assertTrue(report.symmetry >= 0.0 && report.symmetry <= 1.0)
    }

    @Test
    fun analyze_isIdempotent() {
        // 同一批采样连续分析两次结果一致；Host 无状态，不允许残留上一帧缓存。
        val samples = listOf(sample(-6.0, 1.0, 7.0, -2.0))
        val first = host.analyze(samples)
        val second = host.analyze(samples)
        assertEquals(first.span, second.span, 1e-9)
        assertEquals(first.symmetry, second.symmetry, 1e-9)
    }

    @Test
    fun invalidSampleCount_isPreserved() {
        // 非法帧也要保留样本数：上层靠计数判断是个别坏帧还是整批损坏。
        val report = host.analyze(listOf(sample(Double.NaN, 0.0, 1.0, 0.0), sample(0.0, 0.0, 1.0, 0.0)))
        assertEquals(2, report.sampleCount)
        assertEquals(FormCode.NON_FINITE, report.errorCode)
    }

    @Test
    fun statsEmptyList_returnsZeroedObject() {
        // 汇总空列表返回零值对象，错误码 EMPTY，绝不返回 null。
        val stats = CraneFormStats().summarize(emptyList())
        assertEquals(0, stats.validCount)
        assertEquals(FormCode.EMPTY, stats.errorCode)
    }

    @Test
    fun statsSplitsValidAndInvalidFrames() {
        // 有效帧参与均值，无效帧只计数；两类口径不得互相污染。
        val ok = host.analyze(listOf(sample(-5.0, 0.0, 5.0, 0.0)))
        val bad = FormReport(0.0, 0.0, 0.0, 1, FormCode.NON_FINITE, "坏帧")
        val stats = CraneFormStats().summarize(listOf(ok, bad))
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun statsWorstSymmetry_takesMinimum() {
        // 最差对称度取有效帧中的最小值，用于定位最需要复核的一帧。
        val high = host.analyze(listOf(sample(-5.0, 0.0, 5.0, 0.0)))
        val low = host.analyze(listOf(sample(-1.0, 0.0, 9.0, 0.0)))
        val stats = CraneFormStats().summarize(listOf(high, low))
        assertEquals(low.symmetry, stats.worstSymmetry, 1e-6)
    }

    @Test
    fun statsValidRatio_isOneWhenAllValid() {
        // 全有效时占比为 1；全坏时为 0，边界值直接核对比例公式。
        val ok = host.analyze(listOf(sample(-5.0, 0.0, 5.0, 0.0)))
        val all = CraneFormStats().summarize(listOf(ok, ok))
        assertEquals(1.0, CraneFormStats().validRatio(all), 1e-6)
        val none = CraneFormStats().summarize(listOf(FormReport(0.0, 0.0, 0.0, 1, FormCode.NON_FINITE, "坏")))
        assertEquals(0.0, CraneFormStats().validRatio(none), 1e-6)
    }

    @Test
    fun largeCoordinatesWithinBound_returnOk() {
        // 坐标量级大但未超上限时仍判 OK；边界附近的值不能被误判为越界。
        val report = host.analyze(listOf(sample(0.0, 0.0, 5000.0, 0.0)))
        assertEquals(FormCode.OK, report.errorCode)
        assertTrue(report.span <= FormBound.MAX_SPAN)
    }

    @Test
    fun filterValidMeansSeriesExtentSpread() {
        val ok = sample(-5.0, 0.0, 5.0, 0.0)
        val bad = sample(Double.NaN, 0.0, 1.0, 0.0)
        assertEquals(1, host.filterValid(listOf(ok, bad)).size)
        assertEquals(10.0, host.meanSpan(listOf(ok)), 1e-6)
        assertEquals(1.0, host.meanSymmetry(listOf(ok)), 1e-6)
        assertEquals(1, host.spanSeries(listOf(ok)).size)
        assertEquals(1, host.tiltSeries(listOf(ok)).size)
        assertEquals(1, host.symmetrySeries(listOf(ok)).size)
        val extent = host.spanExtent(listOf(ok))
        assertEquals(10.0, extent.first, 1e-6)
        assertEquals(10.0, extent.second, 1e-6)
        assertEquals(0.0, host.tiltSpread(listOf(ok)), 1e-6)
    }

    @Test
    fun diagnoseIssuesDescribeMessageWithinBounds() {
        assertTrue(host.diagnose(emptyList()).contains(FormMessage.EMPTY))
        assertTrue(host.diagnose(listOf(sample(Double.NaN, 0.0, 1.0, 0.0))).isNotEmpty())
        val ok = host.analyze(listOf(sample(-5.0, 0.0, 5.0, 0.0)))
        assertTrue(host.describe(ok).contains("展幅"))
        assertTrue(host.describe(host.analyze(emptyList())).contains("采样为空"))
        assertTrue(host.isWithinBounds(ok))
        assertFalse(host.isWithinBounds(host.analyze(listOf(sample(0.0, 0.0, 15000.0, 0.0)))))
    }

    @Test
    fun statsMeansSpreadStableReviewCodeSpreadQueueConverged() {
        val high = host.analyze(listOf(sample(-5.0, 0.0, 5.0, 0.0)))
        val low = host.analyze(listOf(sample(-1.0, 0.0, 9.0, 0.0)))
        val stats = CraneFormStats().summarize(listOf(high, low))
        assertEquals(10.0, stats.meanSpan, 1e-6)
        assertEquals(0.6, stats.meanSymmetry, 1e-6)
        assertEquals(0.8, stats.symmetrySpread, 1e-6)
        assertFalse(CraneFormStats().isStable(stats))
        assertTrue(CraneFormStats().needsReview(stats))
        assertEquals(2, CraneFormStats().countByCode(listOf(high, low))[FormCode.OK])
        assertEquals(0.0, CraneFormStats().spanSpread(listOf(high, low)), 1e-6)
        assertEquals(1, CraneFormStats().reviewQueue(listOf(high, low)).size)
        assertFalse(CraneFormStats().isConverged(stats, listOf(high, low)))
    }

    @Test
    fun mergeStatsWeightedByValidCount() {
        val high = host.analyze(listOf(sample(-5.0, 0.0, 5.0, 0.0)))
        val low = host.analyze(listOf(sample(-1.0, 0.0, 9.0, 0.0)))
        val a = CraneFormStats().summarize(listOf(high))
        val b = CraneFormStats().summarize(listOf(low))
        val merged = CraneFormStats().merge(a, b)
        assertEquals(2, merged.validCount)
        assertEquals(0.6, merged.meanSymmetry, 1e-6)
    }
}
