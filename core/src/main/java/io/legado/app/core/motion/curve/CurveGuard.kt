package io.legado.app.core.motion.curve

/**
 * 控制点消毒回执：可用曲线 + 是否发生越界夹取 + 是否因非法输入回落线性。
 *
 * @property curve 消毒后的曲线；非法输入时为 [EaseCurve.LINEAR]。
 * @property clamped 任一控制点曾越界、被夹回合法区间。
 * @property linearFallback 输入含非有限值（NaN / ±Inf），已回落线性曲线。
 */
data class GuardResult(
    val curve: EaseCurve,
    val clamped: Boolean,
    val linearFallback: Boolean,
)

/**
 * 曲线控制点消毒：越界夹取 + 非法输入回落线性。
 *
 * 〔为什么需要本件〕上层拼曲线时可能给出越界控制点或脏值；本件在进入求值前统一收口：
 * 有限值夹回 [0,1]，非有限值（NaN / ±Inf）整条回落线性，不把坏值带进动画热路径。
 *
 * 〔分工边界〕本件只消毒与回执；不采样缓存、不判定单调性。允许 y 冲高的回弹预设（见
 * [EasePreset.SPRING_PREVIEW]）由上层直接取用，不经本件夹取。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一组输入两次消毒必得同一回执。
 */
object CurveGuard {

    /** 控制点合法区间下界。 */
    const val CONTROL_MIN: Double = 0.0

    /** 控制点合法区间上界。 */
    const val CONTROL_MAX: Double = 1.0

    /**
     * 消毒四个控制点。
     *
     * @return [GuardResult]；含非有限值时 `linearFallback=true`，夹取时 `clamped=true`。
     */
    fun sanitize(x1: Double, y1: Double, x2: Double, y2: Double): GuardResult {
        val inputs = listOf(x1, y1, x2, y2)
        if (inputs.any { !it.isFinite() }) {
            return GuardResult(EaseCurve.LINEAR, clamped = false, linearFallback = true)
        }
        val clamped = inputs.any { it < CONTROL_MIN || it > CONTROL_MAX }
        val cx1 = x1.coerceIn(CONTROL_MIN, CONTROL_MAX)
        val cy1 = y1.coerceIn(CONTROL_MIN, CONTROL_MAX)
        val cx2 = x2.coerceIn(CONTROL_MIN, CONTROL_MAX)
        val cy2 = y2.coerceIn(CONTROL_MIN, CONTROL_MAX)
        return GuardResult(EaseCurve(cx1, cy1, cx2, cy2), clamped = clamped, linearFallback = false)
    }
}
