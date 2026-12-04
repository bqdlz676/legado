package io.legado.app.core.text.layout.spring

import kotlin.math.abs
import kotlin.math.sqrt

/**
 * 弹簧参数：刚度 [stiffness]、阻尼 [damping]、质量 [mass]。
 *
 * 〔为什么需要本件〕上层动效（翻页、卡片弹出、浮层收合、地形隆起）统一走弹簧而非线性插值；
 * 弹簧是欠阻尼回弹、临界阻尼直落还是过阻尼慢拖，全由这三个参数的比值决定，故先把参数合法性、
 * 回落默认值与三档阻尼判定收成纯数据，积分层只消费解析后的有效参数。
 *
 * 〔合法性口径〕任一参数 ≤ 0（或非有限值）即判 [valid] 为 false；非法不抛异常，
 * 积分时回落 [DEFAULT_STIFFNESS] / [DEFAULT_DAMPING] / [DEFAULT_MASS]，保证坏参数下链路仍能跑。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机、无可变全局；同一实例两次取属性必得同一结果。
 * 不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 */
data class SpringSpec(
    val stiffness: Double,
    val damping: Double,
    val mass: Double,
) {

    /** 参数是否全部合法（>0 且有限）；false 时积分取回落默认值。 */
    val valid: Boolean
        get() = stiffness.isFinite() && damping.isFinite() && mass.isFinite() &&
            stiffness > 0.0 && damping > 0.0 && mass > 0.0

    /** 有效刚度：非法回落默认刚度。 */
    val k: Double get() = if (valid) stiffness else DEFAULT_STIFFNESS

    /** 有效阻尼：非法回落默认阻尼。 */
    val c: Double get() = if (valid) damping else DEFAULT_DAMPING

    /** 有效质量：非法回落默认质量。 */
    val m: Double get() = if (valid) mass else DEFAULT_MASS

    /** 临界阻尼系数 c_crit = 2·√(k·m)；阻尼比以此为分母。 */
    val criticalDamping: Double get() = 2.0 * sqrt(k * m)

    /** 阻尼比 ζ = c / c_crit：<1 欠阻尼（回弹），=1 临界（直落不抖），>1 过阻尼（慢拖）。 */
    val dampingRatio: Double get() = c / criticalDamping

    /** 过阻尼：ζ 高于临界带（超出容差）。 */
    val isOverdamped: Boolean get() = dampingRatio > 1.0 + RATIO_TOL

    /** 临界阻尼：ζ 落在临界带内（含容差），动效直落目标不回弹。 */
    val isCritical: Boolean get() = abs(dampingRatio - 1.0) <= RATIO_TOL

    /** 欠阻尼：ζ 低于临界带（低于容差），动效越过目标后回弹。 */
    val isUnderdamped: Boolean get() = dampingRatio < 1.0 - RATIO_TOL

    companion object {
        /** 回落默认刚度：保证默认弹簧有足够拉力在有限帧内收敛。 */
        const val DEFAULT_STIFFNESS: Double = 180.0

        /** 回落默认阻尼：略低于临界阻尼，留一点轻微回弹，避免直落太硬。 */
        const val DEFAULT_DAMPING: Double = 26.0

        /** 回落默认质量：归一质量 1，上层只调刚度与阻尼即可。 */
        const val DEFAULT_MASS: Double = 1.0

        /** 三档判定容差：ζ 与 1 的差值在此带内都算临界，避免浮点边界来回跳档。 */
        const val RATIO_TOL: Double = 1e-3

        /** 默认弹簧：参数全部合法，供上层缺省取用。 */
        fun default(): SpringSpec = SpringSpec(DEFAULT_STIFFNESS, DEFAULT_DAMPING, DEFAULT_MASS)
    }
}
