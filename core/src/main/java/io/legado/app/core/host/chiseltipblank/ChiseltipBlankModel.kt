package io.legado.app.core.host.chiseltipblank

/**
 * 六种兜底包（chiseltipblank）数据模型。
 *
 * 口径：空砖面、零厚度、负纹样密度、参数全 NaN、极巨（超上限）、
 * 极微（低于下限）六种输入各返回确定对象；禁止 null、禁止抛异常。
 * 兜底对象把非法量归一到安全边界，再给保守可 salvage 量与说明。
 */

// 量值边界（cm / 比例）：超出上限记极巨，低于下限记极微。
const val BLANK_MAX_WIDTH_CM = 500.0
const val BLANK_MAX_HEIGHT_CM = 500.0
const val BLANK_MAX_THICKNESS_CM = 50.0
const val BLANK_MAX_DENSITY = 1.0
const val BLANK_MIN_WIDTH_CM = 0.5
const val BLANK_MIN_HEIGHT_CM = 0.5
const val BLANK_MIN_THICKNESS_CM = 0.5
const val BLANK_MIN_DENSITY = 0.0

// 字段名常量：审计表按名字定位违例字段，避免散落字符串写错。
const val BLANK_FIELD_WIDTH = "widthCm"
const val BLANK_FIELD_HEIGHT = "heightCm"
const val BLANK_FIELD_THICKNESS = "thicknessCm"
const val BLANK_FIELD_DENSITY = "density"

/** 兜底类别：六种异常 + 正常。code 落库与日志稳定引用。 */
enum class ChiseltipBlankKind(val code: Int, val label: String) {
    /** 空砖面：宽或高为 0。 */
    EMPTY_SURFACE(1, "空砖面"),

    /** 零厚度：坯厚为 0。 */
    ZERO_THICKNESS(2, "零厚度"),

    /** 负纹样密度：密度小于 0。 */
    NEGATIVE_DENSITY(3, "负纹样密度"),

    /** 参数全 NaN：任一参数为非数值。 */
    ALL_NAN(4, "参数全 NaN"),

    /** 极巨：任一参数超上限。 */
    OVERSIZE(5, "极巨超限"),

    /** 极微：任一参数低于下限（非空非零）。 */
    UNDERSIZE(6, "极微不足"),

    /** 正常输入。 */
    VALID(0, "正常")
}

/** 原始输入：砖面宽/高、坯厚、纹样密度，可能带各类非法值。 */
data class ChiseltipBlankInput(
    val widthCm: Double,
    val heightCm: Double,
    val thicknessCm: Double,
    val density: Double
)

/**
 * 字段级审计：命中类别、违例字段名清单、被压到边界的字段名清单。
 * 用于兜底界面逐字段说明"哪个量被改成了多少"，而不是只给一句总提示。
 */
data class ChiseltipBlankAudit(
    val kind: ChiseltipBlankKind,
    val violatedFields: List<String>,
    val clampedFields: List<String>
)

/**
 * 兜底结果：类别、归一后的安全输入、保守可 salvage 量（cm³）、说明与字段审计。
 * 字段全部非空：归一对象与审计也是确定值，不允许出现 null 引用。
 */
data class ChiseltipBlankFallback(
    val kind: ChiseltipBlankKind,
    val normalized: ChiseltipBlankInput,
    val salvageVolumeCm3: Double,
    val note: String,
    val audit: ChiseltipBlankAudit
)

/**
 * 状态密封体：
 * Ready 为正常输入；Degraded 为命中某类兜底并已归一。
 * 本包不设 Failed——任何输入都有确定兜底结果，不存在崩溃分支。
 */
sealed class ChiseltipBlankState {

    /** 正常态。 */
    data class Ready(val fallback: ChiseltipBlankFallback) : ChiseltipBlankState()

    /** 兜底态：类别与归一结果随状态返回。 */
    data class Degraded(val fallback: ChiseltipBlankFallback) : ChiseltipBlankState()
}

/** 事件：解析输入 / 复位。 */
sealed class ChiseltipBlankEvent {

    /** 解析一条输入并走兜底判定。 */
    data class Resolve(val input: ChiseltipBlankInput) : ChiseltipBlankEvent()

    /** 清空最近结果。 */
    data object Reset : ChiseltipBlankEvent()
}
