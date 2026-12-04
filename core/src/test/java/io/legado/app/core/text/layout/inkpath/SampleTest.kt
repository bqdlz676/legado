package io.legado.app.core.text.layout.inkpath

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Sample] 采样清洗单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖写码单 ① 坐标非有限判 invalid 丢弃；② pressure 越界钳制标 clamped；
 * ③ 时间非递增用上一值兜底标 timeFixed。每条用例标注「改坏哪条生产规则会让它红」。
 */
class SampleTest {

    private fun raw(x: Float, y: Float, tMs: Long, pressure: Float) = RawSample(x, y, tMs, pressure)

    /** ① 坐标非有限（NaN / Inf）整点丢弃，其余点按序保留；改坏非有限判据会让非法点混进列。 */
    @Test
    fun nonFiniteCoordIsInvalidAndDropped() {
        val cleaned = Sample.clean(
            listOf(
                raw(0f, 0f, 0L, 0.5f),
                raw(Float.NaN, 1f, 1L, 0.5f),
                raw(2f, Float.POSITIVE_INFINITY, 2L, 0.5f),
                raw(3f, 3f, 3L, 0.5f),
            ),
        )
        assertEquals(2, cleaned.invalid)
        assertEquals(2, cleaned.points.size)
        assertEquals(0f, cleaned.points[0].x, 1e-6f)
        assertEquals(3f, cleaned.points[1].x, 1e-6f)
    }

    /** ② 压感 >1 钳到 1、<0 钳到 0，逐点留 pressureClamped；改坏钳制会让越界值原样进笔宽映射。 */
    @Test
    fun pressureOutOfRangeIsClampedAndMarked() {
        val cleaned = Sample.clean(
            listOf(
                raw(0f, 0f, 0L, 1.5f),
                raw(1f, 1f, 1L, -0.2f),
                raw(2f, 2f, 2L, 0.5f),
            ),
        )
        assertEquals(2, cleaned.clamped)
        assertEquals(1f, cleaned.points[0].pressure, 1e-6f)
        assertEquals(0f, cleaned.points[1].pressure, 1e-6f)
        assertTrue(cleaned.points[0].pressureClamped)
        assertTrue(cleaned.points[1].pressureClamped)
        assertEquals(0.5f, cleaned.points[2].pressure, 1e-6f)
    }

    /** ③ 时间回退或相等钉在上一有效值并标 timeFixed；递增时间原样保留。改坏兜底会让速度算出负值。 */
    @Test
    fun nonIncreasingTimeIsFixedToPrevious() {
        val cleaned = Sample.clean(
            listOf(
                raw(0f, 0f, 10L, 0.5f),
                raw(1f, 1f, 5L, 0.5f),
                raw(2f, 2f, 10L, 0.5f),
                raw(3f, 3f, 20L, 0.5f),
            ),
        )
        assertEquals(2, cleaned.timeFixed)
        assertEquals(10L, cleaned.points[1].tMs)
        assertEquals(10L, cleaned.points[2].tMs)
        assertEquals(20L, cleaned.points[3].tMs)
        assertTrue(cleaned.points[1].timeFixed)
        assertTrue(cleaned.points[2].timeFixed)
    }
}
