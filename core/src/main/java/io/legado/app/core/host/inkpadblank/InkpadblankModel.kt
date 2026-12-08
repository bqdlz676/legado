package io.legado.app.core.host.inkpadblank

/**
 * 空态兜底模型：空笔锋、零含墨、负径、全 NaN、极巨、极微六类输入各归确定对象。
 * 结果字段全部给定标值，不出现 null、不抛异常；Host 只做归类与兜底填值。
 */

/** 空态输入：三项原始数值，允许零、负、NaN 与极端值，由 Host 识别归属。 */
data class InkpadBlankInput(
    val tipLengthMm: Double,
    val tipDiameterMm: Double,
    val inkCapacityMg: Double
)

/** 兜底结果：场景码、回落斜率、回落字数、回落衰减、是否降级、场景文案与说明。 */
data class InkpadBlankResult(
    val scenario: Int,
    val slope: Double,
    val writableChars: Int,
    val decay: Double,
    val degraded: Boolean,
    val scenarioLabel: String,
    val message: String
)

/** 场景码定标：集中常量便于测试等值断言，归类顺序在 Host 写死。 */
object InkpadBlankCode {
    /** 正常输入：不属六类空态。 */
    const val OK = 0

    /** 空笔锋：锋长为 0，笔毫未落纸。 */
    const val EMPTY_TIP = 1

    /** 零含墨：墨量为 0，笔锋干枯。 */
    const val ZERO_INK = 2

    /** 负径：锋径为负，量纲录入反向。 */
    const val NEG_DIAMETER = 3

    /** 全 NaN：三项都非有限，数据未取到。 */
    const val ALL_NAN = 4

    /** 极巨：任一指标超过极巨阈值，量纲疑似错录。 */
    const val EXTREME_HUGE = 5

    /** 极微：任一正指标低于极微阈值，近似空值。 */
    const val EXTREME_MICRO = 6
}

/** 极端阈值定标：极巨按 1e12、极微按 1e-12；口径只在本对象内出现。 */
object InkpadBlankRef {
    const val HUGE = 1e12
    const val MICRO = 1e-12
    /** 单字耗墨基准（mg/字）：总墨量除此值得可写字数。 */
    const val INK_PER_CHAR_MG = 0.15
}

/** 兜底定标值：六类空态统一回落这组零值，避免各构造器各写一套魔法数。 */
object InkpadBlankFallback {
    const val SLOPE = 0.0
    const val CHARS = 0
    const val DECAY = 0.0
    const val DEGRADED = true
}

/** 场景文案表：每个码对应一个固定标签，展示层直接取用，不现场拼串。 */
object InkpadBlankLabel {
    fun of(scenario: Int): String = when (scenario) {
        InkpadBlankCode.OK -> "正常"
        InkpadBlankCode.EMPTY_TIP -> "空笔锋"
        InkpadBlankCode.ZERO_INK -> "零含墨"
        InkpadBlankCode.NEG_DIAMETER -> "负锋径"
        InkpadBlankCode.ALL_NAN -> "全非有限"
        InkpadBlankCode.EXTREME_HUGE -> "极巨值"
        InkpadBlankCode.EXTREME_MICRO -> "极微值"
        else -> "未知场景"
    }

    /** 六类空态码序列：统计分桶与批量遍历都按这条固定序列走。 */
    fun degradedScenarios(): List<Int> = listOf(
        InkpadBlankCode.EMPTY_TIP,
        InkpadBlankCode.ZERO_INK,
        InkpadBlankCode.NEG_DIAMETER,
        InkpadBlankCode.ALL_NAN,
        InkpadBlankCode.EXTREME_HUGE,
        InkpadBlankCode.EXTREME_MICRO
    )
}
