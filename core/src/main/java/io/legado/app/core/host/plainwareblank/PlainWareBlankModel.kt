package io.legado.app.core.host.plainwareblank

/**
 * 空器形兜底模型（blank 包）。
 * 六种边界输入各落一个确定分支标签；输出对象字段全有定值，禁 null、禁抛异常。
 */

/** 有效样本：参数齐全且在量测区间内。 */
const val CASE_VALID = "valid"

/** 空器形：无参入口，连默认录入值都没给。 */
const val CASE_EMPTY = "empty"

/** 零口径：口径为 0，腹身无法展开。 */
const val CASE_ZERO_MOUTH = "zero_mouth"

/** 负耳数：耳数为负，现实器形不存在。 */
const val CASE_NEG_EARS = "neg_ears"

/** 参数全 NaN：高度与口径都是非数值，浮点脏数据。 */
const val CASE_ALL_NAN = "all_nan"

/** 极巨：器高超上限，残件不计入正式排序。 */
const val CASE_HUGE = "huge"

/** 极微：器高低于下限，量测不可靠。 */
const val CASE_TINY = "tiny"

/** 兜底器高（毫米）：坏分支回退到一个标准小件尺寸，保证几何字段可算。 */
const val FALLBACK_HEIGHT_MM = 100.0

/** 兜底口径（毫米）。 */
const val FALLBACK_MOUTH_MM = 80.0

/** 兜底耳数。 */
const val FALLBACK_EARS = 2

/** 极巨上限（毫米）：与 form 包同口径，便于跨包对照。 */
const val BLANK_MAX_HEIGHT_MM = 10000.0

/** 极微下限（毫米）。 */
const val BLANK_MIN_HEIGHT_MM = 1.0e-3

/**
 * 兜底结果。
 *
 * @param heightMm 归一化后器高；坏分支回退兜底值。
 * @param mouthMm 归一化后口径。
 * @param earCount 归一化后耳数。
 * @param volumeMm3 兜底/推算容积。
 * @param centerGravityMm 兜底/推算重心高度。
 * @param loadMarginKg 兜底承重余量。
 * @param caseTag 分支标签，见 CASE_* 常量。
 * @param note 分支说明。
 */
data class PlainWareBlankModel(
    val heightMm: Double,
    val mouthMm: Double,
    val earCount: Int,
    val volumeMm3: Double,
    val centerGravityMm: Double,
    val loadMarginKg: Double,
    val caseTag: String,
    val note: String,
) {

    val isValid: Boolean
        get() = caseTag == CASE_VALID

    companion object {

        /** 全空兜底对象：无参入口直接返回它的副本。 */
        val EMPTY = PlainWareBlankModel(
            heightMm = FALLBACK_HEIGHT_MM,
            mouthMm = FALLBACK_MOUTH_MM,
            earCount = FALLBACK_EARS,
            volumeMm3 = 0.0,
            centerGravityMm = 0.0,
            loadMarginKg = 0.0,
            caseTag = CASE_EMPTY,
            note = "空器形兜底",
        )
    }
}

/** 六种兜底分支加有效分支的全量标签集合；新增分支必须同步这里。 */
val BLANK_ALL_CASES: List<String> = listOf(
    CASE_VALID,
    CASE_EMPTY,
    CASE_ZERO_MOUTH,
    CASE_NEG_EARS,
    CASE_ALL_NAN,
    CASE_HUGE,
    CASE_TINY,
)

/** 分支标签到人话说明；报表与排查时直接查表，不在多处复述口径。 */
fun describeCase(tag: String): String = when (tag) {
    CASE_VALID -> "有效器物"
    CASE_EMPTY -> "空器形"
    CASE_ZERO_MOUTH -> "零口径"
    CASE_NEG_EARS -> "负耳数"
    CASE_ALL_NAN -> "参数全 NaN"
    CASE_HUGE -> "极巨"
    CASE_TINY -> "极微"
    else -> "未知分支"
}
