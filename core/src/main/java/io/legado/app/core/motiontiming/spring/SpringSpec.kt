package io.legado.app.core.motiontiming.spring

/**
 * 弹簧物理参数：刚度 / 阻尼 / 质量。
 * 纯数据载体，积分求解在 SpringSolver 内，参数规整在 SpringGuard 内。
 */
data class SpringSpec(
    /** 刚度 k：越大回弹越快，合法区间见 SpringGuard。 */
    val stiffness: Float,
    /** 阻尼 c：越大越不易震荡，合法区间见 SpringGuard。 */
    val damping: Float,
    /** 质量 m：影响固有频率，合法区间见 SpringGuard。 */
    val mass: Float,
)
