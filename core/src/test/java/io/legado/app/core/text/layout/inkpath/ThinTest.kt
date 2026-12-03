package io.legado.app.core.text.layout.inkpath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Thin] 距离抽稀 + 共线剔除单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖写码单 ④ minDistPx ≤0 判 invalid 回落默认；⑤ 共线点被抽掉标 collinear；
 * ⑥ 首末点永不丢；⑦ 抽稀后少于两点标 degenerate 返前两点。
 */
class ThinTest {

    private fun clean(x: Float, y: Float, tMs: Long = 0L, pressure: Float = 0.5f) =
        CleanSample(x = x, y = y, tMs = tMs, pressure = pressure, pressureClamped = false, timeFixed = false)

    /** ④ 距离阈值非正判 invalid，回落默认 1px 继续抽稀；改坏回落会让整笔被拒或阈值留脏值。 */
    @Test
    fun nonPositiveMinDistanceIsInvalidAndFallsBack() {
        val points = listOf(clean(0f, 0f), clean(0.5f, 0f), clean(2f, 0f))
        val out = Thin.thin(points, minDistPx = -1f)
        assertEquals(1, out.invalid)
        assertEquals(2, out.points.size)
        assertEquals(0f, out.points[0].x, 1e-6f)
        assertEquals(2f, out.points[1].x, 1e-6f)
    }

    /** ⑤ 同一直线上的中间点被共线判定剔除并标 collinear；改坏共线判据会让冗余点全保留。 */
    @Test
    fun collinearMiddleIsDropped() {
        val points = listOf(clean(0f, 0f), clean(10f, 0f), clean(20f, 0f))
        val out = Thin.thin(points, minDistPx = 1f)
        assertEquals(1, out.collinear)
        assertEquals(2, out.points.size)
    }

    /** ⑥ 连续共线段只剔中间点，首末锚点必在列内；改坏保护会让起收笔位置漂走。 */
    @Test
    fun firstAndLastAreNeverDropped() {
        val points = listOf(clean(0f, 0f), clean(10f, 0f), clean(20f, 0f), clean(30f, 0f))
        val out = Thin.thin(points, minDistPx = 1f)
        assertEquals(points.first(), out.points.first())
        assertEquals(points.last(), out.points.last())
    }

    /** ⑦ 抽稀后不足两点标 degenerate，回退原列前两点；改坏兜底会返回空列让上层崩。 */
    @Test
    fun degenerateFallsBackToFirstTwo() {
        val points = listOf(clean(0f, 0f), clean(0.2f, 0f))
        val out = Thin.thin(points, minDistPx = 1f)
        assertTrue(out.degenerate)
        assertEquals(2, out.points.size)
        assertEquals(points[0], out.points[0])
        assertEquals(points[1], out.points[1])
    }
}
