package io.legado.app.core.host.strawmatform

/**
 * 席面形制模块的数据模型与工艺常数（草编工艺注记，不接任何平台依赖）。
 *
 * 适用条件：输入为席宽、席长（厘米）与草茎径（毫米），输出需草茎总长、编辫行数与成席面积。
 * 所有越界情形都以错误码落在结果对象上，本模型不抛异常、不产生 null。
 */
object StrawmatFormConst {

    /** 席面单边上限（厘米）：超过此值视为极巨下料，不进入用料推算。 */
    const val MAX_SIDE_CM = 300.0

    /** 席面单边下限（厘米）：低于此值视为极微边角料。 */
    const val MIN_SIDE_CM = 1.0

    /** 草茎径上限（毫米）：过粗的茎秆不适宜三股细辫。 */
    const val MAX_STEM_MM = 20.0

    /** 草茎径下限（毫米）：过细的茎秆编不住辫形。 */
    const val MIN_STEM_MM = 0.2

    /**
     * 辫宽折算系数：三股辫平铺后，辫条约为茎径的 2.6 倍。
     * 为什么是 2.6：三股草茎贴邻并排，每股直径 d，股间留有绞合缝隙，
     * 平铺宽度并非整 3d，按工艺经验取 2.6d，偏保守以保证行数不被低估。
     */
    const val BRAID_WIDTH_FACTOR = 2.6

    /** 编辫股数：本地草席一律按三股辫计。 */
    const val STRANDS = 3

    /**
     * 绞合系数：辫内草茎呈螺旋走向，单股用料比直线长度长约 12%。
     * 适用条件：仅适用于三股平辫；若改绞辫或麻花辫，此系数需另估。
     */
    const val TWIST_FACTOR = 1.12

    /** 毫米换厘米的进率：1 mm = 0.1 cm，统一到厘米口径再算面积。 */
    const val CM_PER_MM = 0.1

    /** 错误码：入参非正（宽/长/径 ≤ 0）。 */
    const val CODE_NON_POSITIVE = 101

    /** 错误码：入参含 NaN。 */
    const val CODE_NAN = 102

    /** 错误码：超过工艺上限（极巨）。 */
    const val CODE_OVER_LIMIT = 103

    /** 错误码：低于工艺下限（极微）。 */
    const val CODE_BELOW_LIMIT = 104

    /** 错误码：派生宽度为零或负（除零保护兜底）。 */
    const val CODE_DERIVED_INVALID = 105

    /** 成功码。 */
    const val CODE_OK = 0
}

/** 席面形制入参：宽、长（厘米），草茎径（毫米）。 */
data class StrawmatFormInput(
    val widthCm: Double,
    val lengthCm: Double,
    val stemDiameterMm: Double
)

/**
 * 席面形制推算结果。
 *
 * @param code 错误码，0 表示成功；非零时各用料字段给确定性兜底值，不置 null。
 * @param areaCm2 成席面积（平方厘米）。
 * @param rowCount 编辫行数（席宽方向并排的辫条数，向上取整）。
 * @param stemPerRowCm 单行辫条所需草茎总长（厘米，已含股数与绞合系数）。
 * @param totalStemLengthCm 整席需草茎总长（厘米）。
 * @param valid 是否通过工艺校验。
 */
data class StrawmatFormResult(
    val code: Int,
    val message: String,
    val areaCm2: Double,
    val rowCount: Int,
    val stemPerRowCm: Double,
    val totalStemLengthCm: Double,
    val valid: Boolean
)

/** 席面等级：按成席面积分档，用于备料与陈列分组。 */
enum class FormGrade(val label: String) {
    SMALL("小席"),
    MEDIUM("中席"),
    LARGE("大席");

    companion object {
        /** 小席面积上限（平方厘米）。 */
        const val SMALL_MAX_AREA = 5000.0

        /** 中席面积上限（平方厘米）。 */
        const val MEDIUM_MAX_AREA = 15000.0

        /**
         * 按面积归档：不足小席上限记小席，不足中席上限记中席，其余记大席。
         * 为什么按面积分：长宽比例各异，单看边长会把窄长席误判成大席。
         */
        fun gradeOf(areaCm2: Double): FormGrade = when {
            areaCm2 <= SMALL_MAX_AREA -> SMALL
            areaCm2 <= MEDIUM_MAX_AREA -> MEDIUM
            else -> LARGE
        }
    }
}

/** 尺寸明细：原始入参加派生的茎径厘米值与长宽比。 */
data class FormDimension(
    val widthCm: Double,
    val lengthCm: Double,
    val stemDiameterMm: Double,
    val stemDiameterCm: Double,
    val aspectRatio: Double
)

/** 单条校验问题：code 对齐错误码，message 写明哪一项不达标。 */
data class FormIssue(val code: Int, val message: String)
