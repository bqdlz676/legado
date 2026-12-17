package io.legado.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * [InkDotsPhase] 纯 JVM 单测（切片-15 三竖排云灰小点加载件）。
 *
 * 断言四件事：
 *  - 周期写死 600ms、枚数三枚、相邻相位步长 1/3 周期（120°）；
 *  - 相位随 600ms 周期重复，跨周期不倒退；
 *  - 三枚相邻相位差恒为 1/3 周期，不随采样时刻漂移；
 *  - 亮灭包络落在 [0.25, 1] 内且每枚都能爬到峰值（包络非空、不会全透明）。
 */
class InkDotsPhaseTest {

    private fun modDiff(a: Float, b: Float): Float = ((a - b) % 1f + 1f) % 1f

    @Test
    fun `period is 600ms and there are three dots`() {
        assertEquals(600, InkDotsPhase.PERIOD_MS)
        assertEquals(3, InkDotsPhase.DOT_COUNT)
        assertEquals(1f / 3f, InkDotsPhase.PHASE_STEP, 1e-6f)
    }

    @Test
    fun `phase repeats every 600ms period`() {
        for (t in 0L until InkDotsPhase.PERIOD_MS step 7) {
            assertEquals(
                InkDotsPhase.phase(0, t),
                InkDotsPhase.phase(0, t + InkDotsPhase.PERIOD_MS),
                1e-6f,
            )
            assertEquals(
                InkDotsPhase.alpha(1, t),
                InkDotsPhase.alpha(1, t + InkDotsPhase.PERIOD_MS),
                1e-6f,
            )
        }
    }

    @Test
    fun `adjacent dots are one third cycle apart at every sampled moment`() {
        for (t in 0L until InkDotsPhase.PERIOD_MS step 6) {
            val p0 = InkDotsPhase.phase(0, t)
            val p1 = InkDotsPhase.phase(1, t)
            val p2 = InkDotsPhase.phase(2, t)
            assertEquals(1f / 3f, modDiff(p1, p0), 1e-6f)
            assertEquals(1f / 3f, modDiff(p2, p1), 1e-6f)
            assertEquals(1f / 3f, modDiff(p0, p2), 1e-6f)
        }
    }

    @Test
    fun `envelope stays between idle and active and reaches peak`() {
        for (index in 0 until InkDotsPhase.DOT_COUNT) {
            var reachedPeak = false
            for (t in 0L until InkDotsPhase.PERIOD_MS step 3) {
                val a = InkDotsPhase.alpha(index, t)
                assertTrue("alpha 落在包络区间内", a in InkDotsPhase.IDLE_ALPHA..InkDotsPhase.ACTIVE_ALPHA)
                if (a >= 0.99f) reachedPeak = true
            }
            assertTrue("第 $index 枚在周期内爬到最亮档", reachedPeak)
        }
        // 三角包络：相位中点最亮，端点回落底亮度。
        assertEquals(1f, InkDotsPhase.envelope(0.5f), 1e-6f)
        assertEquals(InkDotsPhase.IDLE_ALPHA, InkDotsPhase.envelope(0f), 1e-6f)
    }

    @Test
    fun `negative clock normalizes without a negative phase`() {
        for (t in -600L..0L step 13) {
            val p = InkDotsPhase.phase(0, t)
            assertTrue("相位非负: $p", p >= 0f)
            assertTrue("相位落回 [0,1): $p", p < 1f)
        }
    }

    @Test
    fun `out of range index clamps to an endpoint dot`() {
        assertEquals(InkDotsPhase.phase(0, 120), InkDotsPhase.phase(-5, 120), 1e-6f)
        assertEquals(InkDotsPhase.phase(2, 120), InkDotsPhase.phase(9, 120), 1e-6f)
        assertTrue(abs(InkDotsPhase.alpha(2, 0) - InkDotsPhase.alpha(9, 0)) < 1e-6f)
    }
}
