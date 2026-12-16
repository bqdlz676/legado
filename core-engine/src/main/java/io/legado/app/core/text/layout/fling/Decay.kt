package io.legado.app.core.text.layout.fling

/**
 * 惯性衰减闭式解：由初速度一次性算出总滑行距离，不逐帧累加。
 *
 * 〔为什么不用逐帧累加〕逐帧把「速度 × dt」叠成位移，浮点误差随帧数累积，帧率低的设备
 * 帧数少、每步速度折损少，同一初速度会滑得更远；闭式解只认初速度与衰减保留比，
 * 与 dt 序列无关，高帧率、低帧率落同一终点。
 *
 * 〔衰减模型〕速度按连续指数衰减 v(t) = v0 · f^t，f 为每秒速度保留比；总位移
 * d = ∫₀^∞ v(t) dt = v0 / ln(1/f)。f 越趋近 0 阻尼越强、距离越短；f 趋近 1 衰减趋零、
 * 距离发散，故 f ≥ 1 不可用，回落默认保留比并标 [DecayResult.clamped]。
 *
 * 〔方向口径〕距离符号与初速度一致：正向甩出得正距离，反向甩出得负距离；0 速记 [still]。
 */

/** 合法保留比兜底值：friction 越界（≤0 或 >1）时回落到此值，保证阻尼有限、距离可算。 */
const val DEFAULT_FRICTION: Double = 0.85

/**
 * 一次衰减估算回执。
 *
 * @property distance 总滑行距离（与初速度同量纲、同方向）；[still] 时为 0.0。
 * @property friction 实际生效的保留比；越界回落 [DEFAULT_FRICTION] 时 [clamped] 为真。
 * @property clamped 保留比越出 (0,1] 被钳制时为真。
 * @property still 初速度为 0（或非有限）、本就没有惯性时为真。
 */
data class DecayResult(
    val distance: Double,
    val friction: Double,
    val clamped: Boolean,
    val still: Boolean,
)

/**
 * 闭式解求总滑行距离。
 *
 * @param v0 初速度（带符号，正负定方向）；0 或非有限记 [DecayResult.still]。
 * @param friction 每秒速度保留比，合法区间 (0,1)；≤0 或 ≥1 钳到 [DEFAULT_FRICTION] 并标 clamped。
 */
fun distance(v0: Double, friction: Double): DecayResult {
    // f=1.0 时 ln(1/f)=0、时间常数发散，同属不可用边界（KDoc 口径 f≥1 回落默认值）。
    val frictionClamped = !friction.isFinite() || friction <= 0.0 || friction >= 1.0
    val safeFriction = if (frictionClamped) DEFAULT_FRICTION else friction

    if (!v0.isFinite() || v0 == 0.0) {
        return DecayResult(distance = 0.0, friction = safeFriction, clamped = frictionClamped, still = true)
    }

    // τ = 1 / ln(1/f)：指数衰减的时间常数；τ 恒正，乘回带符号初速度，方向不丢。
    val tau = 1.0 / Math.log(1.0 / safeFriction)
    return DecayResult(
        distance = v0 * tau,
        friction = safeFriction,
        clamped = frictionClamped,
        still = false,
    )
}
