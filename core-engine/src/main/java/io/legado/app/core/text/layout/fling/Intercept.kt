package io.legado.app.core.text.layout.fling

import kotlin.math.abs

/**
 * 触摸接管：手指重新按住页面时立刻吃掉惯性，速度清零，只留一段随时间散尽的残余位移。
 *
 * 〔为什么接管即清零〕惯性是甩手那一刻的速度；手指按住后再带着旧速度滑，会跟手指
 * 动作打架（甩出去又被拽回）。接管回执的速度恒为 0，只按时间衰减残余位移。
 *
 * 〔残余位移口径〕接管瞬间残余最大，之后按指数单调不增，落到 epsilon 内即判 [absorbed]
 * 并把残余记 0，不留残余速度；时间参数 ≤0 或非有限记 [invalid]，返零位移不算一次接管。
 */

/** 残余位移衰减时间常数：越大接管后余滑越久。 */
const val DEFAULT_INTERCEPT_TAU: Double = 0.12

/** 残余位移散尽阈值：绝对值落到该值以内即视为已吃完，收口不再微动。 */
const val DEFAULT_ABSORB_EPSILON: Double = 1e-9

/**
 * 一次接管回执。
 *
 * @property velocity 接管后的速度；恒为 0.0。
 * @property residual 残余位移（带符号）；[absorbed] 或 [invalid] 时为 0.0。
 * @property absorbed 残余位移已散尽时为真：惯性全部交还给手指。
 * @property invalid 时间参数 ≤0 或非有限时为真：本次接管不成立。
 */
data class InterceptResult(
    val velocity: Double,
    val residual: Double,
    val absorbed: Boolean,
    val invalid: Boolean,
)

/**
 * 接管瞬时算残余位移。
 *
 * @param v 接管前瞬间速度（带符号）；非有限按 0 处理。
 * @param t 接管后经过的秒数；≤0 或非有限记 [InterceptResult.invalid]。
 */
fun intercept(v: Double, t: Double): InterceptResult {
    val invalid = !t.isFinite() || t <= 0.0
    if (invalid) {
        return InterceptResult(velocity = 0.0, residual = 0.0, absorbed = false, invalid = true)
    }

    val safeV = if (!v.isFinite()) 0.0 else v
    // r(t) = v·τ·e^(−t/τ)：t=0 取到接管前全部余滑量，t 增大单调衰减趋于 0。
    val residualRaw = safeV * DEFAULT_INTERCEPT_TAU * Math.exp(-t / DEFAULT_INTERCEPT_TAU)
    val absorbed = abs(residualRaw) <= DEFAULT_ABSORB_EPSILON
    val residual = if (absorbed) 0.0 else residualRaw
    return InterceptResult(
        velocity = 0.0,
        residual = residual,
        absorbed = absorbed,
        invalid = false,
    )
}
