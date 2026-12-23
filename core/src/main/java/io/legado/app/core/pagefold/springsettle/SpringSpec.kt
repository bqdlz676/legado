package io.legado.app.core.pagefold.springsettle

import kotlin.math.sqrt

/**
 * 书页折叠弹簧规格：刚度 k、阻尼 c、质量 m，派生固有频率、临界阻尼系数与阻尼比。
 *
 * @property stiffness 刚度 k（>0 方合法），越大回位越快
 * @property damping 阻尼 c（≥0），越大越抑制回弹
 * @property mass 质量 m（>0），越大惯性越沉
 *
 * 〔为什么需要本件〕折面回弹是否过冲、沉坠多快，由三参数比值决定；合法性与派生量收口
 * 在本件，衰减与判停层只消费有效规格，不各自重算阻尼比。
 *
 * 〔分工边界〕本件只做参数容器与派生量；不积分、不持帧循环、不读时钟。
 * 与 core.motion.spring.SpringSpec、core.pageflip.settle.SettleDamping 同概念不同 FQN，
 * 互不引用。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同实例两次取属性必得同一结果。
 */
data class SpringSpec(
    val stiffness: Double,
    val damping: Double,
    val mass: Double,
) {

    /** 阻尼态：欠阻尼带回弹 / 临界直落 / 过阻尼慢沉 / 非法参数。 */
    enum class State {
        UNDERDAMPED,
        CRITICAL,
        OVERDAMPED,
        INVALID,
    }

    /** 参数是否成立：k>0、m>0、c≥0 且全部有限。 */
    val valid: Boolean
        get() = stiffness.isFinite() && damping.isFinite() && mass.isFinite() &&
            stiffness > 0.0 && damping >= 0.0 && mass > 0.0

    /** 固有角频率 ωn = √(k/m)；非法参数为 NaN。 */
    val naturalFreq: Double
        get() = if (!valid) Double.NaN else sqrt(stiffness / mass)

    /** 临界阻尼系数 c_crit = 2√(km)；临界阻尼即 c = c_crit。 */
    val criticalDamping: Double
        get() = if (!valid) Double.NaN else 2.0 * sqrt(stiffness * mass)

    /** 阻尼比 ζ = c / c_crit；非法参数为 NaN，负阻尼已在 valid 阶段拦回。 */
    val dampingRatio: Double
        get() = if (!valid) Double.NaN else damping / criticalDamping

    /** 阻尼态：先查合法性，再按 ζ 与临界窗口归类。 */
    val state: State
        get() {
            if (!valid) return State.INVALID
            val z = dampingRatio
            return when {
                z < 1.0 - CRITICAL_EPS -> State.UNDERDAMPED
                z > 1.0 + CRITICAL_EPS -> State.OVERDAMPED
                else -> State.CRITICAL
            }
        }

    companion object {
        /** 临界判定窗口：ζ 落在 1±ε 内视为临界阻尼；ε 取机器精度量级，避免把数值噪声判成欠/过阻尼。 */
        const val CRITICAL_EPS: Double = 1e-9
    }
}
