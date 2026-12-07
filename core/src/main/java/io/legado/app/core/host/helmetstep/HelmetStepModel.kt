package io.legado.app.core.host.helmetstep

/**
 * helmetstep 包的数据契约：防护五阶的阶位、边界、落阶结果与统计板。
 * 口径只做武备注记统计，不涉任何现实用途；阶边界与等值归属在 Host 内写死。
 */

/** 入参越界时返回的错误码；按口径约定不抛异常，由 Host 转成确定的失败对象。 */
enum class HelmetStepErrorCode {
    /** 评分为 NaN：NaN 不参与区间比较，先挡在最外层。 */
    E_NAN_SCORE,

    /** 评分越界：小于 0 或大于 1，超出五阶覆盖的记记区间。 */
    E_RANGE
}

/** 防护五阶：皮/札/鱼鳞/山文/锁子；下界含、上界不含，唯锁子上界 1.0 闭入。 */
enum class HelmetStepTier(
    /** 阶位中文名，仅作记记展示。 */
    val label: String,

    /** 阶下界（含）。 */
    val lower: Double,

    /** 阶上界（不含，锁子除外）。 */
    val upper: Double,

    /** 阶序编号，零起，便于排序与中位数落阶。 */
    val index: Int
) {
    /** 皮阶：[0.00, 0.20)。 */
    HIDE("皮", 0.0, 0.20, 0),

    /** 札阶：[0.20, 0.40)；0.20 等值归此阶。 */
    LAMELLAR("札", 0.20, 0.40, 1),

    /** 鱼鳞阶：[0.40, 0.60)；0.40 等值归此阶。 */
    SCALE("鱼鳞", 0.40, 0.60, 2),

    /** 山文阶：[0.60, 0.80)；0.60 等值归此阶。 */
    MOUNTAIN("山文", 0.60, 0.80, 3),

    /** 锁子阶：[0.80, 1.00]；0.80 与 1.00 等值均归此阶。 */
    CHAIN("锁子", 0.80, 1.00, 4)
}

/** 落阶结果：挂阶位、原始评分、阶边界与边界命中标记；纯数据，无副作用。 */
data class HelmetStepOutcome(
    /** 落定阶位。 */
    val tier: HelmetStepTier,

    /** 阶位中文名，由枚举带出，避免上层再做编号到文案的映射。 */
    val label: String,

    /** 原始评分，保留入参原值便于留痕。 */
    val score: Double,

    /** 是否压在阶下界（或锁子上界 1.0）；用于等值归属的事后核对。 */
    val onBoundary: Boolean,

    /** 距本阶上界的余量；锁子阶上界闭入，余量可为零。 */
    val gapToUpper: Double,

    /** 距下一阶下界的距离；最高阶为负一表示无下一阶。 */
    val gapToNext: Double,

    /** 是否为首阶皮阶；首阶再无前阶，便于上层做边界展示。 */
    val isBottom: Boolean,

    /** 是否为尾阶锁子阶；尾阶再无后阶，便于上层做边界展示。 */
    val isTop: Boolean
)

/** 阶界切点：一个下界切点与其等值归属的高阶；与 Host 阈值表一一对应。 */
data class StepCutPoint(
    /** 切点评分（含）。 */
    val at: Double,

    /** 该切点归入的高阶。 */
    val target: HelmetStepTier
)

/** 失败结果：携带错误码与原始评分快照。 */
data class HelmetStepFailure(
    val code: HelmetStepErrorCode,
    val score: Double
)

/** 统一返回闭包：成功挂落阶结果，失败挂错误码；上层用 sealed 分支判定，不判 null。 */
sealed interface HelmetStepResult {
    data class Ok(val outcome: HelmetStepOutcome) : HelmetStepResult
    data class Fail(val failure: HelmetStepFailure) : HelmetStepResult
}

/** 批次统计板：汇总落阶分布、阶序中位数、边界命中数、首尾覆盖阶与失败码分布。 */
data class HelmetStepStatsBoard(
    val total: Int,
    val okCount: Int,
    val failCount: Int,
    val distribution: Map<HelmetStepTier, Int>,
    val medianTier: HelmetStepTier?,
    val boundaryHits: Int,
    /** 覆盖到的最低阶；无成功项为 null。 */
    val weakest: HelmetStepTier?,
    /** 覆盖到的最高阶；无成功项为 null。 */
    val strongest: HelmetStepTier?,
    /** 首尾覆盖阶的编号跨度；无成功项为负一哨兵。 */
    val coverageSpan: Int,
    val failByCode: Map<HelmetStepErrorCode, Int>
)
