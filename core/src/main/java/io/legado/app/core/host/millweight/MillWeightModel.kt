package io.legado.app.core.host.millweight

/**
 * 地块双权重排序模型：按面积（亩）与单产（斤/亩）两套权重合成评分，
 * 输出 TopK 名次与面积、单产两路贡献分解，供农事优先耕作次序注记。
 */

/** 排序错误码：0 为入参可参与排序；非 0 表示该地块失实，须剔除出榜。 */
object MillWeightError {

    /** 地块入参合法，已参与评分。 */
    const val OK = 0

    /** 地块标识为空，无法在榜单上落名。 */
    const val ERR_ID_EMPTY = 1

    /** 面积非有限值。 */
    const val ERR_AREA_NAN = 2

    /** 面积为负，地块不可小于零亩。 */
    const val ERR_AREA_NEG = 3

    /** 单产非有限值。 */
    const val ERR_YIELD_NAN = 4

    /** 单产为负，亩产不可为负。 */
    const val ERR_YIELD_NEG = 5
}

/** 两套可切权重方案：面积优先偏广度，单产优先偏产出效率。 */
enum class MillWeightScheme(
    val schemeKey: String,
    val areaWeight: Double,
    val yieldWeight: Double,
    val note: String
) {

    /** 面积优先：七成看地块大小，三成看单产，适合先拣大片地翻耕。 */
    AREA_FIRST("area_first", 0.7, 0.3, "面积优先"),

    /** 单产优先：三成看面积，七成看单产，适合先拣高产地块照料。 */
    YIELD_FIRST("yield_first", 0.3, 0.7, "单产优先");

    /** 权重和归一校验：两套预设均已配平，此处留作自检入口。 */
    fun weightSum(): Double = areaWeight + yieldWeight
}

/** 地块记录：标识 id、面积 areaMu（亩）、单产 yieldPerMu（斤/亩）。 */
data class MillWeightPlot(
    val id: String,
    val areaMu: Double,
    val yieldPerMu: Double
)

/**
 * 单地块评分结果：两路贡献 areaContrib / yieldContrib 与合成总分 totalScore；
 * 占比 areaSharePct / yieldSharePct 为该地块内部两路贡献的百分比分解。
 * errorCode 非 0 时评分为兜底零值，不进榜单。
 */
data class MillWeightScore(
    val plotId: String,
    val areaMu: Double,
    val yieldPerMu: Double,
    val areaContrib: Double,
    val yieldContrib: Double,
    val totalScore: Double,
    val areaSharePct: Double,
    val yieldSharePct: Double,
    val errorCode: Int
) {

    /** 是否可入榜。 */
    fun isOk(): Boolean = errorCode == MillWeightError.OK
}

/** 榜单：已排序的评分切片、所用方案、截取的 TopK 与参评总数。 */
data class MillWeightRanking(
    val scores: List<MillWeightScore>,
    val schemeKey: String,
    val topK: Int,
    val scored: Int,
    val rejected: Int
)

/** 一批榜单记录的汇总口径。 */
data class MillWeightSummary(
    val valid: Int,
    val rejected: Int,
    val totalScore: Double,
    val totalAreaContrib: Double,
    val totalYieldContrib: Double,
    val topPlotId: String?
)

/** 评分档位阈值：归一后总分落在三档，供清单着色与注记分组。 */
object MillWeightBand {

    /** 高分档下限：总分 ≥ 此值列为优先耕作。 */
    const val HIGH = 0.6

    /** 中分档下限：总分 ≥ 此值列为次序照料。 */
    const val MID = 0.3

    /** 高分档注记。 */
    const val LABEL_HIGH = "优先"

    /** 中分档注记。 */
    const val LABEL_MID = "次序"

    /** 低分档注记。 */
    const val LABEL_LOW = "缓耕"
}

/** 失实条目留痕：地块标识与被剔除的错误码，便于返修清单逐项核对。 */
data class MillWeightRejectedNote(
    val plotId: String,
    val errorCode: Int
)
