package io.legado.app.core.text.layout.spring

/**
 * 弹簧单帧推进：半隐式欧拉积分。
 *
 * 〔为什么用半隐式欧拉〕先按旧状态算加速度更新速度，再用新速度更新位置。相比显式欧拉，
 * 它在刚度偏高时能量不易单调外逃，帧率抖动下更稳；仍属显式类格式，大 dt 下会发散，
 * 故 [step] 把 dt 钳到 [MIN_DT_MS]..[MAX_DT_MS]，掉帧超长帧不再按真实间隔硬积。
 *
 * 〔目标中途改变〕状态自带 target；上层切换目标时新建状态并原样带上当前速度，本件只按
 * 新 gap 算加速度，速度沿欧拉更新平滑过渡，不做位置/速度瞬移。
 *
 * 〔积分口径〕运动方程 m·a = −k·(x−target) − c·v；dt 由毫秒折秒后代入。
 * 〔纯度承诺〕纯函数，不改入参；无 IO、无 clock、无随机；不 import 平台与 ui 包。
 */
object SpringStep {

    /** dt 下界（毫秒）：负帧按 0 处理，避免时间倒流回灌。 */
    const val MIN_DT_MS: Double = 0.0

    /** dt 上界（毫秒）：超过即钳住；64ms 约对应 15fps 掉帧，再大积分步长会爆。 */
    const val MAX_DT_MS: Double = 64.0

    /**
     * 推进一帧。
     *
     * @param state 当前弹簧状态
     * @param spec 弹簧参数（非法时内部已回落默认值）
     * @param dtMs 本帧间隔（毫秒）；钳到 0..64
     * @return [Result] 新状态与 dt 是否发生过钳制
     */
    fun step(state: SpringState, spec: SpringSpec, dtMs: Double): Result {
        val finiteDt = if (dtMs.isFinite()) dtMs else MIN_DT_MS
        val clampedDt = finiteDt.coerceIn(MIN_DT_MS, MAX_DT_MS)
        val dtClamped = clampedDt != finiteDt || !dtMs.isFinite()
        val dt = clampedDt / 1000.0

        val gap = state.value - state.target
        val acceleration = -(spec.k / spec.m) * gap - (spec.c / spec.m) * state.velocity

        // 半隐式欧拉：速度先更新，位置用新速度更新。
        val velocityNew = state.velocity + acceleration * dt
        val valueNew = state.value + velocityNew * dt

        return Result(
            state = SpringState(valueNew, velocityNew, state.target),
            dtClamped = dtClamped,
        )
    }

    /**
     * 单帧结果。
     *
     * @param state 推进后的新状态（不可变）
     * @param dtClamped 本帧 dt 是否被钳制（越界或非有限）
     */
    data class Result(
        val state: SpringState,
        val dtClamped: Boolean,
    )
}
