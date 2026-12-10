package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StrokeSmoother] 笔迹抽稀平滑决策表回归 pin 测试
 * （纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [StrokeSmootherTest] 已覆盖共线抽稀 / 折点保留 / 中点端点 / 控制点口径等几何行为；
 * 本件只对既有测试未显式钉住的常量字面值、sealed 各分支回显口径与确定性复现补回归钉住。
 * 沿用既有实现，不新增口径；不引入新语义，只钉既有行为（W22）。每条断言注释回源源码行号。
 *
 * 被 pin 源码：core/src/main/java/io/legado/app/core/ink/StrokeSmoother.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class InkPinStrokeSmootherContractTest {

    /** 坐标 / 压感 Float 比对容差。 */
    private val delta = 1e-4f

    private fun pt(x: Float, y: Float, pressure: Float = 0.5f): StrokeSmoother.InkPoint =
        StrokeSmoother.InkPoint(x = x, y = y, pressure = pressure)

    private fun smooth(
        points: List<StrokeSmoother.InkPoint>,
        tolerance: Float = StrokeSmoother.DEFAULT_TOLERANCE,
    ): StrokeSmoother.StrokeResult = StrokeSmoother.smooth(points, tolerance)

    @Test
    fun `平滑内核常量沿用既有取值`() {
        // 被 pin：StrokeSmoother.kt:30 DEFAULT_TOLERANCE=1.5f；:33 MAX_POINTS=20000；
        // :36 PRESSURE_MIN=0f；:39 PRESSURE_MAX=1f。沿用既有实现，不新增口径。
        assertEquals(1.5f, StrokeSmoother.DEFAULT_TOLERANCE, delta)
        assertEquals(20000, StrokeSmoother.MAX_POINTS)
        assertEquals(0f, StrokeSmoother.PRESSURE_MIN, delta)
        assertEquals(1f, StrokeSmoother.PRESSURE_MAX, delta)
    }

    @Test
    fun `空列与单点落 TooFewPoints 并回显点数`() {
        // 被 pin：StrokeSmoother.kt:133-135 点数 <2 无法成段，回显实际点数。
        val empty = smooth(emptyList())
        val single = smooth(listOf(pt(0f, 0f)))
        assertTrue(empty is StrokeSmoother.StrokeResult.TooFewPoints)
        assertEquals(0, (empty as StrokeSmoother.StrokeResult.TooFewPoints).count)
        assertTrue(single is StrokeSmoother.StrokeResult.TooFewPoints)
        assertEquals(1, (single as StrokeSmoother.StrokeResult.TooFewPoints).count)
    }

    @Test
    fun `容差零负与非有限落 ToleranceInvalid`() {
        // 被 pin：StrokeSmoother.kt:125-127 容差先验非有限或 ≤0 拒入，回显被拒容差。
        val zero = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = 0f)
        val negative = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = -1.5f)
        val nan = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = Float.NaN)
        assertTrue(zero is StrokeSmoother.StrokeResult.ToleranceInvalid)
        assertEquals(0f, (zero as StrokeSmoother.StrokeResult.ToleranceInvalid).tolerance, delta)
        assertTrue(negative is StrokeSmoother.StrokeResult.ToleranceInvalid)
        assertTrue(nan is StrokeSmoother.StrokeResult.ToleranceInvalid)
    }

    @Test
    fun `坐标非有限落 CoordinateInvalid 并回显下标与原值`() {
        // 被 pin：StrokeSmoother.kt:137-141 首处非有限下标与原值随结论回显。
        val points = listOf(pt(0f, 0f), pt(Float.NaN, 5f), pt(10f, 10f))
        val result = smooth(points)
        assertTrue(result is StrokeSmoother.StrokeResult.CoordinateInvalid)
        val invalid = result as StrokeSmoother.StrokeResult.CoordinateInvalid
        assertEquals(1, invalid.index)
        assertTrue(invalid.point.x.isNaN())
    }

    @Test
    fun `越界压感钳位留痕并继续抽稀平滑`() {
        // 被 pin：StrokeSmoother.kt:145-152 钳到 [0,1] 逐条留痕；:162-166 有钳位落 PressureOutOfRange。
        val points = listOf(
            pt(0f, 0f, pressure = 1.5f),
            pt(5f, 5f, pressure = 0.5f),
            pt(10f, 10f, pressure = -0.2f),
        )
        val result = smooth(points)
        assertTrue(result is StrokeSmoother.StrokeResult.PressureOutOfRange)
        val snapshot = (result as StrokeSmoother.StrokeResult.PressureOutOfRange).smoothed
        assertEquals(2, snapshot.clamped.size)
        assertEquals(1.5f, snapshot.clamped[0].rawPressure, delta)
        assertEquals(1f, snapshot.clamped[0].clampedPressure, delta)
        assertEquals(-0.2f, snapshot.clamped[1].rawPressure, delta)
        assertEquals(0f, snapshot.clamped[1].clampedPressure, delta)
        assertTrue(snapshot.anchors.isNotEmpty())
        assertTrue(snapshot.segments.isNotEmpty())
    }

    @Test
    fun `超上限点数落 TooManyPoints 并回显计数`() {
        // 被 pin：StrokeSmoother.kt:129-131 点数 > MAX_POINTS 超量拒绝，回显实际点数。
        val over = StrokeSmoother.MAX_POINTS + 1
        val points = buildList {
            repeat(over) { index -> add(pt(index.toFloat(), 0f)) }
        }
        val result = smooth(points)
        assertTrue(result is StrokeSmoother.StrokeResult.TooManyPoints)
        assertEquals(over, (result as StrokeSmoother.StrokeResult.TooManyPoints).count)
    }

    @Test
    fun `合法路径 Ok 态钳位留痕为空且段数等于锚点减一`() {
        // 被 pin：StrokeSmoother.kt:160-163 无钳位落 Ok；:251-268 段序列段数 = 锚点数 - 1。
        val points = listOf(pt(0f, 0f), pt(0f, 10f), pt(10f, 10f), pt(10f, 0f))
        val result = smooth(points, tolerance = 0.1f)
        assertTrue(result is StrokeSmoother.StrokeResult.Ok)
        val snapshot = (result as StrokeSmoother.StrokeResult.Ok).smoothed
        assertTrue(snapshot.clamped.isEmpty())
        assertEquals(snapshot.anchors.size - 1, snapshot.segments.size)
    }

    @Test
    fun `同输入两次加工确定性复现`() {
        // 被 pin：StrokeSmoother.kt:18 纯函数同入参逐点复现，不引平台随机源。
        val points = listOf(pt(0f, 0f), pt(1f, 0.3f), pt(2f, -0.2f), pt(8f, 6f), pt(10f, 10f))
        val first = (smooth(points) as StrokeSmoother.StrokeResult.Ok).smoothed
        val second = (smooth(points) as StrokeSmoother.StrokeResult.Ok).smoothed
        assertEquals(first.anchors.size, second.anchors.size)
        first.anchors.forEachIndexed { index, anchor ->
            assertEquals(anchor.x, second.anchors[index].x, delta)
            assertEquals(anchor.y, second.anchors[index].y, delta)
            assertEquals(anchor.pressure, second.anchors[index].pressure, delta)
        }
        assertEquals(first.segments, second.segments)
    }
}
