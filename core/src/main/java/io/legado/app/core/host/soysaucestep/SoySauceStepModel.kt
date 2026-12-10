package io.legado.app.core.host.soysaucestep

/** 发酵五阶段：制曲 → 糖化 → 酒化 → 酯化 → 陈酿；UNSPECIFIED 仅用于入参不成立时的占位。 */
enum class StepStage {
    MAKING_KOJI,
    SACCHARIFICATION,
    ALCOHOLIZATION,
    ESTERIFICATION,
    AGING,
    UNSPECIFIED
}

/** 糖度四档（Brix）：档序由低到高，供分层观察糖化推进程度。 */
enum class SugarTier {
    SUGAR_T1,
    SUGAR_T2,
    SUGAR_T3,
    SUGAR_T4
}

/** 酸度四档（g/100mL）：档序由低到高，高档对应酸败风险区间。 */
enum class AcidTier {
    ACID_T1,
    ACID_T2,
    ACID_T3,
    ACID_T4
}

/** 阶段演进趋势：ADVANCED 升阶，RETREATED 回退，HOLD 停留，UNKNOWN 入参不成立无法比较。 */
enum class StepTrend {
    ADVANCED,
    RETREATED,
    HOLD,
    UNKNOWN
}

/**
 * 待判定的发酵样本：糖度（Brix）与酸度（g/100mL）。
 * 为什么两项并列：糖度决定主阶推进，酸度是后阶达成度的校正信号，缺一不可判。
 */
data class StepSample(
    val sugarBrix: Double,
    val acidity: Double
)

/** 分阶判定错误码：非有限先拦，再分别拦糖度与酸度区间。 */
enum class StepErrorCode {
    OK,
    SUGAR_INVALID,
    ACID_INVALID,
    NON_FINITE
}

/**
 * 分阶判定结果：落阶、糖档、酸档、是否被酸度降级、是否恰踩边界、阶段序号、下一阶、中文名与错误码。
 * 为什么出错也返完整对象：调用方按 errorCode 分支，不需要 try/catch，字段永不为 null。
 * stageIndex 给阶梯位置，nextStage 给工艺下一步指向，stageLabel 供上层直接展示。
 */
data class StepDecision(
    val stage: StepStage,
    val sugarTier: SugarTier,
    val acidTier: AcidTier,
    val demotedByAcid: Boolean,
    val boundaryHit: Boolean,
    val stageIndex: Int,
    val nextStage: StepStage,
    val stageLabel: String,
    val errorCode: StepErrorCode,
    val message: String
)

/** 两样本阶段演进：前阶、当前阶、趋势、阶差与说明；入参不成立时趋势置 UNKNOWN。 */
data class StepTransition(
    val previous: StepStage,
    val current: StepStage,
    val trend: StepTrend,
    val stageGap: Int,
    val note: String
)

/** 分阶阶段对外状态四态 sealed：Ready 判定成功，Degraded 降级落阶，Empty 无样本，Failed 入参不成立。 */
sealed interface StepState {
    data object Ready : StepState
    data object Degraded : StepState
    data object Empty : StepState
    data object Failed : StepState
}
