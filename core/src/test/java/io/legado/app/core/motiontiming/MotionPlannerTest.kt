package io.legado.app.core.motiontiming

import io.legado.app.core.motiontiming.curve.CurvePreset
import io.legado.app.core.motiontiming.plan.MotionGuard
import io.legado.app.core.motiontiming.plan.MotionPlanner
import io.legado.app.core.motiontiming.plan.MotionProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plan 子包测试：三表截断、start 累加、负 gap 归零、段内进度、空表兜底。
 * 仅使用 org.junit.Test 与 org.junit.Assert.*。
 */
class MotionPlannerTest {

    @Test
    fun 三表按最短截断() {
        val plans = MotionPlanner.sequence(
            names = listOf("a", "b", "c"),
            durations = listOf(100L, 200L),
            curves = listOf(CurvePreset.STANDARD, CurvePreset.DECELERATE, CurvePreset.SHARP),
        )
        // 以最短的时长表为准，只生成两段
        assertEquals(2, plans.size)
        assertEquals("a", plans[0].name)
        assertEquals("b", plans[1].name)
    }

    @Test
    fun startMs累加时长加间隔() {
        val plans = MotionPlanner.sequence(
            names = listOf("a", "b"),
            durations = listOf(100L, 120L),
            curves = listOf(CurvePreset.STANDARD, CurvePreset.SHARP),
            gapMs = 20L,
        )
        assertEquals(0L, plans[0].startMs)
        // 第二段起点 = 100 + 20 = 120
        assertEquals(120L, plans[1].startMs)
        assertEquals(100L, plans[0].durationMs)
        assertEquals(120L, plans[1].durationMs)
    }

    @Test
    fun 负gap归零紧贴() {
        val plans = MotionPlanner.sequence(
            names = listOf("a", "b"),
            durations = listOf(100L, 120L),
            curves = listOf(CurvePreset.STANDARD, CurvePreset.SHARP),
            gapMs = -30L,
        )
        // 负间隔归零，第二段紧贴第一段终点
        assertEquals(100L, plans[1].startMs)
    }

    @Test
    fun 段内进度早0晚1() {
        val plans = MotionPlanner.sequence(
            names = listOf("a"),
            durations = listOf(200L),
            curves = listOf(CurvePreset.STANDARD),
        )
        val p = plans[0]
        // 早于起点回 0f
        assertEquals(0f, MotionProgress.at(p, -10L), 1e-4f)
        assertEquals(0f, MotionProgress.at(p, 0L), 1e-4f)
        // 到/超终点回 1f
        assertEquals(1f, MotionProgress.at(p, 200L), 1e-4f)
        assertEquals(1f, MotionProgress.at(p, 300L), 1e-4f)
        // 段内中点进度介于 0..1
        val mid = MotionProgress.at(p, 100L)
        assertTrue(mid > 0f && mid < 1f)
    }

    @Test
    fun 空表兜底默认220段() {
        val plans = MotionGuard.ensure(emptyList())
        assertEquals(1, plans.size)
        assertEquals(220L, plans[0].durationMs)
        assertEquals("default", plans[0].name)
        // 非空表原样保留，不重复兜底
        val kept = MotionGuard.ensure(plans)
        assertEquals(1, kept.size)
    }
}
