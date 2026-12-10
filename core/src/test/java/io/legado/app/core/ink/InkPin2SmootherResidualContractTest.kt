package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StrokeSmoother] 残余边界与留痕口径回归 pin 测试（纯 JVM，只用 org.junit，
 * 不引 Android / androidx / io.legado.app.ui.* 类型）。
 *
 * 〔定位〕既有 [StrokeSmootherTest] 与 WB206 [InkPinStrokeSmootherContractTest] 已钉住共线抽稀、
 * 折点保留、中点端点、控制点口径、钳位留痕数值、超量拒绝计数与确定性复现；本件只钉既有测试
 * 未显式覆盖的残余边界：上限等号边界、正小容差先验、非法点首处下标与原值回显、压力上下界
 * 贴边不钳位、留痕下标顺序、两点单段首尾归属、Inf 压力与 Inf 容差拒入。沿用既有实现，不新增
 * 口径；不引入新语义，只钉既有行为（W22）。每条断言注释回源源码行号。
 *
 * 被 pin 源码：core/src/main/java/io/legado/app/core/ink/StrokeSmoother.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class InkPin2SmootherResidualContractTest {

    /** 坐标 / 压感 Float 比对容差。 */
    private val delta = 1e-4f

    private fun pt(x: Float, y: Float, pressure: Float = 0.5f): StrokeSmoother.InkPoint =
        StrokeSmoother.InkPoint(x = x, y = y, pressure = pressure)

    private fun smooth(
        points: List<StrokeSmoother.InkPoint>,
        tolerance: Float = StrokeSmoother.DEFAULT_TOLERANCE,
    ): StrokeSmoother.StrokeResult = StrokeSmoother.smooth(points, tolerance)

    // ---- 上限与容差边界 ----

    /**
     * 点数恰为 MAX_POINTS 不触发超量拒绝；超量闸按 > MAX_POINTS 判定，等号放行。
     * 改坏上限比较（等号也拒）会让本用例落 TooManyPoints 而红。
     */
    @Test
    fun `点数恰为上限不触发超量拒绝`() {
        // 被 pin：StrokeSmoother.kt:129-131 点数 > MAX_POINTS 才超量拒绝；:33 MAX_POINTS=20000。
        val points = buildList {
            repeat(StrokeSmoother.MAX_POINTS) { index -> add(pt(index.toFloat(), 0f)) }
        }
        val result = smooth(points)
        assertTrue("恰为上限不应超量拒绝：$result", result !is StrokeSmoother.StrokeResult.TooManyPoints)
    }

    /**
     * 正小容差通过先验进入几何加工；容差闸只拒非有限与 ≤ 0。
     * 改坏容差先验（把小正数也拒入）会让本用例落 ToleranceInvalid 而红。
     */
    @Test
    fun `正小容差通过先验不拒入`() {
        // 被 pin：StrokeSmoother.kt:125-127 容差非有限或 ≤0 才拒；:30 DEFAULT_TOLERANCE=1.5f。
        val result = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = 0.05f)
        assertTrue("正小容差不应判非法：$result", result !is StrokeSmoother.StrokeResult.ToleranceInvalid)
    }

    // ---- 非法输入回显 ----

    /**
     * 坐标非有限回显首处非法下标与原值；后续非法点不改变首处定位。
     * 改坏非有限遍历（吞下标或回显末处）会让下标 / 原值断言红。
     */
    @Test
    fun `坐标非法回显首处下标与原值`() {
        // 被 pin：StrokeSmoother.kt:137-141 首处非有限下标与原值随结论回显；:107 CoordinateInvalid。
        val points = listOf(pt(0f, 0f), pt(Float.POSITIVE_INFINITY, 5f), pt(10f, Float.NaN))
        val result = smooth(points)
        assertTrue(result is StrokeSmoother.StrokeResult.CoordinateInvalid)
        val invalid = result as StrokeSmoother.StrokeResult.CoordinateInvalid
        assertEquals(1, invalid.index)
        assertTrue(invalid.point.x.isInfinite())
        assertEquals(5f, invalid.point.y, delta)
    }

    /**
     * 压力 +Inf 属非有限值，落 CoordinateInvalid，不进入钳位分支。
     * 改坏压力有限性校验（把 Inf 当越界压力钳位）会让分支断言红。
     */
    @Test
    fun `压力无穷落坐标非法`() {
        // 被 pin：StrokeSmoother.kt:137-141 pressure 非有限一并拒入；:145-152 钳位只接有限越界值。
        val points = listOf(pt(0f, 0f), pt(5f, 5f, pressure = Float.POSITIVE_INFINITY), pt(10f, 10f))
        val result = smooth(points)
        assertTrue(result is StrokeSmoother.StrokeResult.CoordinateInvalid)
        assertEquals(1, (result as StrokeSmoother.StrokeResult.CoordinateInvalid).index)
    }

    /**
     * 容差 +Inf 落 ToleranceInvalid 并回显被拒容差；非有限闸先于几何计算。
     */
    @Test
    fun `容差无穷落容差非法并回显`() {
        // 被 pin：StrokeSmoother.kt:125-127 容差非有限拒入；:104 ToleranceInvalid 回显容差值。
        val result = smooth(listOf(pt(0f, 0f), pt(1f, 1f)), tolerance = Float.POSITIVE_INFINITY)
        assertTrue(result is StrokeSmoother.StrokeResult.ToleranceInvalid)
        assertTrue((result as StrokeSmoother.StrokeResult.ToleranceInvalid).tolerance.isInfinite())
    }

    // ---- 压力钳位边界与留痕 ----

    /**
     * 压力恰为 0 与 1 处于闭区间内，不钳位、不留痕，落 Ok 态。
     * 改坏压力区间比较（把贴边值当越界钳走）会让钳位留痕断言红。
     */
    @Test
    fun `压力上下界贴边不钳位`() {
        // 被 pin：StrokeSmoother.kt:145-152 仅 <PRESSURE_MIN 或 >PRESSURE_MAX 才钳；
        // :36 PRESSURE_MIN=0f；:39 PRESSURE_MAX=1f；:162-163 无钳位落 Ok。
        val points = listOf(pt(0f, 0f, pressure = 0f), pt(5f, 5f, pressure = 1f))
        val result = smooth(points)
        assertTrue(result is StrokeSmoother.StrokeResult.Ok)
        assertTrue((result as StrokeSmoother.StrokeResult.Ok).smoothed.clamped.isEmpty())
    }

    /**
     * 钳位留痕按输入下标顺序记录，下标、原值、钳位值逐条对应；越界点不丢不重排。
     * 改坏留痕顺序（按钳位后序或丢下标）会让记录下标 / 数值断言红。
     */
    @Test
    fun `钳位留痕顺序与输入下标一致`() {
        // 被 pin：StrokeSmoother.kt:143-152 mapIndexed 逐条留痕；:59-63 ClampRecord(index, raw, clamped)。
        val points = listOf(
            pt(0f, 0f, pressure = 1.5f),
            pt(5f, 5f, pressure = 0.5f),
            pt(10f, 10f, pressure = -0.2f),
        )
        val result = smooth(points)
        assertTrue(result is StrokeSmoother.StrokeResult.PressureOutOfRange)
        val clamped = (result as StrokeSmoother.StrokeResult.PressureOutOfRange).smoothed.clamped
        assertEquals(2, clamped.size)
        assertEquals(0, clamped[0].index)
        assertEquals(1.5f, clamped[0].rawPressure, delta)
        assertEquals(1f, clamped[0].clampedPressure, delta)
        assertEquals(2, clamped[1].index)
        assertEquals(-0.2f, clamped[1].rawPressure, delta)
        assertEquals(0f, clamped[1].clampedPressure, delta)
    }

    // ---- 段骨架首尾归属 ----

    /**
     * 两点输入出单段：首段起点退回首锚点、末段终点退回末锚点，段数 = 锚点数 - 1。
     * 改坏首尾退回（首末也中点化推出去）会让首尾端点断言红。
     */
    @Test
    fun `两点单段首尾归属原锚点`() {
        // 被 pin：StrokeSmoother.kt:251-268 buildSegments；:262 首段起点取 anchors[0]；
        // :264 末段终点取 anchors.last()。
        val points = listOf(pt(0f, 0f, pressure = 0.2f), pt(10f, 10f, pressure = 0.8f))
        val result = smooth(points, tolerance = 0.1f)
        assertTrue(result is StrokeSmoother.StrokeResult.Ok)
        val snapshot = (result as StrokeSmoother.StrokeResult.Ok).smoothed
        assertEquals(1, snapshot.segments.size)
        val segment = snapshot.segments.first()
        assertEquals(snapshot.anchors.first().x, segment.start.x, delta)
        assertEquals(snapshot.anchors.first().y, segment.start.y, delta)
        assertEquals(snapshot.anchors.last().x, segment.end.x, delta)
        assertEquals(snapshot.anchors.last().y, segment.end.y, delta)
    }
}
