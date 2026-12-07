package io.legado.app.core.host.barfitstep

/**
 * 穿条分阶注记（barfitstep）。
 * 口径：按条距把一件笼作坯件判入五道工序——削条 / 钻孔 / 穿条 / 装圈 / 装配件，
 * 只做工艺分阶，不碰竹编、竹刻、斗笠、草编、竹筷诸包。
 */

/** 校验通过，已落阶。 */
const val STEP_OK = 0

/** 条距为 NaN：无法参与区间比较。 */
const val STEP_ERR_NAN = 1

/** 条距为负：中距方向不成立。 */
const val STEP_ERR_NEG = 2

/** 条距为零：相邻条重合，不构成条距。 */
const val STEP_ERR_ZERO = 3

/** 条距超出可行区间。 */
const val STEP_ERR_RANGE = 4

/** 条距下限（毫米），与形制包口径一致。 */
const val STEP_SPACING_MIN = 1.0

/** 条距上限（毫米）。 */
const val STEP_SPACING_MAX = 60.0

/** 分阶边界（毫米）：四条边界把可行区间切成五档。 */
const val BOUNDARY_ACCESSORY_RING = 4.0
const val BOUNDARY_RING_THREAD = 7.0
const val BOUNDARY_THREAD_DRILL = 12.0
const val BOUNDARY_DRILL_CUT = 20.0

/**
 * 工序阶位。
 * @param code 阶位序号，0 最粗（削条）到 4 最细（装配件）
 * @param label 工序名
 * @param description 该工序在本档条距下做什么
 * @param lower 区间下界（含）
 * @param upper 区间上界（不含）；最粗一档上界取可行上限
 */
enum class BarfitstepStage(
    val code: Int,
    val label: String,
    val description: String,
    val lower: Double,
    val upper: Double
) {
    /** 削条：条距最疏，先把坯条修直修匀。 */
    CUT(0, "削条", "修整坯条直度与粗细，为后续穿装打底", BOUNDARY_DRILL_CUT, STEP_SPACING_MAX),

    /** 钻孔：条距偏疏，需在圈上预钻孔位。 */
    DRILL(1, "钻孔", "按条距在上下圈钻孔定位", BOUNDARY_THREAD_DRILL, BOUNDARY_DRILL_CUT),

    /** 穿条：条距中等，竖条逐根穿入圈位。 */
    THREAD(2, "穿条", "竖条对齐圈位逐根穿入并校平", BOUNDARY_RING_THREAD, BOUNDARY_THREAD_DRILL),

    /** 装圈：条距偏密，先拢条再合圈。 */
    RING(3, "装圈", "收拢竖条后套入上下圈并扎牢", BOUNDARY_ACCESSORY_RING, BOUNDARY_RING_THREAD),

    /** 装配件：条距最密，笼面成型后再装配件。 */
    ACCESSORY(4, "装配件", "密条笼面定型后加装门扣、饰件等配件", STEP_SPACING_MIN, BOUNDARY_ACCESSORY_RING);

    companion object {
        /** 按阶位序号取阶；越界返回 null 由宿主兜底。 */
        fun of(code: Int): BarfitstepStage? = entries.firstOrNull { it.code == code }
    }
}

/** 工序档总数：五道工序，与枚举阶位一一对应。 */
const val STAGE_COUNT = 5

/** 粗加工档上界阶位：削条、钻孔属粗档。 */
const val COARSE_STAGE_MAX = 1

/** 细加工档下界阶位：装圈、装配件属细档。 */
const val FINE_STAGE_MIN = 3

/** 分阶入参：当前待判坯件的条距（毫米）。 */
data class BarfitstepStepInput(
    val spacing: Double
)

/**
 * 分阶结果。
 * 非法入参返回确定对象：[valid] 为 false、[stageCode] 为 -1，不返回 null、不抛异常。
 */
data class BarfitstepStepResult(
    val valid: Boolean,
    val errorCode: Int,
    val stageCode: Int,
    val stageLabel: String,
    /** 是否恰好落在某条边界值上，便于工序排程复核临界件。 */
    val boundaryHit: Boolean,
    /** 落阶或驳回理由，写清边界归属。 */
    val reason: String,
    val spacing: Double
)

/**
 * 分阶表注记：把五档工序与四条边界收成一张表，供排程整体浏览。
 */
data class BarfitstepStageTable(
    val stages: List<BarfitstepStage>,
    val boundaries: List<Double>
)

/**
 * 单件分阶细目：在结果之上补前后邻档与本档区间，便于看工序流转位置。
 */
data class BarfitstepStepDetail(
    val base: BarfitstepStepResult,
    /** 上一道（更粗）工序名；已在最粗档记 null。 */
    val previousStageLabel: String?,
    /** 下一道（更细）工序名；已在最细档记 null。 */
    val nextStageLabel: String?,
    /** 本档区间下界（含）。 */
    val spanLower: Double,
    /** 本档区间上界（不含）。 */
    val spanUpper: Double
)

/**
 * 相邻工序过渡注记：粗档与细档在哪条边界上衔接。
 * 排程时按过渡件盯上下道交接，避免工序空档。
 */
data class BarfitstepTransition(
    val fromCode: Int,
    val fromLabel: String,
    val toCode: Int,
    val toLabel: String,
    val boundary: Double
)

/**
 * 一批判阶的简报计数，便于落台账而不必展开全部明细。
 */
data class BarfitstepBatchReport(
    val total: Int,
    val validCount: Int,
    val invalidCount: Int,
    val coarseCount: Int,
    val fineCount: Int,
    val boundaryHitCount: Int
)
