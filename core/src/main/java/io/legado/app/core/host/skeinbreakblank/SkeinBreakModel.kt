package io.legado.app.core.host.skeinbreakblank

/**
 * 六种兜底场景枚举。
 *
 * 每一种对应一类不合法或退化的缫丝入参；Host 对每种场景都必须返回确定
 * 对象，禁止 null、禁止抛异常。枚举 code 固定，便于日志按场景归集。
 */
enum class SkeinBreakCase(val code: String) {
    /** 空丝车：投入茧数为 0，整批无茧可缫。 */
    EMPTY_REEL("空丝车"),

    /** 零茧层率：茧层率为 0，茧层不可缫。 */
    ZERO_SHELL_RATE("零茧层率"),

    /** 负茧数：枚数录入为负，属非法计数。 */
    NEGATIVE_COCOON("负茧数"),

    /** 参数全 NaN：四个入参均为非数值。 */
    ALL_NAN("参数全 NaN"),

    /** 极巨：任一参数超过工程上限。 */
    OVERSIZED("极巨"),

    /** 极微：任一参数低于工程下限。 */
    TINY("极微");

    companion object {
        /** 按 code 反查枚举，查不到回退 ALL_NAN；不抛异常。 */
        fun fromCode(code: String): SkeinBreakCase =
            values().firstOrNull { it.code == code } ?: ALL_NAN
    }
}

/**
 * 兜底入参模型：字段口径与丝车形制包一致，但本包只做退化归一，不做工艺推算。
 *
 * @param count 茧数，枚。
 * @param shellRate 茧层率，比例 0.0–1.0。
 * @param circumference 丝车周长，米每圈。
 * @param targetLength 目标缫丝长，米。
 */
data class SkeinBreakModel(
    val count: Int,
    val shellRate: Double,
    val circumference: Double,
    val targetLength: Double
) {

    companion object {
        /** 单批茧数上限，极巨场景收口到此值。 */
        const val COUNT_MAX = 1_000_000

        /** 茧层率合法上下界。 */
        const val RATE_MIN = 0.0
        const val RATE_MAX = 1.0

        /** 丝车周长合法上下界（米）。 */
        const val CIRCUMFERENCE_MIN = 0.1
        const val CIRCUMFERENCE_MAX = 100.0

        /** 目标长上限（米）。 */
        const val TARGET_MAX = 1_000_000.0

        /** 非数值回退用的默认茧层率，取常见春茧水平 0.32。 */
        const val DEFAULT_RATE = 0.32

        /** 非数值回退用的默认丝车周长，取普通小丝车 1.2 米。 */
        const val DEFAULT_CIRCUMFERENCE = 1.2

        /** 字段名清单，与兜底审计清单一一对应。 */
        const val FIELD_COUNT = "count"
        const val FIELD_RATE = "shellRate"
        const val FIELD_CIRCUMFERENCE = "circumference"
        const val FIELD_TARGET = "targetLength"

        /** 合法默认模型：空车、默认比例、默认周长、零目标。 */
        fun default(): SkeinBreakModel =
            SkeinBreakModel(0, DEFAULT_RATE, DEFAULT_CIRCUMFERENCE, 0.0)
    }

    /** 是否四个浮点字段全为非数值；整批 NaN 场景据此识别。 */
    fun allNonFinite(): Boolean =
        shellRate.isNaN() || shellRate.isInfinite() ||
            circumference.isNaN() || circumference.isInfinite() ||
            targetLength.isNaN() || targetLength.isInfinite()

    /** 计数是否为负。 */
    fun countNegative(): Boolean = count < 0

    /** 计数是否超过上限。 */
    fun countOversized(): Boolean = count > COUNT_MAX

    /** 比例是否越出 [0.0, 1.0] 或为非数值。 */
    fun rateBroken(): Boolean =
        shellRate.isNaN() || shellRate.isInfinite() ||
            shellRate < RATE_MIN || shellRate > RATE_MAX

    /** 周长是否越出工程上下界或为非数值。 */
    fun circumferenceBroken(): Boolean =
        circumference.isNaN() || circumference.isInfinite() ||
            circumference < CIRCUMFERENCE_MIN || circumference > CIRCUMFERENCE_MAX

    /** 目标长是否为负、非数值或超上限。 */
    fun targetBroken(): Boolean =
        targetLength.isNaN() || targetLength.isInfinite() ||
            targetLength < 0.0 || targetLength > TARGET_MAX

    /** 是否存在任一越界字段；供上层决定是否进入兜底流程。 */
    fun anyBroken(): Boolean =
        countNegative() || countOversized() || rateBroken() ||
            circumferenceBroken() || targetBroken()

    /** 原始入参注记文案，供日志对照兜底前后取值。 */
    fun describe(): String =
        "茧 $count · 层率 $shellRate · 周长 $circumference · 目标 $targetLength"
}
