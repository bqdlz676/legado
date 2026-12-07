package io.legado.app.core.host.cagedoorblank

/**
 * 六种兜底注记（cagedoorblank）。
 * 口径：空笼体、零条距、负笼径、参数全 NaN、极巨、极微六类输入，
 * 各自返回确定对象；禁止 null、禁止抛异常，由宿主给一套可落算的安全默认值。
 */

/** 入参本身成立，无需兜底。 */
const val CASE_OK = 0

/** 空笼体：三件套全为零，相当于还没量出形制。 */
const val CASE_EMPTY_CAGE = 1

/** 零条距：相邻竖条重合。 */
const val CASE_ZERO_SPACING = 2

/** 负笼径：口径方向反了。 */
const val CASE_NEG_DIAMETER = 3

/** 参数全 NaN：三件套都不是数。 */
const val CASE_ALL_NAN = 4

/** 极巨：任一参数超上限。 */
const val CASE_HUGE = 5

/** 极微：任一参数低于下限（非负）。 */
const val CASE_TINY = 6

/** 笼径下限（毫米），与形制包口径一致。 */
const val BLANK_DIAMETER_MIN = 20.0

/** 笼径上限（毫米）。 */
const val BLANK_DIAMETER_MAX = 500.0

/** 笼高下限（毫米）。 */
const val BLANK_HEIGHT_MIN = 20.0

/** 笼高上限（毫米）。 */
const val BLANK_HEIGHT_MAX = 800.0

/** 条距下限（毫米）。 */
const val BLANK_SPACING_MIN = 1.0

/** 条距上限（毫米）。 */
const val BLANK_SPACING_MAX = 60.0

/** 安全默认笼径（毫米）：取常规中小笼口径。 */
const val SAFE_DIAMETER = 40.0

/** 安全默认笼高（毫米）。 */
const val SAFE_HEIGHT = 100.0

/** 安全默认条距（毫米）。 */
const val SAFE_SPACING = 10.0

/**
 * 兜底类别。
 * @param code 类别码
 * @param label 类别名
 * @param description 触发条件与处置思路
 */
enum class CagedoorblankCase(
    val code: Int,
    val label: String,
    val description: String
) {
    OK(CASE_OK, "成立", "参数在可行区间内，无需兜底"),
    EMPTY_CAGE(CASE_EMPTY_CAGE, "空笼体", "三件套全零，按安全默认形制占位"),
    ZERO_SPACING(CASE_ZERO_SPACING, "零条距", "条距为零，条距段回退安全默认"),
    NEG_DIAMETER(CASE_NEG_DIAMETER, "负笼径", "笼径为负，口径段取绝对值后再夹到区间"),
    ALL_NAN(CASE_ALL_NAN, "参数全 NaN", "三件套皆非数，整体回退安全默认"),
    HUGE(CASE_HUGE, "极巨", "参数超上限，向下夹到上限"),
    TINY(CASE_TINY, "极微", "参数低于下限，向上夹到下限");

    companion object {
        /** 按码取类别；未知码记 OK，保证非空。 */
        fun of(code: Int): CagedoorblankCase = entries.firstOrNull { it.code == code } ?: OK
    }
}

/**
 * 兜底结果。
 * 原始值原样保留便于追溯；[safeDiameter] 等为处置后可落算的值，永不为 null。
 */
data class CagedoorblankGuard(
    val caseCode: Int,
    val caseLabel: String,
    /** 是否经过兜底处置；成立件为 false。 */
    val recovered: Boolean,
    val message: String,
    val rawDiameter: Double,
    val rawHeight: Double,
    val rawSpacing: Double,
    val safeDiameter: Double,
    val safeHeight: Double,
    val safeSpacing: Double
)

/** 兜底类别总数：六类，与枚举一一对应。 */
const val CASE_COUNT = 6

/**
 * 安全口径注记：三件套可落算的安全值，单独成对象便于在包间传递。
 */
data class CagedoorblankSafeSpec(
    val diameter: Double,
    val height: Double,
    val spacing: Double
)

/**
 * 单类别计数注记：某类兜底出现多少次，供复盘输入质量。
 */
data class CagedoorblankCaseCount(
    val caseCode: Int,
    val caseLabel: String,
    val count: Int
)

/**
 * 一批兜底的简报计数：总数、成立数、兜底数与分类计数。
 */
data class CagedoorblankBatchReport(
    val total: Int,
    val okCount: Int,
    val recoveredCount: Int,
    val byCase: List<CagedoorblankCaseCount>
)

/**
 * 原始入参留痕：未处置的三件套连同命中类别一起记下，便于回溯是哪一类输入触发兜底。
 */
data class CagedoorblankRawNote(
    val diameter: Double,
    val height: Double,
    val spacing: Double,
    val caseCode: Int
)
