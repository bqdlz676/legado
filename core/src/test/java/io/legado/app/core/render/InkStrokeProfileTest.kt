package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 墨线笔锋内核单测：主路径（起收笔 / 顿笔 / 弯道对称 / 压力 / 速度 / 折线）+ 边界
 * （空路径 / 单点 / 零长度 / 宽 ≤0 / 抽稀 / 非有限）+ 机制（复现 / 发散 / 尾锋 / 法向）。
 * 单测只写不跑，留 B 段执行。
 */
class InkStrokeProfileTest {

    /** 直线采样：x 从 0 铺到 100，y 恒 0；压感 / 时间戳缺省走速度反推模型。 */
    private fun line(
        count: Int = 12,
        pressure: Double? = null,
        elapsed: List<Double>? = null,
    ): List<StrokePointInput> {
        val out = ArrayList<StrokePointInput>(count)
        for (i in 0 until count) {
            val t = i.toDouble() / (count - 1)
            out.add(StrokePointInput(t * 100.0, 0.0, pressure, elapsed?.getOrNull(i)))
        }
        return out
    }

    /** 上半圆弧：(0,0) 起、(100,0) 收，圆心 (50,0) 半径 50，对称弯道路径。 */
    private fun arc(count: Int = 21): List<StrokePointInput> {
        val out = ArrayList<StrokePointInput>(count)
        for (i in 0 until count) {
            val theta = PI * (1.0 - i.toDouble() / (count - 1))
            out.add(StrokePointInput(50.0 + 50.0 * cos(theta), 50.0 * sin(theta)))
        }
        return out
    }

    /** L 形折线：(0,0) → (40,0) → (40,40)，中点为 90° 转折。 */
    private fun cornerPath() = listOf(
        StrokePointInput(0.0, 0.0),
        StrokePointInput(40.0, 0.0),
        StrokePointInput(40.0, 40.0),
    )
    private fun sampledProfile(result: InkStrokeProfileResult): InkStrokeProfileSnapshot =
        (result as InkStrokeProfileResult.Sampled).profile

    @Test
    fun `straight line onset ramps up and release narrows the tail`() {
        val profile = sampledProfile(InkStrokeProfile.profile(line(count = 16), seed = 7L))
        val widths = profile.points.map { it.width }
        // 起笔爬升：首点窄于中段；收笔出锋：末点窄于倒数第二点；宽度恒正。
        assertTrue(widths.first() < widths[widths.size / 2])
        assertTrue(widths.last() < widths[widths.size - 2])
        assertTrue(widths.all { it > 0.0 })
    }

    @Test
    fun `corner point gets press boost over its neighbors`() {
        val widths = sampledProfile(InkStrokeProfile.profile(cornerPath(), seed = 3L))
            .points.map { it.width }
        // 中点为 90° 转折，顿笔加粗后必须宽于首尾邻位。
        assertTrue(widths[1] > widths[0])
        assertTrue(widths[1] > widths[2])
    }

    @Test
    fun `smooth arc keeps mirrored mid widths symmetric`() {
        val widths = sampledProfile(InkStrokeProfile.profile(arc(count = 21), seed = 11L))
            .points.map { it.width }
        // 中段镜像位（避开起笔 / 收笔窗口）剖面对称，宽度差在浮点容差以内。
        for (i in 8..12) assertEquals(widths[i], widths[20 - i], WIDTH_TOLERANCE)
    }

    @Test
    fun `pressure model wider than no-pressure at the same mid spot`() {
        val thick = sampledProfile(InkStrokeProfile.profile(line(count = 12, pressure = 1.0), seed = 5L))
        val thin = sampledProfile(InkStrokeProfile.profile(line(count = 12, pressure = 0.0), seed = 5L))
        // 规格 §7.4：满压感 raw = base×1.0，零压感 raw = base×0.3；中段不受起收笔窗口影响。
        assertTrue(thick.points[6].width > thin.points[6].width)
    }

