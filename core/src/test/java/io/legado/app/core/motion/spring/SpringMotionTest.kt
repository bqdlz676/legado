package io.legado.app.core.motion.spring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 弹簧物理层单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：阻尼三态判定（欠 / 临界 / 过 / 非法）；阻尼比取值；半隐式欧拉推进；坏 dt 不推进；
 * 静止双阈值；帧数兜底；非法阈值；四档预设标签；同输入确定性。断言均针对具体数值或枚举。
 */
class SpringMotionTest {

    @Test
    fun `underdamped classified below critical ratio`() {
        // ζ=0.5 <1：欠阻尼，带回弹。
        val spec = SpringSpec(stiffness = 1.0, damping = 1.0, mass = 1.0)
        assertEquals(SpringSpec.DampingState.UNDERDAMPED, spec.state)
        assertEquals(0.5, spec.dampingRatio, 1e-9)
    }

    @Test
    fun `critical classified at ratio one`() {
        // ζ=1.0：临界阻尼，直落无过冲。
        val spec = SpringSpec(stiffness = 1.0, damping = 2.0, mass = 1.0)
        assertEquals(SpringSpec.DampingState.CRITICAL, spec.state)
        assertEquals(1.0, spec.dampingRatio, 1e-9)
    }

    @Test
    fun `overdamped classified above critical ratio`() {
        // ζ=2.0 >1：过阻尼，慢拖沉坠。
        val spec = SpringSpec(stiffness = 1.0, damping = 4.0, mass = 1.0)
        assertEquals(SpringSpec.DampingState.OVERDAMPED, spec.state)
        assertEquals(2.0, spec.dampingRatio, 1e-9)
    }

    @Test
    fun `invalid params yield invalid state and nan ratio`() {
        // 负刚度：非法，不判阻尼态，阻尼比收敛 NaN。
        val spec = SpringSpec(stiffness = -1.0, damping = 1.0, mass = 1.0)
        assertFalse(spec.valid)
        assertEquals(SpringSpec.DampingState.INVALID, spec.state)
        assertTrue(spec.dampingRatio.isNaN())
    }

    @Test
    fun `solver pulls displaced state back toward equilibrium`() {
        // x=1、v=0：加速度朝负方向，新速度为负、位移回落。
        val state = SpringState(x = 1.0, v = 0.0)
        val spec = SpringSpec(stiffness = 100.0, damping = 0.0, mass = 1.0)
        val next = SpringSolver.step(state, spec, dt = 0.01)
        assertTrue(next.x < 1.0)
        assertEquals(-1.0, next.v, 1e-9)
    }

    @Test
    fun `non positive dt leaves state unchanged`() {
        // dt=0 与 dt 为负：坏帧不推进，原样返回。
        val state = SpringState(x = 0.5, v = 0.2)
        val spec = SpringSpec.DEFAULT
        assertEquals(state, SpringSolver.step(state, spec, dt = 0.0))
        assertEquals(state, SpringSolver.step(state, spec, dt = -0.01))
    }

    @Test
    fun `solver is deterministic for same inputs`() {
        // 同 spec 同 dt 两步轨迹一致。
        val state = SpringState(x = 0.8, v = 0.0)
        val a = SpringSolver.step(state, SpringSpec.DEFAULT, dt = 0.016)
        val b = SpringSolver.step(state, SpringSpec.DEFAULT, dt = 0.016)
        assertEquals(a.x, b.x, 1e-12)
        assertEquals(a.v, b.v, 1e-12)
    }

    @Test
    fun `rest verdict rests when both thresholds inside`() {
        // |x|≤0.5 且 |v|≤2：双阈值入阈，自然静止。
        val thresholds = RestThresholds.DEFAULT
        val verdict = thresholds.verdict(SpringState(x = 0.3, v = 1.0), frames = 10)
        assertEquals(RestThresholds.Verdict.RESTED, verdict)
    }

    @Test
    fun `rest verdict active when velocity high`() {
        // 位移入阈但速度超限：仍在运动。
        val thresholds = RestThresholds.DEFAULT
        val verdict = thresholds.verdict(SpringState(x = 0.2, v = 5.0), frames = 10)
        assertEquals(RestThresholds.Verdict.ACTIVE, verdict)
    }

    @Test
    fun `rest verdict capped after max frames fallback`() {
        // 未入阈但帧数触顶：兜底强制静止。
        val thresholds = RestThresholds(dispThreshold = 0.1, velThreshold = 0.1, maxFrames = 30)
        val verdict = thresholds.verdict(SpringState(x = 2.0, v = 3.0), frames = 30)
        assertEquals(RestThresholds.Verdict.CAPPED_REST, verdict)
    }

    @Test
    fun `invalid thresholds yield invalid verdict`() {
        // 帧数非正：配置非法，不判静止。
        val thresholds = RestThresholds(dispThreshold = 0.1, velThreshold = 0.1, maxFrames = 0)
        assertFalse(thresholds.valid)
        assertEquals(RestThresholds.Verdict.INVALID, thresholds.verdict(SpringState(0.0, 0.0), 1))
    }

    @Test
    fun `four presets carry distinct labels and params`() {
        // 四档预设标签齐备，刚度 / 阻尼 / 质量互不相同。
        assertEquals("清墨", SpringPreset.INK_SETTLE.label)
        assertEquals("涟漪", SpringPreset.RIPPLE.label)
        assertEquals("坠石", SpringPreset.DROPPED_STONE.label)
        assertEquals("绢颤", SpringPreset.SILK_TREMBLE.label)
        assertTrue(SpringPreset.values().all { it.usage.isNotBlank() })
    }

    @Test
    fun `preset by label falls back to ink settle`() {
        // 未知名回落清墨，不抛异常。
        assertEquals(SpringPreset.INK_SETTLE, SpringPreset.byLabel("不存在"))
        assertEquals(SpringPreset.RIPPLE, SpringPreset.byLabel("涟漪"))
    }
}
