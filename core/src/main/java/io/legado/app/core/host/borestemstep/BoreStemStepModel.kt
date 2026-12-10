package io.legado.app.core.host.borestemstep

/**
 * 通膛分阶模型：把气道内径实测值归入四档，并映射到五道工序节点。
 * 仅做雕刻与气路工艺注记，不涉及任何使用说明。
 */

/** 气道内径合法区间（mm）：低于下限视为未成形，高于上限视为测量异常。 */
const val STEP_DIAMETER_MIN_MM = 0.5
const val STEP_DIAMETER_MAX_MM = 10.0

/** 四档边界（mm）：2.0 / 3.0 / 4.0 为相邻档分界。 */
const val TIER_BOUNDARY_1 = 2.0
const val TIER_BOUNDARY_2 = 3.0
const val TIER_BOUNDARY_3 = 4.0

/**
 * 档级归属口径写死：边界值归高阶（闭下界）。
 * 理由：质检按“达到该档下限即算该档”判定，临界件不被低估；
 * 若归低阶，处于 2.0 的半通膛件会被错记为粗坯，返修口径失真。
 */
const val BOUNDARY_ATTR_HIGH = true

/** 五道工序代码：选料 → 开钵 → 通柄 → 装嘴 → 打磨。 */
const val STAGE_SELECT = 1
const val STAGE_OPEN_BOWL = 2
const val STAGE_BORE_STEM = 3
const val STAGE_MOUNT_MOUTH = 4
const val STAGE_POLISH = 5

/** 各档标准工时注记（分钟）：仅作批次排程对照，不代表实际加工承诺。 */
const val TIER_LABOR_SELECT_MIN = 20.0
const val TIER_LABOR_BORE_MIN = 45.0
const val TIER_LABOR_MOUNT_MIN = 30.0
const val TIER_LABOR_POLISH_MIN = 25.0

/** 档级数据：内径区间、对应工序节点、工序注记、标准工时。 */
data class StepTier(
    val tier: Int,
    val label: String,
    val lowerMm: Double,
    val upperMm: Double,
    val stageCode: Int,
    val stageLabel: String,
    val laborMin: Double,
    val note: String,
)

/** 晋级建议：当前档、下一工序、距下一档下限的缺口（mm）。 */
data class StepAdvice(
    val currentTier: Int,
    val nextStageCode: Int,
    val nextStageLabel: String,
    val gapToNextMm: Double,
    val note: String,
)

/** 分阶输入：气道内径实测值（mm）。 */
data class StepInput(val airwayDiameterMm: Double)

/** 分阶结果：ok 表示落入合法区间；errorCode 0 成功，非零拒收。 */
data class StepResult(
    val ok: Boolean,
    val errorCode: Int,
    val tier: Int,
    val tierLabel: String,
    val stageCode: Int,
    val stageLabel: String,
    val diameterMm: Double,
    val advice: StepAdvice?,
    val message: String,
)

const val STEP_CODE_OK = 0
const val STEP_CODE_NON_FINITE = 1
const val STEP_CODE_BELOW_MIN = 2
const val STEP_CODE_ABOVE_MAX = 3

/** 错误码说明表：码 → 文案，结果与统计统一引用。 */
val STEP_CODE_MESSAGES: Map<Int, String> = mapOf(
    STEP_CODE_OK to "落档成立",
    STEP_CODE_NON_FINITE to "内径含非有限值",
    STEP_CODE_BELOW_MIN to "内径低于成形下限",
    STEP_CODE_ABOVE_MAX to "内径高于测量上限",
)

/** 四档常量表：区间左闭右开，上界档（IV）右闭到合法上限。 */
val TIERS: List<StepTier> = listOf(
    StepTier(1, "粗坯膛", 0.0, TIER_BOUNDARY_1, STAGE_SELECT, "选料", TIER_LABOR_SELECT_MIN, "膛孔初成，待通柄"),
    StepTier(2, "半通膛", TIER_BOUNDARY_1, TIER_BOUNDARY_2, STAGE_BORE_STEM, "通柄", TIER_LABOR_BORE_MIN, "柄膛贯通，待装嘴"),
    StepTier(3, "细修膛", TIER_BOUNDARY_2, TIER_BOUNDARY_3, STAGE_MOUNT_MOUTH, "装嘴", TIER_LABOR_MOUNT_MIN, "膛壁修匀，待打磨"),
    StepTier(4, "完工膛", TIER_BOUNDARY_3, STEP_DIAMETER_MAX_MM, STAGE_POLISH, "打磨", TIER_LABOR_POLISH_MIN, "气道达标，收尾磨光"),
)

/** 工序名称表：代码 → 工序名，供结果与统计统一引用。 */
val STAGE_LABELS: Map<Int, String> = mapOf(
    STAGE_SELECT to "选料",
    STAGE_OPEN_BOWL to "开钵",
    STAGE_BORE_STEM to "通柄",
    STAGE_MOUNT_MOUTH to "装嘴",
    STAGE_POLISH to "打磨",
)

/** 档级晋级路径：当前档 → 下一工序代码；末档下一工序记为 0（无后续）。 */
val TIER_NEXT_STAGE: Map<Int, Int> = mapOf(
    1 to STAGE_BORE_STEM,
    2 to STAGE_MOUNT_MOUTH,
    3 to STAGE_POLISH,
    4 to 0,
)

/** 工序先后顺序：选料→开钵→通柄→装嘴→打磨，供流程校验对照。 */
val STAGE_ORDER: List<Int> = listOf(
    STAGE_SELECT,
    STAGE_OPEN_BOWL,
    STAGE_BORE_STEM,
    STAGE_MOUNT_MOUTH,
    STAGE_POLISH,
)

/** 档级工时注记表：档 → 标准工时（分钟），仅作排程对照，不代表加工承诺。 */
val TIER_LABOR_NOTES: Map<Int, Double> = mapOf(
    1 to TIER_LABOR_SELECT_MIN,
    2 to TIER_LABOR_BORE_MIN,
    3 to TIER_LABOR_MOUNT_MIN,
    4 to TIER_LABOR_POLISH_MIN,
)

/**
 * 距档级上边界的余量：upper − 内径；末档余量记到测量上限。
 * 适用条件：内径已落档；余量为正表示膛壁仍有修磨空间，为零表示贴上边界。
 */
fun upperMarginMm(tier: StepTier, diameterMm: Double): Double {
    return (tier.upperMm - diameterMm).coerceAtLeast(0.0)
}
