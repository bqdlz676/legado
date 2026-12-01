package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * 墨线笔锋几何内核单测：主路径（起收笔剖面 / 转折顿笔 / 弯道对称 / 压力模型 / 速度模型 /
 * 分段折线）+ 边界（空路径 / 单点 / 零长度段 / 基准宽度 ≤0 / 采样超上限抽稀 / 非有限坐标）
 * + 机制项（同种子复现 / 异种子发散 / 尾锋收束 / 法向朝向）。
 *
 * 单测只写不跑（禁本地编译），断言方向与期望值留待 B 段测试轮在 JVM 上执行验证。
 */
class InkStrokeProfileTest {

    // ─────────────────────────── 夹具 ───────────────────────────

    /** 直线采样：x 从 0 铺到 100，y 恒 0；压感 / 时间戳缺省走速度反推模型。 */
    private fun line(
        count: Int = 12,
        pressure: Double? = null,
        elapsed: List<Double>? = null,
    ): List<StrokePointInput> {
        val out = ArrayList<StrokePointInput>(count)
        for (i in 0 until count) {
            val t = i.toDouble() / (count - 1)
            out.add(
                StrokePointInput(
                    x = t * 100.0,
                    y = 0.0,
                    pressure = pressure,
                    elapsedSeconds = elapsed?.getOrNull(i),
                )
            )
        }
        return out
    }

    /** 上半圆弧：从 (0,0) 起、(100,0) 收，圆心 (50,0)，半径 50；对称弯道路径。 */
    private fun arc(count: Int = 21): List<StrokePointInput> {
        val out = ArrayList<StrokePointInput>(count)
        val cx = 50.0
        val r = 50.0
        for (i in 0 until count) {
            val theta = PI * (1.0 - i.toDouble() / (count - 1))
            out.add(StrokePointInput(cx + r * cos(theta), r * sin(theta)))
        }
        return out
    }

    /** L 形折线：(0,0) → (40,0) → (40,40)，中点为 90° 转折。 */
    private fun cornerPath(): List<StrokePointInput> = listOf(
        StrokePointInput(0.0, 0.0),
        StrokePointInput(40.0, 0.0),
        StrokePointInput(40.0, 40.0),
    )

    private fun sampledProfile(result: InkStrokeProfileResult): InkStrokeProfile =
        (result as InkStrokeProfileResult.Sampled).profile

    // ─────────────────────────── 主路径 ───────────────────────────

    @Test
    fun `straight line onset ramps up and release narrows the tail`() {
        val result = InkStrokeProfile.profile(line(count = 16), seed = 7L)

        assertTrue(result is InkStrokeProfileResult.Sampled)
        val profile = sampledProfile(result)
        assertEquals(16, profile.points.size)

        val widths = profile.points.map { it.width }
        // 起笔爬升：首点窄于中段；收笔出锋：末点窄于倒数第二点。
        assertTrue(widths.first() < widths[widths.size / 2])
        assertTrue(widths.last() < widths[widths.size - 2])
        assertTrue(widths.all { it > 0.0 })
    }

    @Test
    fun `corner point gets press boost over its neighbors`() {
        val result = InkStrokeProfile.profile(cornerPath(), seed = 3L)

        assertTrue(result is InkStrokeProfileResult.Sampled)
        val widths = sampledProfile(result).points.map { it.width }
        // 中点为 90° 转折，顿笔加粗后必须宽于首尾邻位。
        assertTrue(widths[1] > widths[0])
        assertTrue(widths[1] > widths[2])
    }

    @Test
    fun `smooth arc keeps mirrored mid widths symmetric`() {
        val result = InkStrokeProfile.profile(arc(count = 21), seed = 11L)

        assertTrue(result is InkStrokeProfileResult.Sampled)
        val widths = sampledProfile(result).points.map { it.width }
        // 中段镜像位（避开起笔 / 收笔窗口）剖面对称，宽度差在浮点容差以内。
        for (i in 8..12) {
            assertEquals(widths[i], widths[20 - i], WIDTH_TOLERANCE)
        }
    }

    @Test
    fun `pressure model wider than no-pressure at the same mid spot`() {
        val thick = InkStrokeProfile.profile(line(count = 12, pressure = 1.0), seed = 5L)
        val thin = InkStrokeProfile.profile(line(count = 12, pressure = 0.0), seed = 5L)

        val midThick = sampledProfile(thick).points[6].width
        val midThin = sampledProfile(thin).points[6].width
        // 规格 §7.4：压感满幅 raw = base×1.0，零压感 raw = base×0.3；中段不受起收笔窗口影响。
        assertTrue(midThick > midThin)
    }

    @Test
    fun `speed model thins a fast sweep versus a slow crawl`() {
        // 慢笔：每段 10 单位 / 1 秒；快笔：每段 10 单位 / 0.1 秒。
        val slow = InkStrokeProfile.profile(
            line(count = 3, elapsed = listOf(0.0, 1.0, 2.0)),
            seed = 8L,
        )
        val fast = InkStrokeProfile.profile(
            line(count = 3, elapsed = listOf(0.0, 0.1, 0.2)),
            seed = 8L,
        )

        val slowMid = sampledProfile(slow).points[1].width
        val fastMid = sampledProfile(fast).points[1].width
        assertTrue(fastMid < slowMid)
    }

