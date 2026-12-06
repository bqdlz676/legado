package io.legado.app.core.motion.spring

import kotlin.math.sqrt

/**
 * 弹簧物理规格：刚度 [stiffness]、阻尼 [damping]、质量 [mass]，不可变纯数据。
 *
 * 〔为什么需要本件〕东方美学回弹（清墨落定、涟漪荡开、坠石沉底、绢帛微颤）都由弹簧三参数的
 * 比值决定手感：欠阻尼带轻微过冲回弹，临界阻尼直落无晃，过阻尼慢拖沉坠。本件把参数合法性与
 * 阻尼三态判定收成纯数值，积分层只消费解析后的有效规格，不再各自重算阻尼比。
 *
 * 〔分工边界〕本件只做参数容器与三态判定；不积分、不持帧循环、不读时钟。既有对照：
 * `core/text/layout/spring/SpringSpec` 服务排版分页布局；`core/host/springmotion` 的 SpringSpec
 * 是宿主状态机契约；本件属 `core/motion` 物理与预算层，面向动效纯数值解算。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机、无可变全局；同一实例两次取属性必得同一结果。
 * 不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`。
 *
 * @property stiffness 弹簧刚度 k（≥0，>0 方合法），越大回位越快。
 * @property damping 阻尼系数 c（≥0），越大越抑制回弹。
 * @property mass 质量 m（>0），越大惯性越沉。
 */
data class SpringSpec(
    val stiffness: Double,
    val damping: Double,
    val mass: Double,
) {

    /** 阻尼三态 + 非法态：欠阻尼 / 临界阻尼 / 过阻尼 / 参数非法。 */
    enum class DampingState {
        /** 欠阻尼 ζ<1：带过冲回弹，涟漪、绢颤取此态。 */
        UNDERDAMPED,

        /** 临界阻尼 |ζ-1|≤[CRITICAL_EPSILON]：最快直落、无过冲。 */
        CRITICAL,

        /** 过阻尼 ζ>1：慢拖沉坠、无回弹，坠石取此态。 */
        OVERDAMPED,

        /** 参数非法（非有限 / 非正）：不判阻尼态，积分回落默认规格。 */
        INVALID,
    }

    /** 参数是否全部合法：k>0、c≥0、m>0 且全部有限；false 时积分取 [SpringSpec.DEFAULT]。 */
    val valid: Boolean
        get() = stiffness.isFinite() && damping.isFinite() && mass.isFinite() &&
            stiffness > 0.0 && damping >= 0.0 && mass > 0.0

    /** 阻尼比 ζ = c / (2·√(k·m))；非法参数收敛为 [Double.NaN]，由 [state] 判 INVALID。 */
    val dampingRatio: Double
        get() = if (!valid) Double.NaN else damping / (2.0 * sqrt(stiffness * mass))

    /** 三态判定：先查合法性，再按阻尼比与临界窗口归类。 */
    val state: DampingState
        get() {
            if (!valid) return DampingState.INVALID
            val z = dampingRatio
            return when {
                z < 1.0 - CRITICAL_EPSILON -> DampingState.UNDERDAMPED
                z > 1.0 + CRITICAL_EPSILON -> DampingState.OVERDAMPED
                else -> DampingState.CRITICAL
            }
        }

    companion object {
        /** 临界阻尼判定窗口：ζ 落在 [1-ε, 1+ε] 内视为临界。 */
        const val CRITICAL_EPSILON: Double = 1e-3

        /** 兜底默认规格：近临界手感，非法参数时积分层回落至此。 */
        val DEFAULT: SpringSpec = SpringSpec(180.0, 22.0, 1.0)
    }
}
