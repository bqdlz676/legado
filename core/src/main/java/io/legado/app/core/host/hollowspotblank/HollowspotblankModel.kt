package io.legado.app.core.host.hollowspotblank

/**
 * 六种兜底包的数据模型（hollowspotblank）。
 * 口径：空磨石、零厚度、负粒度、全 NaN、极巨、极微六类输入各返回确定对象，
 * 禁止 null、禁止抛异常；模型层只定义兜底档位、边界与安全默认值。
 */

// 兜底档 0：输入本身合法，未触发任何回落。
const val BLANK_NONE = 0

// 兜底档 1：空磨石——输入记录缺失或字段全空，按基准形制补位。
const val BLANK_EMPTY_STONE = 1

// 兜底档 2：零厚度——厚度为 0，无法形成磨面，抬到保底厚度。
const val BLANK_ZERO_THICKNESS = 2

// 兜底档 3：负磨料粒度——目数为负，取合法中值目数兜底。
const val BLANK_NEGATIVE_GRIT = 3

// 兜底档 4：参数全 NaN——四项均为非实数，全部回落到基准值。
const val BLANK_ALL_NAN = 4

// 兜底档 5：极巨——任一项超过上限，截断到上限值。
const val BLANK_HUGE = 5

// 兜底档 6：极微——任一项低于下限（含负尺寸），抬到下限值。
const val BLANK_TINY = 6

// 长度合法区间：与形制包同口径，兜底截断必须落在此区间内。
const val BLANK_LENGTH_MIN = 1.0
const val BLANK_LENGTH_MAX = 500.0

// 宽度合法区间：同长度口径。
const val BLANK_WIDTH_MIN = 1.0
const val BLANK_WIDTH_MAX = 500.0

// 厚度合法区间：零厚度与负厚度都抬到下限。
const val BLANK_THICK_MIN = 1.0
const val BLANK_THICK_MAX = 100.0

// 目数合法区间：负值与越界值按档位回落。
const val BLANK_GRIT_MIN = 40.0
const val BLANK_GRIT_MAX = 10000.0

// 基准磨石长度（毫米）：空记录补位用的常规条石尺寸。
const val BLANK_DEFAULT_LENGTH = 100.0

// 基准磨石宽度（毫米）：常规手持磨石的宽厚比约 2:1。
const val BLANK_DEFAULT_WIDTH = 50.0

// 基准磨石厚度（毫米）：零厚度兜底抬到此常规厚度。
const val BLANK_DEFAULT_THICK = 10.0

// 基准目数：负粒度与全 NaN 时回落到常用中细目数。
const val BLANK_DEFAULT_GRIT = 1000.0

/**
 * 六类兜底档枚举。
 * code 与上面的常量一一对应；label 供结果展示，recovery 说明回落方式。
 */
enum class BlankCase(val code: Int, val label: String) {
    // 未触发兜底：输入合法。
    NONE(BLANK_NONE, "正常"),
    // 空磨石：整对象缺失，按基准形制补位。
    EMPTY_STONE(BLANK_EMPTY_STONE, "空磨石"),
    // 零厚度：厚度抬到保底厚度。
    ZERO_THICKNESS(BLANK_ZERO_THICKNESS, "零厚度"),
    // 负粒度：目数取基准中值。
    NEGATIVE_GRIT(BLANK_NEGATIVE_GRIT, "负磨料粒度"),
    // 全 NaN：四项全部回落基准。
    ALL_NAN(BLANK_ALL_NAN, "参数全 NaN"),
    // 极巨：超上限项截断到上限。
    HUGE(BLANK_HUGE, "极巨输入"),
    // 极微：低于下限项抬到下限。
    TINY(BLANK_TINY, "极微输入")
}

/**
 * 兜底后的确定结果。
 * 四个数值字段一定是有限实数且落在合法区间；recovered 标记是否经过回落，
 * case 记录触发的档位，note 写明回退原因，便于追溯而不是掩盖问题。
 */
data class BlankSafeResult(
    val lengthMm: Double,
    val widthMm: Double,
    val thicknessMm: Double,
    val gritMesh: Double,
    val case: BlankCase,
    val recovered: Boolean,
    val note: String
)

/**
 * 一批兜底结果的计数快照。
 * counts 覆盖全部七档；total 为传入条数，recoveryRate 由 Stats 计算。
 */
data class BlankTally(
    val counts: Map<BlankCase, Int>,
    val total: Int
)

// 兜底来源标记：基准值补位，用于审计日志区分回落方式。
const val BLANK_SOURCE_BASELINE = "baseline"

// 兜底来源标记：边界截断，超上限或低于下限后落到合法边界。
const val BLANK_SOURCE_CLAMP = "clamp"

/**
 * 单条兜底审计记录。
 * case 为档位，source 为回落来源，determinate 标记字段是否全部合格。
 */
data class BlankAudit(
    val case: BlankCase,
    val source: String,
    val determinate: Boolean
)

/**
 * 兜底批次审计汇总。
 * 七档计数之外，记录确定性不合格条数；本包设计下该条数应为 0。
 */
data class BlankAuditSummary(
    val total: Int,
    val fallbackCount: Int,
    val indeterminateCount: Int,
    val distinctCaseCount: Int
)