    @Test
    fun `speed model thins a fast sweep versus a slow crawl`() {
        val slow = sampledProfile(InkStrokeProfile.profile(
            line(count = 3, elapsed = listOf(0.0, 1.0, 2.0)), seed = 8L))
        val fast = sampledProfile(InkStrokeProfile.profile(
            line(count = 3, elapsed = listOf(0.0, 0.1, 0.2)), seed = 8L))
        // 慢笔每段 10 单位 / 1 秒，快笔每段 10 单位 / 0.1 秒；快笔中段更窄。
        assertTrue(fast.points[1].width < slow.points[1].width)
    }

    @Test
    fun `segments form an ordered consecutive polyline`() {
        val profile = sampledProfile(InkStrokeProfile.profile(line(count = 10), seed = 2L))
        assertEquals(profile.points.size - 1, profile.segments.size)
        profile.segments.forEachIndexed { i, seg ->
            assertEquals(i, seg.startIndex)
            assertEquals(i + 1, seg.endIndex)
            assertTrue(seg.length > 0.0)
        }
    }

    @Test
    fun `same seed replays an identical profile point by point`() {
        fun run(seed: Long) = sampledProfile(InkStrokeProfile.profile(arc(count = 18), seed = seed))
        val first = run(42L)
        val second = run(42L)
        assertEquals(first.points.size, second.points.size)
        for (i in first.points.indices) assertEquals(first.points[i], second.points[i])
        assertEquals(first.segments, second.segments)
    }

    @Test
    fun `different seed jitters at least one coordinate differently`() {
        val a = sampledProfile(InkStrokeProfile.profile(line(count = 14), seed = 1L))
        val b = sampledProfile(InkStrokeProfile.profile(line(count = 14), seed = 999L))
        assertFalse(a == b)
        assertTrue(a.points.zip(b.points).any { (p, q) -> p.x != q.x || p.y != q.y })
    }

    @Test
    fun `tail tip collapses to a narrow but positive width`() {
        val profile = sampledProfile(InkStrokeProfile.profile(line(count = 16), seed = 6L))
        val last = profile.points.last()
        val prev = profile.points[profile.points.size - 2]
        assertTrue(last.width < prev.width)
        // 残宽不低于 tipWidthRatio × baseWidth（默认 0.04 × 8.0 = 0.32），且恒为正。
        assertTrue(last.width >= TIP_RESIDUAL_WIDTH - WIDTH_TOLERANCE)
        assertTrue(last.width > 0.0)
    }

    @Test
    fun `empty path rejected`() {
        val result = InkStrokeProfile.profile(emptyList(), seed = 1L)
        assertTrue(result is InkStrokeProfileResult.Rejected)
        assertEquals(InkStrokeRejectionReason.EMPTY_PATH, (result as InkStrokeProfileResult.Rejected).reason)
    }

    @Test
    fun `single point reported as insufficient data`() {
        val result = InkStrokeProfile.profile(listOf(StrokePointInput(3.0, 4.0)), seed = 1L)
        assertTrue(result is InkStrokeProfileResult.InsufficientData)
        assertEquals(
            InkStrokeInsufficientReason.SINGLE_POINT,
            (result as InkStrokeProfileResult.InsufficientData).reason,
        )
    }

    @Test
    fun `zero length path rejected`() {
        val result = InkStrokeProfile.profile(
            listOf(StrokePointInput(5.0, 5.0), StrokePointInput(5.0, 5.0)), seed = 1L)
        assertTrue(result is InkStrokeProfileResult.Rejected)
        assertEquals(InkStrokeRejectionReason.ZERO_LENGTH_PATH, (result as InkStrokeProfileResult.Rejected).reason)
    }

