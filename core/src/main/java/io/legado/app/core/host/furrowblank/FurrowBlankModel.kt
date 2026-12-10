package io.legado.app.core.host.furrowblank

/**
 * 六种兜底口径：把异常入参翻译成确定对象，禁止 null、禁止抛异常。
 *
 * 六种案例：空磨盘、零齿深、负磨盘直径、参数全 NaN、极巨（超上限）、极微（低于下限）。
 * 每个案例都回落到一组安全默认值，下游拿到的 outcome 字段全部非空、数值有限。
 */

/** 兜底案例枚举：0 为正常，1–6 对应六种异常入参。 */
enum class BlankCase(val code: Int, val label: String) {
    /** 正常入参，无需兜底。 */
    NORMAL(0, "正常"),

    /** 空磨盘：直径缺失（null）。 */
    BLANK_DISK(1, "空磨盘"),

    /** 零齿深：齿深为 0。 */
    ZERO_DEPTH(2, "零齿深"),

    /** 负磨盘直径：直径为负。 */
    NEG_DIAMETER(3, "负磨盘直径"),

    /** 参数全 NaN：三项非空入参均为非有限值。 */
    ALL_NAN(4, "参数全 NaN"),

    /** 极巨：任一参数超出上限。 */
    OVERSIZE(5, "极巨超上限"),

    /** 极微：任一参数低于下限（非负、非零的偏小值）。 */
    UNDERSIZE(6, "极微低于下限");

    companion object {
        /** 按码取案例；未匹配返回 null。 */
        fun byCode(code: Int): BlankCase? = entries.firstOrNull { it.code == code }

        /** 六种异常案例（不含正常），供兜底清单逐项遍历。 */
        fun fallbackCases(): List<BlankCase> = entries.filter { it != NORMAL }
    }

    /** 是否为需要回落的异常案例；正常案例返回 false。 */
    fun isFallback(): Boolean = this != NORMAL
}

/** 被兜底的输入字段：直径、齿深、转速。 */
enum class BlankField(val label: String) {
    DIAMETER("磨盘直径"),
    DEPTH("磨齿深度"),
    RPM("转速")
}

/** 兜底默认值：取值与 form 包常用规格一致，保证回落结果可参与后续估算。 */
object BlankDefaults {
    /** 兜底磨盘直径（cm）：取中小盘常用规格。 */
    const val DIAMETER_CM = 60.0

    /** 兜底齿深（mm）：取常用齿深中段。 */
    const val DEPTH_MM = 2.0

    /** 兜底转速（转/分）：取人力石磨常用转速。 */
    const val RPM = 24.0
}

/** 与形制口径一致的上下限，供兜底判定极巨/极微时引用。 */
object BlankBounds {
    const val DIAMETER_MIN_CM = 10.0
    const val DIAMETER_MAX_CM = 500.0
    const val DEPTH_MIN_MM = 0.5
    const val DEPTH_MAX_MM = 30.0
    const val RPM_MIN = 1.0
    const val RPM_MAX = 300.0
}

/**
 * 案例规则注记：描述每类案例的识别条件与回落字段。
 *
 * @param case 案例标识。
 * @param detection 识别条件文字说明。
 * @param fallbackField 该案例主要回落的字段。
 */
data class BlankRule(
    val case: BlankCase,
    val detection: String,
    val fallbackField: BlankField
)

/** 六类案例的规则清单：与 Host 判定顺序一致，供注记与测试对照。 */
object BlankRuleBook {

    /** 规则清单，顺序即 Host 识别优先级。 */
    fun rules(): List<BlankRule> = listOf(
        BlankRule(BlankCase.BLANK_DISK, "磨盘直径为 null", BlankField.DIAMETER),
        BlankRule(BlankCase.ZERO_DEPTH, "齿深等于 0", BlankField.DEPTH),
        BlankRule(BlankCase.NEG_DIAMETER, "磨盘直径为负", BlankField.DIAMETER),
        BlankRule(BlankCase.ALL_NAN, "入参为 NaN 或无穷大", BlankField.RPM),
        BlankRule(BlankCase.OVERSIZE, "任一参数超出上限", BlankField.DIAMETER),
        BlankRule(BlankCase.UNDERSIZE, "任一参数低于下限", BlankField.DIAMETER)
    )

    /** 按案例取规则；未登记返回 null。 */
    fun ruleOf(case: BlankCase): BlankRule? =
        rules().firstOrNull { it.case == case }
}

/** 单字段状态：缺失、非有限、非正、越界、正常。 */
enum class FieldState(val label: String) {
    MISSING("缺失"),
    NON_FINITE("非有限"),
    NON_POSITIVE("非正"),
    OUT_OF_RANGE("越界"),
    NORMAL("正常")
}

/** 字段区间口径：把三项参数的上下限集中到一处，Host 判定与注记共用。 */
object BlankFieldBounds {

    /** 取字段下限；字段未登记返回 null。 */
    fun minOf(field: BlankField): Double? = when (field) {
        BlankField.DIAMETER -> BlankBounds.DIAMETER_MIN_CM
        BlankField.DEPTH -> BlankBounds.DEPTH_MIN_MM
        BlankField.RPM -> BlankBounds.RPM_MIN
    }

    /** 取字段上限；字段未登记返回 null。 */
    fun maxOf(field: BlankField): Double? = when (field) {
        BlankField.DIAMETER -> BlankBounds.DIAMETER_MAX_CM
        BlankField.DEPTH -> BlankBounds.DEPTH_MAX_MM
        BlankField.RPM -> BlankBounds.RPM_MAX
    }
}

/** 兜底入参：三项均允许为 null；null 与 NaN 由 Host 分别识别。 */
data class BlankSpec(
    val diameterCm: Double?,
    val toothDepthMm: Double?,
    val rpm: Double?
)

/** 单字段状态报告：字段标识、原始值、判定状态与回落值。 */
data class FieldReport(
    val field: BlankField,
    val raw: Double?,
    val state: FieldState,
    val fallback: Double
)

/** 入参是否三项全缺失；用于识别最极端的空输入。 */
fun BlankSpec.isAllMissing(): Boolean =
    diameterCm == null && toothDepthMm == null && rpm == null

/** 非空入参个数：0–3，供 Host 判断缺失程度。 */
fun BlankSpec.nonNullCount(): Int =
    listOfNotNull(diameterCm, toothDepthMm, rpm).size

/**
 * 兜底结果：案例标识 + 回落后的安全数值 + 是否为正常入参 + 被回落的字段清单。
 *
 * 字段全部非空：数值在回落时替换为默认值，resolved 仅表示原始入参是否合法。
 */
data class BlankOutcome(
    val case: BlankCase,
    val diameterCm: Double,
    val toothDepthMm: Double,
    val rpm: Double,
    val resolved: Boolean,
    val message: String,
    val fallbackFields: List<BlankField>
)
