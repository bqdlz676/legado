package io.legado.app.core.text.layout.spring

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 弹簧状态积分与收敛判定单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：①非法参数回落默认；②dampingRatio 计算；③三档阻尼边界；④isSettled 双条件；
 * ⑤step 向目标靠近；⑥dt 超 64ms 被钳制；⑦目标中途改变速度不跳变；⑧欠阻尼出现超调；
 * ⑨临界阻尼无超调；⑩步数用尽标 timeout 并 snapped；⑪统计与输入一致。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class SpringEngineTest {

    private val defaultSpec = SpringSpec.default()

    // —— ① 参数 ≤0 判 invalid 并回落默认 ——

    @Test
    fun `non positive parameter is invalid and falls back to defaults`() {
        val zeroStiffness = SpringSpec(0.0, 26.0, 1.0)
        assertFalse(zeroStiffness.valid)
        assertEquals(SpringSpec.DEFAULT_STIFFNESS, zeroStiffness.k, 0.0)
        assertEquals(SpringSpec.DEFAULT_DAMPING, zeroStiffness.c, 0.0)
        assertEquals(SpringSpec.DEFAULT_MASS, zeroStiffness.m, 0.0)

        val negativeDamping = SpringSpec(180.0, -1.0, 0.5)
        assertFalse(negativeDamping.valid)
        assertEquals(SpringSpec.DEFAULT_STIFFNESS, negativeDamping.k, 0.0)
        assertEquals(SpringSpec.DEFAULT_DAMPING, negativeDamping.c, 0.0)
        assertEquals(SpringSpec.DEFAULT_MASS, negativeDamping.m, 0.0)

        val nanStiffness = SpringSpec(Double.NaN, 26.0, 1.0)
        assertFalse(nanStiffness.valid)
        assertEquals(SpringSpec.DEFAULT_STIFFNESS, nanStiffness.k, 0.0)
    }

    // —— ② dampingRatio 计算正确 ——

    @Test
    fun `damping ratio divides by critical damping two root k m`() {
        // k=100, m=1 → c_crit=20；c=20 → ζ=1，c=10 → ζ=0.5，c=40 → ζ=2。
        assertEquals(1.0, SpringSpec(100.0, 20.0, 1.0).dampingRatio, 1e-9)
        assertEquals(0.5, SpringSpec(100.0, 10.0, 1.0).dampingRatio, 1e-9)
        assertEquals(2.0, SpringSpec(100.0, 40.0, 1.0).dampingRatio, 1e-9)
    }

    // —— ③ 三档阻尼判定边界（容差 1e-3）——

    @Test
    fun `three damping zones split at critical band with tolerance`() {
        val critical = SpringSpec(100.0, 20.0, 1.0)
        assertTrue(critical.isCritical)
        assertFalse(critical.isUnderdamped)
        assertFalse(critical.isOverdamped)

        assertTrue(SpringSpec(100.0, 10.0, 1.0).isUnderdamped)
        assertTrue(SpringSpec(100.0, 40.0, 1.0).isOverdamped)

        // ζ=1.0005 落在临界带内（|ζ−1|=5e-4 ≤1e-3）→ 仍判临界。
        val nearCritical = SpringSpec(100.0, 20.01, 1.0)
        assertTrue(nearCritical.isCritical)
        // ζ=1.0015 超出上界 → 过阻尼。
        assertTrue(SpringSpec(100.0, 20.03, 1.0).isOverdamped)
        // ζ=0.9985 低于下界 → 欠阻尼。
        assertTrue(SpringSpec(100.0, 19.97, 1.0).isUnderdamped)
    }

    // —— ④ isSettled 需同时满足位置与速度 ——

    @Test
    fun `settled requires both position close and velocity low`() {
        assertTrue(SpringState(0.0, 0.0, 0.0).isSettled(defaultSpec))

        // 位置贴近但速度仍在冲 → 未收敛。
        assertFalse(SpringState(0.001, 5.0, 0.0).isSettled(defaultSpec))
        // 速度很小但位置悬在远处 → 未收敛。
        assertFalse(SpringState(5.0, 0.001, 0.0).isSettled(defaultSpec))
    }

    // —— ⑤ step 向目标靠近 ——

    @Test
    fun `step moves value toward target with restoring velocity`() {
        val state = SpringState(10.0, 0.0, 0.0)
        val result = SpringStep.step(state, defaultSpec, 16.0)
        assertTrue(result.state.value < state.value)
        assertTrue(kotlin.math.abs(result.state.value) < kotlin.math.abs(state.value - state.target))
        assertTrue(result.state.velocity < 0.0)
        assertFalse(result.dtClamped)
    }

    // —— ⑥ dt 超 64ms 被钳制 ——

    @Test
    fun `dt outside zero to sixty four is clamped`() {
        val state = SpringState(10.0, 0.0, 0.0)
        assertTrue(SpringStep.step(state, defaultSpec, 100.0).dtClamped)
        assertTrue(SpringStep.step(state, defaultSpec, -5.0).dtClamped)
        assertTrue(SpringStep.step(state, defaultSpec, Double.NaN).dtClamped)
        assertFalse(SpringStep.step(state, defaultSpec, 64.0).dtClamped)
        assertFalse(SpringStep.step(state, defaultSpec, 0.0).dtClamped)
        assertFalse(SpringStep.step(state, defaultSpec, 16.0).dtClamped)
    }

    // —— ⑦ 目标中途改变速度不跳变 ——

    @Test
    fun `target switch keeps current velocity without teleport`() {
        val before = SpringState(5.0, 3.0, 0.0)
        // 上层切目标：新建状态带上原位置与原速度，速度字段原样保留。
        val afterTargetChange = before.copy(target = 10.0)
        assertEquals(before.value, afterTargetChange.value, 0.0)
        assertEquals(before.velocity, afterTargetChange.velocity, 0.0)

        val stepped = SpringStep.step(afterTargetChange, defaultSpec, 16.0)
        assertTrue(stepped.state.velocity.isFinite())
        // 速度只按新 gap 的加速度做有限欧拉更新，不被吸到 0 或目标速度。
        assertFalse(stepped.state.velocity == 0.0)
    }

    // —— ⑧ 欠阻尼出现超调 ——

    @Test
    fun `underdamped spring overshoots past target`() {
        // ζ≈0.283，回弹余量充足；8ms 步长保证离散积分不失真。
        val spec = SpringSpec(200.0, 8.0, 1.0)
        val result = Converge.run(SpringState(1.0, 0.0, 0.0), spec, 240, 8.0)
        assertTrue(result.maxOvershoot > 0.05)
        assertFalse(result.timedOut)
        assertFalse(result.snapped)
    }

    // —— ⑨ 临界阻尼无超调 ——

    @Test
    fun `critical damping settles without overshoot`() {
        val spec = SpringSpec(100.0, 20.0, 1.0)
        val result = Converge.run(SpringState(1.0, 0.0, 0.0), spec, 240, 8.0)
        assertTrue(result.maxOvershoot < 1e-6)
        assertFalse(result.timedOut)
        assertFalse(result.snapped)
        assertTrue(result.state.isSettled(spec))
    }

    // —— ⑩ run 步数用尽标 timeout 并 snapped ——

    @Test
    fun `exhausted steps mark timeout and snap to target`() {
        val soft = SpringSpec(10.0, 1.0, 1.0)
        val result = Converge.run(SpringState(10.0, 0.0, 0.0), soft, 2, 16.0)
        assertEquals(2, result.steps)
        assertTrue(result.timedOut)
        assertTrue(result.snapped)
        assertEquals(0.0, result.state.value, 0.0)
        assertEquals(0.0, result.state.velocity, 0.0)

        // maxSteps ≤0 回落默认上限并标 clamped。
        val fallback = Converge.run(SpringState(10.0, 0.0, 0.0), soft, 0, 16.0)
        assertTrue(fallback.clamped)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = SpringStats()
        stats.recordSpec(SpringSpec(0.0, 1.0, 1.0)) // invalid ×1

        val clampedStep = SpringStep.step(SpringState(1.0, 0.0, 0.0), defaultSpec, 100.0)
        stats.recordStep(clampedStep) // frames +1，clamped ×1

        val converge = Converge.Result(
            state = SpringState(0.0, 0.0, 0.0),
            steps = 7,
            clamped = false,
            timedOut = true,
            snapped = true,
            maxOvershoot = 0.3,
            steadyError = 0.0,
        )
        stats.recordConverge(converge)

        val snap = stats.snapshot()
        assertEquals(8, snap.frames)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(1, snap.timeoutCount)
        assertEquals(1, snap.snappedCount)
        assertEquals(0.3, snap.maxOvershoot, 1e-9)
        assertEquals(0.0, snap.steadyError, 1e-9)

        assertEquals(SpringStats.Empty, SpringStats().snapshot())
    }
}
