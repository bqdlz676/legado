package io.legado.app.core.text.layout.transition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 转场时间轴单测：阶段边界、段内进度、越界钳制、总时长。纯 JVM 夹具，不读资产、不联网。
 */
class TimelineTest {

    private val spec = TransitionSpec(
        holdMs = 300L,
        fadeInMs = 200L,
        fadeOutMs = 100L,
        easing = Easing.LINEAR,
    )

    // ⑤ totalMs 等于三段有效时长之和。
    @Test
    fun `totalMs equals sum of three segments`() {
        assertEquals(600L, Timeline.totalMs(spec))
        assertEquals(600L, spec.totalMs)
    }

    // ③ 各阶段边界正确：边界时刻归后一段，段内进度对位。
    @Test
    fun `stage boundaries map to correct stage and progress`() {
        assertEquals(Stage.IN, Timeline.stageAt(spec, 0L).stage)
        assertEquals(0.0, Timeline.stageAt(spec, 0L).progress, 1e-9)
        assertEquals(Stage.IN, Timeline.stageAt(spec, 100L).stage)
        assertEquals(0.5, Timeline.stageAt(spec, 100L).progress, 1e-9)

        assertEquals(Stage.HOLD, Timeline.stageAt(spec, 200L).stage)
        assertEquals(0.0, Timeline.stageAt(spec, 200L).progress, 1e-9)
        assertEquals(Stage.HOLD, Timeline.stageAt(spec, 350L).stage)
        assertEquals(0.5, Timeline.stageAt(spec, 350L).progress, 1e-9)

        assertEquals(Stage.OUT, Timeline.stageAt(spec, 500L).stage)
        assertEquals(0.0, Timeline.stageAt(spec, 500L).progress, 1e-9)
        assertEquals(Stage.OUT, Timeline.stageAt(spec, 550L).stage)
        assertEquals(0.5, Timeline.stageAt(spec, 550L).progress, 1e-9)

        assertEquals(Stage.DONE, Timeline.stageAt(spec, 600L).stage)
        assertEquals(1.0, Timeline.stageAt(spec, 600L).progress, 1e-9)
    }

    // ④ elapsedMs 越界：负向钳 0、正向钳 total，均标 clamped；区间内不标。
    @Test
    fun `elapsed out of range clamped and flagged`() {
        val below = Timeline.stageAt(spec, -50L)
        assertTrue(below.clamped)
        assertEquals(Stage.IN, below.stage)
        assertEquals(0.0, below.progress, 1e-9)

        val above = Timeline.stageAt(spec, 900L)
        assertTrue(above.clamped)
        assertEquals(Stage.DONE, above.stage)
        assertEquals(1.0, above.progress, 1e-9)

        val inside = Timeline.stageAt(spec, 300L)
        assertFalse(inside.clamped)
    }
}
