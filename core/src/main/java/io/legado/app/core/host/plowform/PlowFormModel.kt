package io.legado.app.core.host.plowform

/**
 * 犁具器形计算模型：口径为「器形—力程—产出量」，供农事与仓廪注记。
 * 本文件只承载入参、结果与错误码约定，不触碰任何平台类库；
 * 越界一律以错误码回执，绝不依赖抛异常来表达失败。
 */

/** 错误码表：0 为成算；非 0 按字段定位首项越界，便于上层逐字段注记回执。 */
object PlowFormError {

    /** 入参合法，结果三值可采用。 */
    const val OK = 0

    /** 刃长缺失或非有限值（NaN / 正负无穷）。 */
    const val ERR_LENGTH_NAN = 1

    /** 刃长非正（含 0 与负值），几何上不存在可握持的刃体。 */
    const val ERR_LENGTH_NON_POS = 2

    /** 刃长超出工艺上限 10000 毫米，属下料失实。 */
    const val ERR_LENGTH_OVER = 3

    /** 刃宽缺失或非有限值。 */
    const val ERR_WIDTH_NAN = 4

    /** 刃宽非正，切缝宽度不可为零或负。 */
    const val ERR_WIDTH_NON_POS = 5

    /** 刃宽超出工艺上限。 */
    const val ERR_WIDTH_OVER = 6

    /** 刃角缺失或非有限值。 */
    const val ERR_ANGLE_NAN = 7

    /** 刃角小于等于 0，楔角为零即薄片，不能成楔。 */
    const val ERR_ANGLE_NON_POS = 8

    /** 刃角大于 90 度，楔角超过直角后切向意义反转。 */
    const val ERR_ANGLE_OVER = 9
}

/** 工艺量程常量：集中写死，全仓只此一处可调，避免散落魔数。 */
object PlowFormRange {

    /** 毫米级尺寸下限：小于 1 毫米视为加工残件。 */
    const val MIN_MM = 1.0

    /** 毫米级尺寸上限：常规农具下料不超过十米当量。 */
    const val MAX_MM = 10000.0

    /** 刃角下限（度）：与非正校验配套，允许的最小楔角。 */
    const val MIN_ANGLE_DEG = 1.0

    /** 刃角上限（度）：直角为楔角工程边界。 */
    const val MAX_ANGLE_DEG = 90.0
}

/** 器形入参：刃长 lengthMm、刃宽 widthMm、刃角 edgeAngleDeg，单位毫米 / 度。 */
data class PlowFormInput(
    val lengthMm: Double,
    val widthMm: Double,
    val edgeAngleDeg: Double
)

/**
 * 成算结果：切入深度 depthMm、阻力系数 resistanceCoef、磨损率 wearRate。
 * errorCode 非 0 时三值为兜底零值，调用方必须先判错误码再读数；
 * errorMsg 为中文注记，可直接落入农事记录而无需二次翻译。
 */
data class PlowFormResult(
    val depthMm: Double,
    val resistanceCoef: Double,
    val wearRate: Double,
    val errorCode: Int,
    val errorMsg: String
) {

    /** 是否可采用：错误码为 0 才算成算成功。 */
    fun isOk(): Boolean = errorCode == PlowFormError.OK
}

/** 一批器形成算的汇总口径，供清单与注记页统一读数。 */
data class PlowFormSummary(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val avgDepthMm: Double,
    val maxResistance: Double,
    val totalWear: Double,
    val errorBreakdown: Map<Int, Int>
)

/** 磨损率分档阈值：低 / 中 / 高三档，供农具检修次序注记。 */
object PlowWearBand {

    /** 轻磨上限：低于此值刃况尚好。 */
    const val LIGHT = 0.3

    /** 重磨下限：高于此值须安排磨砺。 */
    const val HEAVY = 0.7

    /** 轻磨档注记。 */
    const val LABEL_LIGHT = "轻磨"

    /** 中磨档注记。 */
    const val LABEL_MID = "中磨"

    /** 重磨档注记。 */
    const val LABEL_HEAVY = "重磨"
}

/** 刃口锋利度评级：按刃角区间分锐 / 中 / 钝三档。 */
object PlowSharpness {

    /** 锐角上限：小于此值为锐刃。 */
    const val SHARP_DEG = 25.0

    /** 钝角下限：大于此值为钝刃。 */
    const val DULL_DEG = 55.0

    /** 锐刃注记。 */
    const val LABEL_SHARP = "锐"

    /** 中刃注记。 */
    const val LABEL_MID = "中"

    /** 钝刃注记。 */
    const val LABEL_DULL = "钝"
}

/** 单件农具的检修注记：档位与一句话说明，可直接落入农事台账。 */
data class PlowFormNote(
    val wearBand: String,
    val sharpness: String,
    val advice: String
)
