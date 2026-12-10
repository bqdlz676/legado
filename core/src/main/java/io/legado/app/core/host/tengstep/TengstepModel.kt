package io.legado.app.core.host.tengstep

/**
 * 浓度采样输入：value 为归一化墨色浓度，约定区间 [0,1]，0 为最淡、1 为最浓。
 * 为什么独立成类：切阶 Host 只认浓度数值，不关心采样半径等其他形态量，职责收窄便于复用。
 */
data class ConcentrationSample(val value: Double)

/**
 * 校验错误码：越界与非有限值走错误码，不抛异常。
 * 适用条件：渲染层传入的浓度可能来自插值或传感器，必须先拦截 NaN 与无穷。
 */
enum class StepIssue(val description: String) {
    OK("浓度合法"),
    VALUE_NAN("浓度为 NaN"),
    VALUE_INFINITE("浓度无穷大"),
    OUT_OF_RANGE("浓度落在 [0,1] 之外")
}

/**
 * 墨色五阶：焦 / 浓 / 重 / 淡 / 清，由浓到淡排列。
 * lowerBound 为闭区间下界；upperBound 为开区间上界（焦阶上界封顶 1）。
 * 边界等值归属在 Host 层写死，枚举只承载名称与边界常量，避免判定逻辑散落多处。
 */
enum class InkTier(val label: String, val lowerBound: Double, val upperBound: Double) {
    JIAO("焦", 0.8, 1.0),
    NONG("浓", 0.6, 0.8),
    ZHONG("重", 0.4, 0.6),
    DAN("淡", 0.2, 0.4),
    QING("清", 0.0, 0.2);

    /** 比较两阶浓淡：本阶更浓返回 true，同阶或更淡返回 false。 */
    fun isDarkerThan(other: InkTier): Boolean = ordinal < other.ordinal

    /** 阶距：两阶在五阶序列上相隔几步，同阶为 0，供渲染层估算墨色过渡跨度。 */
    fun distanceTo(other: InkTier): Int = kotlin.math.abs(ordinal - other.ordinal)

    companion object {
        /** 按中文名反查阶，查不到返回 null；空态提示与配置回显共用此入口。 */
        fun byLabel(label: String): InkTier? = values().firstOrNull { it.label == label }

        /** 由浓到淡的固定序列，Stats 按此顺序出分布，避免枚举顺序被改动后报表错位。 */
        fun ordered(): List<InkTier> = values().toList()
    }
}

/** 切阶边界常量：四条边界值写死在此处，Host 判定与 Stats 统计共用同一组数字。 */
object StepBounds {
    const val MIN = 0.0
    const val MAX = 1.0
    val BOUNDARIES = listOf(0.2, 0.4, 0.6, 0.8)
    const val EPSILON = 1e-9
}

/** Model 层校验器：纯函数，同一浓度永远得到同一错误码，保证落阶可复现。 */
object StepValidator {

    /**
     * 校验浓度值。
     * 为什么 NaN 先判：NaN 的区间比较恒为 false，先判区间会把 NaN 误当成合法淡色放行。
     */
    fun validate(sample: ConcentrationSample): StepIssue {
        return when {
            sample.value.isNaN() -> StepIssue.VALUE_NAN
            sample.value.isInfinite() -> StepIssue.VALUE_INFINITE
            sample.value < StepBounds.MIN || sample.value > StepBounds.MAX -> StepIssue.OUT_OF_RANGE
            else -> StepIssue.OK
        }
    }

    /** 错误码说明直取枚举描述，日志与空态提示共用同一份口径。 */
    fun describe(issue: StepIssue): String = issue.description

    /** 是否贴在某条边界上：用于统计临界样本占比，判定容差取 EPSILON。 */
    fun isOnBoundary(value: Double): Boolean {
        return StepBounds.BOUNDARIES.any { kotlin.math.abs(it - value) <= StepBounds.EPSILON }
    }
}
