package io.legado.app.core.text.layout.spring

import kotlin.math.abs
import kotlin.math.max

/**
 * 弹簧收敛循环：逐帧推进到收敛，或步数用尽。
 *
 * 〔为什么需要本件〕单帧积分由 [SpringStep] 负责；动效开场、数值回贴、预览落位这类
 * 一次性推进场景需要「一直跑到停」的闭环：循环到 [SpringState.isSettled] 为止，
 * 步数上限是兜底闸，防止参数过软时永远微振把线程挂住。
 *
 * 〔收敛口径〕自然收敛：位置与速度同时进阈值。步数用尽仍未收敛：标 [Result.timedOut]，
 * 并把值直接吸到 target、速度清零，标 [Result.snapped]——结尾硬切只在接近目标时由上层复用，
 * 本层不判断该不该吸，只如实留痕。
 *
 * 〔步数口径〕[maxSteps] ≤ 0 时回落 [DEFAULT_MAX_STEPS]，标 [Result.clamped]，
 * 与 dt 钳制同属「输入非法被兜底」一类留痕。
 *
 * 〔纯度承诺〕纯函数簇，不改入参；无 IO、无 clock、无随机；不 import 平台与 ui 包。
 */
object Converge {

    /** 默认步数上限：maxSteps ≤ 0 时回落；240 帧在 60fps 下约 4 秒，足够软弹簧收尾。 */
    const val DEFAULT_MAX_STEPS: Int = 240

    /**
     * 循环推进直到收敛或步数用尽。
     *
     * @param state 起始状态
     * @param spec 弹簧参数
     * @param maxSteps 最大推进帧数；≤0 回落默认并标 clamped
     * @param dtMs 每帧间隔（毫秒），逐帧钳制口径见 [SpringStep]
     * @return [Result] 终态、实推进帧数与四类留痕标记、超调量、稳态误差
     */
    fun run(state: SpringState, spec: SpringSpec, maxSteps: Int, dtMs: Double): Result {
        var clamped = false
        var limit = maxSteps
        if (limit <= 0) {
            limit = DEFAULT_MAX_STEPS
            clamped = true
        }

        var current = state
        var steps = 0
        var maxOvershoot = 0.0
        val startDisp = state.value - state.target

        while (steps < limit) {
            if (current.isSettled(spec)) break
            val stepResult = SpringStep.step(current, spec, dtMs)
            current = stepResult.state
            steps += 1

            // 超调：越过目标后在对侧走出的最大距离；同侧靠近不计超调。
            val excursion = when {
                startDisp > 0.0 -> max(0.0, current.target - current.value)
                startDisp < 0.0 -> max(0.0, current.value - current.target)
                else -> 0.0
            }
            if (excursion > maxOvershoot) maxOvershoot = excursion
        }

        var timedOut = false
        var snapped = false
        var finalState = current
        if (!current.isSettled(spec)) {
            timedOut = true
            snapped = true
            // 兜底吸到目标：位置贴死、速度清零，不再留残余漂移。
            finalState = SpringState(current.target, 0.0, current.target)
        }

        val steadyError = abs(finalState.value - finalState.target)
        return Result(
            state = finalState,
            steps = steps,
            clamped = clamped,
            timedOut = timedOut,
            snapped = snapped,
            maxOvershoot = maxOvershoot,
            steadyError = steadyError,
        )
    }

    /**
     * 收敛结果快照。
     *
     * @param state 终态（snapped 时已贴到 target、速度清零）
     * @param steps 实际推进帧数
     * @param clamped maxSteps ≤0 被兜底到默认上限
     * @param timedOut 步数用尽仍未自然收敛
     * @param snapped 终态由兜底吸到 target（非自然落位）
     * @param maxOvershoot 推进过程中越过目标对侧的最大距离
     * @param steadyError 终态位置与目标的绝对差（snapped 后为 0）
     */
    data class Result(
        val state: SpringState,
        val steps: Int,
        val clamped: Boolean,
        val timedOut: Boolean,
        val snapped: Boolean,
        val maxOvershoot: Double,
        val steadyError: Double,
    )
}
