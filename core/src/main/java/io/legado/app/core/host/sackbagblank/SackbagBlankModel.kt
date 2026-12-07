package io.legado.app.core.host.sackbagblank

/**
 * 空态兜底模型。
 * 口径：空场院、零厚度、负风量、全 NaN、极巨、极微六种退化输入，
 * 各自返回确定对象；全程不允许 null、不允许抛异常。
 */

/** 退化场景枚举：code 用于落库与测试断言，label 为可读说明。 */
enum class BlankScenario(val code: String, val label: String) {
    /** 空场院：面积为 0，没有可摊场地。 */
    EMPTY_YARD("empty_yard", "空场院"),

    /** 零厚度：铺层厚度为 0，没有谷物上摊。 */
    ZERO_THICK("zero_thick", "零厚度"),

    /** 负风量：风速为负，风向口径非法，按无风兜底。 */
    NEG_WIND("neg_wind", "负风量"),

    /** 全 NaN：五个参数全部非数值，无法比较，整体走兜底。 */
    ALL_NAN("all_nan", "参数全NaN"),

    /** 极巨：任一参数超过量级上限，截断到安全上限。 */
    HUGE("huge", "极巨"),

    /** 极微：任一参数为正但低于量级下限，按 0 归并。 */
    TINY("tiny", "极微"),

    /** 正常：不属于以上任何退化场景。 */
    NORMAL("normal", "正常")
}

/** 兜底输入：五个量覆盖摊晒与排序两条口径，任一缺失都可被场景识别。 */
data class BlankInput(
    val areaM2: Double,
    val thicknessMm: Double,
    val windMs: Double,
    val purityPct: Double,
    val lossRatePct: Double
)

/** 兜底输出：场景、截断后的安全值、回退码与说明；所有字段非空。 */
data class BlankOutcome(
    val scenario: BlankScenario,
    val areaM2: Double,
    val thicknessMm: Double,
    val windMs: Double,
    val purityPct: Double,
    val lossRatePct: Double,
    val fallbackCode: Int,
    val message: String
)

/** 场景计数汇总：各场景条数与全批总数，空批记全零。 */
data class BlankTally(
    val total: Int,
    val counts: Map<BlankScenario, Int>
)

/** 字段安全区间：字段名、下限、上限，Host 截断与界面标注共用同一口径。 */
data class SafeRange(
    val field: String,
    val min: Double,
    val max: Double
)

/** 报表行：场景标签、计数与占比，固定一列一场景，缺场景补零。 */
data class BlankReportRow(
    val scenario: BlankScenario,
    val label: String,
    val count: Int,
    val ratio: Double
)

/** 回退码常量：与 Host 映射一一对应，测试与日志按码对账，不写裸数字。 */
object FallbackCode {
    const val EMPTY_YARD = 1
    const val ZERO_THICK = 2
    const val NEG_WIND = 3
    const val ALL_NAN = 4
    const val HUGE = 5
    const val TINY = 6
    const val NORMAL = 0
}