    @Test
    fun `segments form an ordered consecutive polyline`() {
        val result = InkStrokeProfile.profile(line(count = 10), seed = 2L)
        val profile = sampledProfile(result)

        assertEquals(profile.points.size - 1, profile.segments.size)
        profile.segments.forEachIndexed { i, seg ->
            assertEquals(i, seg.startIndex)
            assertEquals(i + 1, seg.endIndex)
            assertTrue(seg.length > 0.0)
        }
    }

    // ─────────────────────────── 确定性机制 ───────────────────────────

    @Test
    fun `same seed replays an identical profile point by point`() {
        fun run(seed: Long) = InkStrokeProfile.profile(arc(count = 18), seed = seed)

        val first = sampledProfile(run(42L))
        val second = sampledProfile(run(42L))

        assertEquals(first.points.size, second.points.size)
        for (i in first.points.indices) {
            assertEquals(first.points[i], second.points[i])
        }
        assertEquals(first.segments, second.segments)
    }

    @Test
    fun `different seed jitters at least one coordinate differently`() {
        val a = sampledProfile(InkStrokeProfile.profile(line(count = 14), seed = 1L))
        val b = sampledProfile(InkStrokeProfile.profile(line(count = 14), seed = 999L))

        assertFalse(a == b)
        val someCoordDiffers = a.points.zip(b.points).any { (p, q) ->
            p.x != q.x || p.y != q.y
        }
        assertTrue(someCoordDiffers)
    }

    @Test
    fun `tail tip collapses to a narrow but positive width`() {
        val result = InkStrokeProfile.profile(line(count = 16), seed = 6L)
        val profile = sampledProfile(result)
        val last = profile.points.last()
        val prev = profile.points[profile.points.size - 2]

        assertTrue(last.width < prev.width)
        // 残宽不低于 tipWidthRatio × baseWidth（默认 0.04 × 8.0 = 0.32）。
        assertTrue(last.width >= TIP_RESIDUAL_WIDTH - WIDTH_TOLERANCE)
        assertTrue(last.width > 0.0)
    }

    // ─────────────────────────── 边界分支 ───────────────────────────

    @Test
    fun `empty path rejected`() {
        val result = InkStrokeProfile.profile(emptyList(), seed = 1L)

        assertTrue(result is InkStrokeProfileResult.Rejected)
        assertEquals(RejectionReason.EMPTY_PATH, (result as InkStrokeProfileResult.Rejected).reason)
    }

    @Test
    fun `single point reported as insufficient data`() {
        val result = InkStrokeProfile.profile(listOf(StrokePointInput(3.0, 4.0)), seed = 1L)

        assertTrue(result is InkStrokeProfileResult.InsufficientData)
        assertEquals(
            InsufficientReason.SINGLE_POINT,
            (result as InkStrokeProfileResult.InsufficientData).reason,
        )
    }

    @Test
    fun `zero length path rejected`() {
        val result = InkStrokeProfile.profile(
            listOf(StrokePointInput(5.0, 5.0), StrokePointInput(5.0, 5.0)),
            seed = 1L,
        )

        assertTrue(result is InkStrokeProfileResult.Rejected)
        assertEquals(RejectionReason.ZERO_LENGTH_PATH, (result as InkStrokeProfileResult.Rejected).reason)
    }

    @Test
    fun `non positive base width rejected`() {
        val zeroWidth = InkStrokeProfile.profile(
            line(), seed = 1L, config = InkStrokeProfileConfig(baseWidth = 0.0),
        )
        val negativeWidth = InkStrokeProfile.profile(
            line(), seed = 1L, config = InkStrokeProfileConfig(baseWidth = -2.0),
        )

        assertEquals(
            RejectionReason.BASE_WIDTH_NON_POSITIVE,
            (zeroWidth as InkStrokeProfileResult.Rejected).reason,
        )
        assertEquals(
            RejectionReason.BASE_WIDTH_NON_POSITIVE,
            (negativeWidth as InkStrokeProfileResult.Rejected).reason,
        )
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

        // 首尾端点必须保留：抽稀不得把起收笔剖面端点抽掉。
        val input = line(count = 40)
        assertEquals(input.first().x, smoothed.profile.points.first().x, WIDTH_TOLERANCE)
        assertEquals(input.last().x, smoothed.profile.points.last().x, WIDTH_TOLERANCE)
    }

    @Test
    fun `non finite coordinates rejected`() {
        val nanPoint = listOf(StrokePointInput(0.0, 0.0), StrokePointInput(Double.NaN, 1.0))
        val infPoint = listOf(StrokePointInput(0.0, 0.0), StrokePointInput(1.0, Double.POSITIVE_INFINITY))

        assertEquals(
            RejectionReason.NON_FINITE_INPUT,
            (InkStrokeProfile.profile(nanPoint, seed = 1L) as InkStrokeProfileResult.Rejected).reason,
        )
        assertEquals(
            RejectionReason.NON_FINITE_INPUT,
            (InkStrokeProfile.profile(infPoint, seed = 1L) as InkStrokeProfileResult.Rejected).reason,
        )
    }

    // ─────────────────────────── 几何朝向 ───────────────────────────

    @Test
    fun `normals are unit length perpendicular with consistent handedness`() {
        val result = InkStrokeProfile.profile(arc(count = 15), seed = 4L)
        val profile = sampledProfile(result)

        profile.points.forEach { p ->
            // 法向单位长。
            assertEquals(1.0, hypot(p.normalX, p.normalY), WIDTH_TOLERANCE)
            // 法向与切线正交。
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
