package io.legado.app.core.text.layout.spring2

import kotlin.math.sqrt

/**
 * 弹簧阻尼三态。
 *
 * 〔档义〕UNDERDAMPED 欠阻尼：能量有余，越过终点后来回振荡衰减；
 * CRITICAL 临界阻尼：最快回到终点且不振荡；OVERDAMPED 过阻尼：阻尼吸干多余能量，回程慢而单调。
 */
enum class SpringRegime {
    UNDERDAMPED,
    CRITICAL,
    OVERDAMPED,
}

/**
 * 弹簧参数与合法性裁决（不可变）。
 *
 * 物理口径：二阶系统 m·x'' + c·x' + k·x = 0；自然角频率 ω₀ = √(k/m)。
 * 本层只裁决参数并给出 ω₀，解析求解归采样层，稳定裁决归 Settle 层。
 *
 * 临界阻尼为什么取 ζ = 1.0：阻尼比达到临界阻尼系数 c_c = 2√(k·m) 时，
 * 系统恰好不在平衡位置附近振荡；ζ < 1 仍有余能来回振荡（欠阻尼），
 * ζ > 1 阻尼把额外能量吸干、回程被拖慢（过阻尼），1.0 正是两条曲线的分界点。
 */
class Spring(
    stiffness: Double,
    dampingRatio: Double,
    mass: Double,
) {
    /** 刚度 k：≤0 无法提供回复力，判 invalid。 */
    val stiffness: Double

    /** 阻尼比 ζ：负值无物理意义，钳到 0.0 并标 clamped。 */
    val dampingRatio: Double

    /** 质量 m：≤0 会让 ω₀ 除零或取虚数，判 invalid。 */
    val mass: Double

    /** 参数不可用：刚度或质量非正，已回落默认参数。 */
    val invalid: Boolean

    /** 回落默认参数的留痕：与 invalid 同源，单独成标便于统计区分「参数兜底」与「阻尼钳制」。 */
    val assumed: Boolean

    /** 阻尼比负值被钳回 0.0 的留痕。 */
    val clamped: Boolean

    /** 由阻尼比裁决的振荡类型。 */
    val regime: SpringRegime

    /** 自然角频率 ω₀ = √(k/m)，求解层直接复用，避免重复开方。 */
    val omega0: Double

    init {
        val badParam = stiffness <= 0.0 || mass <= 0.0
        invalid = badParam
        assumed = badParam
        this.stiffness = if (badParam) DEFAULT_STIFFNESS else stiffness
        this.mass = if (badParam) DEFAULT_MASS else mass
        clamped = dampingRatio < 0.0
        this.dampingRatio = if (clamped) 0.0 else dampingRatio
        omega0 = sqrt(this.stiffness / this.mass)
        regime = when {
            this.dampingRatio < CRITICAL_RATIO - EPSILON -> SpringRegime.UNDERDAMPED
            this.dampingRatio > CRITICAL_RATIO + EPSILON -> SpringRegime.OVERDAMPED
            else -> SpringRegime.CRITICAL
        }
    }

    companion object {
        /** 默认刚度：翻页 / 面板弹出取中等偏紧手感，避免一弹就飘。 */
        const val DEFAULT_STIFFNESS: Double = 150.0

        /** 默认质量：归一尺度下取 1，调手感时先动刚度与阻尼比。 */
        const val DEFAULT_MASS: Double = 1.0

        /** 默认阻尼比：0.7 留有轻微回弹但不振荡过度。 */
        const val DEFAULT_DAMPING_RATIO: Double = 0.7

        /** 临界阻尼比的理论分界值。 */
        const val CRITICAL_RATIO: Double = 1.0

        /** 临界判定带宽：浮点抖动落在带宽内仍归临界，避免 0.999999999 被误判过阻尼。 */
        private const val EPSILON: Double = 1e-9
    }
}