    @Test
    fun `non positive base width rejected`() {
        val zeroWidth = InkStrokeProfile.profile(
            line(), seed = 1L, config = InkStrokeProfileConfig(baseWidth = 0.0))
        val negativeWidth = InkStrokeProfile.profile(
            line(), seed = 1L, config = InkStrokeProfileConfig(baseWidth = -2.0))
        assertEquals(InkStrokeRejectionReason.BASE_WIDTH_NON_POSITIVE,
            (zeroWidth as InkStrokeProfileResult.Rejected).reason)
        assertEquals(InkStrokeRejectionReason.BASE_WIDTH_NON_POSITIVE,
            (negativeWidth as InkStrokeProfileResult.Rejected).reason)
    }

    @Test
    fun `oversampled path decimated to the configured cap keeping both ends`() {
        val config = InkStrokeProfileConfig(maxSampleCount = 16)
        val result = InkStrokeProfile.profile(line(count = 40), seed = 9L, config = config)
        assertTrue(result is InkStrokeProfileResult.Smoothed)
        val smoothed = result as InkStrokeProfileResult.Smoothed
        assertEquals(SmoothReason.OVERSAMPLED_DECIMATED, smoothed.reason)
        assertEquals(40, smoothed.originalCount)
        assertEquals(16, smoothed.keptCount)
        assertEquals(16, smoothed.profile.points.size)
        // 首尾端点必须保留：抽稀不得把起收笔剖面端点抽掉；端点仍叠种子抖动，
        // 坐标落在抖动包络（切线 + 法向两份微扰）以内即视为端点在位。
        val input = line(count = 40)
        val jitterBound = config.jitterAmplitudeRatio * config.baseWidth
        assertTrue("首端点在抖动包络内：${smoothed.profile.points.first().x}",
            abs(smoothed.profile.points.first().x - input.first().x) <= 2.0 * jitterBound + WIDTH_TOLERANCE)
        assertTrue("尾端点在抖动包络内：${smoothed.profile.points.last().x}",
            abs(smoothed.profile.points.last().x - input.last().x) <= 2.0 * jitterBound + WIDTH_TOLERANCE)
    }

    @Test
    fun `non finite coordinates rejected`() {
        val nanPoint = listOf(StrokePointInput(0.0, 0.0), StrokePointInput(Double.NaN, 1.0))
        val infPoint = listOf(StrokePointInput(0.0, 0.0), StrokePointInput(1.0, Double.POSITIVE_INFINITY))
        assertEquals(InkStrokeRejectionReason.NON_FINITE_INPUT,
            (InkStrokeProfile.profile(nanPoint, seed = 1L) as InkStrokeProfileResult.Rejected).reason)
        assertEquals(InkStrokeRejectionReason.NON_FINITE_INPUT,
            (InkStrokeProfile.profile(infPoint, seed = 1L) as InkStrokeProfileResult.Rejected).reason)
    }

    @Test
    fun `normals are unit length perpendicular with consistent handedness`() {
        val profile = sampledProfile(InkStrokeProfile.profile(arc(count = 15), seed = 4L))
        profile.points.forEach { p ->
            assertEquals(1.0, hypot(p.normalX, p.normalY), WIDTH_TOLERANCE)
            assertEquals(0.0, p.normalX * p.tangentX + p.normalY * p.tangentY, WIDTH_TOLERANCE)
            // 左手系一致：切线逆时针转 90°，叉积恒为 +1。
            assertEquals(1.0, p.tangentX * p.normalY - p.tangentY * p.normalX, WIDTH_TOLERANCE)
        }
    }

    private companion object {
        /** 宽度 / 坐标浮点容差：纯 JVM 双精度推演，单测不绑像素级精度。 */
        const val WIDTH_TOLERANCE: Double = 1e-6
        /** 默认 tipWidthRatio 0.04 × 默认 baseWidth 8.0 = 0.32，尾锋残宽下界。 */
        const val TIP_RESIDUAL_WIDTH: Double = 0.04 * 8.0
    }
}
