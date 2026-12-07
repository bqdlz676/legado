package io.legado.app.core.host.sealengravestep

/**
 * 刻印分阶模型：按刻深把一次落刀归入五道工序之一，只承载规格、分阶结论与事件。
 * 适用条件：篆刻工艺注记；纯 JVM，不依赖平台时钟、随机数与 IO。
 * 口径立场：分阶只看刻深与硬度合规性，不反推成品好坏。
 */

/** 刻深下限（毫米）：未入石为零深，不作负深处理。 */
const val STEP_DEPTH_MIN_MM = 0.0

/** 刻深上限（毫米）：超过此线已穿石背，归报废口径，不在五阶之内。 */
const val STEP_DEPTH_MAX_MM = 4.0

/** 第一边界：磨石与上稿之间，单位毫米。 */
const val STEP_BOUND_1 = 0.30

/** 第二边界：上稿与冲切之间，单位毫米。 */
const val STEP_BOUND_2 = 0.80

/** 第三边界：冲切与修边之间，单位毫米。 */
const val STEP_BOUND_3 = 1.50

/** 第四边界：修边与钤印之间，单位毫米。 */
const val STEP_BOUND_4 = 2.20

/** 石料硬度分级下限：软石一档。 */
const val STEP_HARDNESS_MIN = 1

/** 石料硬度分级上限：坚石五档。 */
const val STEP_HARDNESS_MAX = 5

/** 边界比对容差：浮点刻深与边界相等时用它判定是否压界，避免尾数误差误判。 */
const val STEP_EPSILON = 1e-9

/**
 * 五道工序阶次。
 * index 即工序先后顺序，0 为最粗的磨石，4 为最后的钤印。
 */
enum class CarveStage(val label: String, val index: Int) {
    GRIND("磨石", 0),
    DRAFT("上稿", 1),
    PUNCH("冲切", 2),
    TRIM("修边", 3),
    IMPRESS("钤印", 4)
}

/**
 * 分阶错误码：越界一律返回码，不抛异常。
 * 为什么把硬度单列：硬度只影响落刀难度注记，不参与刻深分阶，故与深度错误分开。
 */
enum class StepErrorCode {
    DEPTH_NAN,
    DEPTH_NEGATIVE,
    DEPTH_OVERSIZE,
    HARDNESS_INVALID
}

/** 输入规格：刻深（毫米）与石料硬度档（1 软至 5 坚）。 */
data class StepSpec(
    val depthMm: Double,
    val hardness: Int
)

/** 工序区间注记：下界、上界与工序名；边界归属由宿主规则写死。 */
data class StepBand(
    val stage: CarveStage,
    val lowerMm: Double,
    val upperMm: Double,
    val label: String
)

/** 分阶结论：落阶工序、序次、是否正压边界、所在区间与刻深原值。 */
data class StepAssignment(
    val stage: CarveStage,
    val stageIndex: Int,
    val boundaryHit: Boolean,
    val depthMm: Double,
    val band: StepBand
)

/** 结果密封：落阶带结论，拒绝带错误码与说明；两态字段都不允许 null 逃逸。 */
sealed class StepResult {

    /** 落阶态：刻深与硬度均合规，工序可直接排入流程。 */
    data class Assigned(val assignment: StepAssignment) : StepResult()

    /** 拒绝态：code 供机器分流，message 供人工排障。 */
    data class Rejected(val code: StepErrorCode, val message: String) : StepResult()
}

/** 事件流注记：供宿主侧回溯本次分阶的生命周期。 */
sealed class StepEvent {

    /** 规格被送入宿主。 */
    data class SpecSet(val spec: StepSpec) : StepEvent()

    /** 分阶请求发出；与 SpecSet 分开记，区分重复判定与首次判定。 */
    object AssignRequested : StepEvent()

    /** 分阶结果对外发出；result 为密封态，消费方按密封分支解包。 */
    data class ResultEmitted(val result: StepResult) : StepEvent()
}
