package io.legado.app.core.text.layout.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 翻页动效内核单测：过渡信封首尾与钳制、方向符号、透明度两端、整行停驻半行阈值、
 * 浮层三段强度、零时长收口、缓动首尾与弹性值域、统计复算。纯 JVM 夹具，不读资产、不联网。
 */
class MotionKernelTest {

    // ① 进度 0 时起始页未动 / 目标页离屏，进度 1 时起始页离屏 / 目标页归位。
    @Test
    fun `transition rest at zero and settled at one`() {
        val start = PageTransition.of(0f, PageTransition.Direction.FORWARD, travel = 200f)
        assertEquals(0f, start.oldOffset, 1e-6f)
        assertEquals(200f, start.newOffset, 1e-6f)
        assertEquals(1f, start.oldAlpha, 1e-6f)
        assertEquals(0f, start.newAlpha, 1e-6f)

        val end = PageTransition.of(1f, PageTransition.Direction.FORWARD, travel = 200f)
        assertEquals(-200f, end.oldOffset, 1e-6f)
        assertEquals(0f, end.newOffset, 1e-6f)
        assertEquals(0f, end.oldAlpha, 1e-6f)
        assertEquals(1f, end.newAlpha, 1e-6f)
    }

    // ② 进度越界钳入 0..1 并标 clamped；区间内不标；非有限值按 0 收口并标。
    @Test
    fun `out of range progress clamped and flagged`() {
        val below = PageTransition.of(-0.2f, PageTransition.Direction.FORWARD)
        assertEquals(0f, below.progress, 1e-6f)
        assertTrue(below.clamped)

        val above = PageTransition.of(1.4f, PageTransition.Direction.BACKWARD)
        assertEquals(1f, above.progress, 1e-6f)
        assertTrue(above.clamped)

        val inside = PageTransition.of(0.5f, PageTransition.Direction.FORWARD)
        assertEquals(0.5f, inside.progress, 1e-6f)
        assertFalse(inside.clamped)

        val nan = PageTransition.of(Float.NaN, PageTransition.Direction.FORWARD)
        assertTrue(nan.clamped)
        assertEquals(0f, nan.progress, 1e-6f)
    }

    // ③ 前后方向位移符号相反：向前旧页出负侧、新页入正侧；向后镜像。
    @Test
    fun `forward and backward offsets carry opposite signs`() {
        val forward = PageTransition.of(0.5f, PageTransition.Direction.FORWARD, travel = 100f)
        val backward = PageTransition.of(0.5f, PageTransition.Direction.BACKWARD, travel = 100f)

        assertTrue(forward.oldOffset < 0f && forward.newOffset > 0f)
        assertTrue(backward.oldOffset > 0f && backward.newOffset < 0f)
        assertEquals(forward.oldOffset, -backward.oldOffset, 1e-6f)
        assertEquals(forward.newOffset, -backward.newOffset, 1e-6f)
    }

    // ④ 透明度信封两端：起始页 1→0，目标页 0→1，两方向同口径。
    @Test
    fun `alpha envelope endpoints are zero and one`() {
        for (direction in PageTransition.Direction.values()) {
            val start = PageTransition.of(0f, direction)
            assertEquals(1.0, start.oldAlpha.toDouble(), 1e-9)
            assertEquals(0.0, start.newAlpha.toDouble(), 1e-9)

            val end = PageTransition.of(1f, direction)
            assertEquals(0.0, end.oldAlpha.toDouble(), 1e-9)
            assertEquals(1.0, end.newAlpha.toDouble(), 1e-9)
        }
    }

    // ⑤ 距上一行 ≤ 半行吸回，> 半行进位；恰好半行按吸回收口。
    @Test
    fun `snap back within half row and advance beyond half row`() {
        val back = SnapResult.snap(offset = 9, rowHeight = 20)
        assertEquals(0, back.snappedOffset)
        assertEquals(9, back.residual)

        val advance = SnapResult.snap(offset = 11, rowHeight = 20)
        assertEquals(20, advance.snappedOffset)
        assertEquals(-9, advance.residual)

        val tie = SnapResult.snap(offset = 10, rowHeight = 20)
        assertEquals(0, tie.snappedOffset)
        assertEquals(10, tie.residual)
    }

