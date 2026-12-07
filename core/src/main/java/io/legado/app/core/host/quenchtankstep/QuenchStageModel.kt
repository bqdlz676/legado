package io.legado.app.core.host.quenchtankstep

/**
 * 锻淬分阶数据模型（quenchtankstep）。
 * 口径：把一柄剑从原料到成剑拆成五个工艺阶段，按碳含量落阶。
 * 边界归属约定写死：边界值归入高阶（上一档），理由见宿主注释。
 */

/** 五阶工艺：冶炼 → 反复锻打 → 成型 → 淬火 → 回火。 */
enum class QuenchStage(val label: String) {
    SMELT("冶炼"),
    FOLD_FORGE("反复锻打"),
    SHAPE("成型"),
    QUENCH("淬火"),
    TEMPER("回火");

    /** 阶序：数值越大越靠后，便于统计与排序。 */
    fun ordinalIndex(): Int = ordinal
}

/** 边界归属侧：低于边界、恰好落在边界、高于边界。 */
enum class BoundarySide {
    BELOW,
    ON_BOUNDARY,
    ABOVE
}

/** 碳含量样本：单位重量百分比，例如 0.45 表示 0.45%。 */
data class CarbonSample(val carbonPct: Double)

/** 落阶结果：所属阶段、命中的边界（无则为 null）、归属侧、判因说明。 */
data class StageResult(
    val stage: QuenchStage,
    val boundary: Double?,
    val side: BoundarySide,
    val reason: String
)

/** 分阶常量：四档边界把碳含量切成五阶。 */
object StageBounds {
    /** 冶炼上界：低于此值仍属原料冶炼档。 */
    const val UPPER_SMELT = 0.15
    /** 反复锻打上界：到达即进入成型档。 */
    const val UPPER_FOLD_FORGE = 0.30
    /** 成型上界：到达即进入淬火档。 */
    const val UPPER_SHAPE = 0.60
    /** 淬火上界：到达即进入回火档。 */
    const val UPPER_QUENCH = 0.85

    /** 合法碳含量区间：低于零视为录入异常，过高按特殊合金兜底。 */
    const val MIN_CARBON = 0.0
    const val MAX_CARBON = 2.5
}

/** 工艺画像：每阶的碳含量上下界、建议炉温区间、参考工时、工艺说明。 */
data class StageProfile(
    val stage: QuenchStage,
    val lowerBound: Double,
    val upperBound: Double,
    val minTempC: Int,
    val maxTempC: Int,
    val referenceHours: Double,
    val description: String
)

/** 阶间交接边：从某阶进入下一阶的边界碳含量与交接说明。 */
data class StageTransition(
    val from: QuenchStage,
    val to: QuenchStage,
    val boundary: Double,
    val note: String
)

/** 碳含量档次：用于台账粗分，避免在展示层重复写阈值判断。 */
enum class CarbonTier(val label: String) {
    LOW("低碳"),
    MEDIUM("中碳"),
    HIGH("高碳")
}