    // ⑥ 零甩动停驻到最近整行；向前余速带残余进位，向后余速吸回当前行。
    @Test
    fun `zero velocity snaps to nearest whole row`() {
        assertEquals(0, SnapResult.snap(offset = 4, rowHeight = 20, velocity = 0).snappedOffset)
        assertEquals(20, SnapResult.snap(offset = 16, rowHeight = 20, velocity = 0).snappedOffset)
        assertEquals(20, SnapResult.snap(offset = 20, rowHeight = 20, velocity = 0).snappedOffset)

        val forwardFling = SnapResult.snap(offset = 9, rowHeight = 20, velocity = 1)
        assertEquals(20, forwardFling.snappedOffset)
        val backwardFling = SnapResult.snap(offset = 9, rowHeight = 20, velocity = -1)
        assertEquals(0, backwardFling.snappedOffset)
    }

    // ⑦ 浮层三段强度：淡入线性上升、停留恒 1、淡出线性回落，边界取端点终态。
    @Test
    fun `fade envelope follows enter hold exit segments`() {
        val envelope = FadeEnvelope(enterMillis = 100, holdMillis = 100, exitMillis = 100)
        assertEquals(300L, envelope.totalMillis)

        assertEquals(0.0, envelope.intensityAt(0), 1e-9)
        assertEquals(0.5, envelope.intensityAt(50), 1e-9)
        assertEquals(1.0, envelope.intensityAt(150), 1e-9)
        assertEquals(0.5, envelope.intensityAt(250), 1e-9)
        assertEquals(0.0, envelope.intensityAt(300), 1e-9)
        assertEquals(0.0, envelope.intensityAt(-10), 1e-9)
        assertEquals(0.0, envelope.intensityAt(3000), 1e-9)
    }

    // ⑧ 总时长为 0 直接给终态（已隐，强度 0），不除零；空段跳过直接落相邻段。
    @Test
    fun `zero total length returns terminal state without divide`() {
        val empty = FadeEnvelope(0, 0, 0)
        assertEquals(0L, empty.totalMillis)
        assertEquals(0.0, empty.intensityAt(0), 1e-9)
        assertEquals(0.0, empty.intensityAt(10_000), 1e-9)

        val holdOnly = FadeEnvelope(0, 50, 0)
        assertEquals(1.0, holdOnly.intensityAt(10), 1e-9)
        assertEquals(0.0, holdOnly.intensityAt(60), 1e-9)
    }

    // ⑨ 三种缓动首尾都取 0 与 1；线性中点 0.5，减速中点高于线性（先快后慢）。
    @Test
    fun `easing endpoints are zero and one`() {
        for (easing in Easing.values()) {
            assertEquals(0.0, easing.sample(0.0), 1e-9)
            assertEquals(1.0, easing.sample(1.0), 1e-9)
        }
        assertEquals(0.5, Easing.LINEAR.sample(0.5), 1e-9)
        assertEquals(0.75, Easing.DECELERATE.sample(0.5), 1e-9)
    }

    // ⑩ 弹性输出全有限、不越合法值域；首尾精确取 0 / 1；线性与减速恒在 [0,1]。
    @Test
    fun `elastic stays within legal value range`() {
        val ceiling = Easing.ELASTIC.elasticOvershootCeiling
        for (step in 0..100) {
            val t = step / 100.0
            val v = Easing.ELASTIC.sample(t)
            assertTrue(v.isFinite())
            assertTrue(v >= -0.01)
            assertTrue(v <= ceiling)
        }
        assertEquals(0.0, Easing.ELASTIC.sample(0.0), 1e-9)
        assertEquals(1.0, Easing.ELASTIC.sample(1.0), 1e-9)

        for (easing in listOf(Easing.LINEAR, Easing.DECELERATE)) {
            for (step in 0..100) {
                val v = easing.sample(step / 100.0)
                assertTrue(v in 0.0..1.0)
            }
        }
    }

    // ⑪ 统计与输入一致：次数、钳制次数、平均残余按绝对值复算；空序列全零不除零。
    @Test
    fun `motion stats match independent input recomputation`() {
        val transitions = listOf(
            PageTransition.of(-1f, PageTransition.Direction.FORWARD), // clamped
            PageTransition.of(0.5f, PageTransition.Direction.FORWARD),
        )
        val snaps = listOf(
            SnapResult.snap(offset = 9, rowHeight = 20),   // residual 9
            SnapResult.snap(offset = 11, rowHeight = 20), // residual -9
        )
        val stats = MotionStats.of(transitions, snaps)

        assertEquals(2, stats.transitionCount)
        assertEquals(2, stats.snapCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(9.0, stats.averageResidual, 1e-9)

        val empty = MotionStats.of(emptyList(), emptyList())
        assertEquals(MotionStats.Empty, empty)
        assertEquals(0, empty.transitionCount)
        assertEquals(0.0, empty.averageResidual, 1e-9)
    }
}
