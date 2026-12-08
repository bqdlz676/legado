package io.legado.app.core.host.magnolstep

/**
 * 玉兰纹枝上布花模型：花数与枝长推每花节距、末花余长与是否需减花，纯 JVM 纯整数。
 *
 * 为什么节距取整数分度：穿枝按整格分度，小数节距无法转成刻枝档位，故一律整数商。
 */

/** 排布归因：READY 排布正常；TOO_DENSE 节距小于花径过密；COUNT_ZERO 花数为零；LENGTH_ZERO 枝长为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class StepReason {
    READY,
    TOO_DENSE,
    COUNT_ZERO,
    LENGTH_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 枝上布花结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落玉兰花枝。
 * @property flowerCount 花数（入参原值）。
 * @property branchLength 枝长（入参原值）。
 * @property flowerDiameter 参照花径（入参原值）。
 * @property pitchPerFlower 每花节距 = 枝长 / 花数（整数商）。
 * @property tailLength 末花余长 = 枝长 - 节距 × 花数。
 * @property tooDense 是否过密（节距 < 花径）。
 * @property advisedCount 建议花数：过密时按花径反推，其余维持现状。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val branchLength: Int,
    val flowerDiameter: Int,
    val pitchPerFlower: Int,
    val tailLength: Int,
    val tooDense: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，布花规则收口在 [MagnolstepHost]。 */
sealed interface StepEvent {

    /** 按花数、枝长、花径排布；负值落 Failed，零值落 Empty，过密布 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val branchLength: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；TOO_DENSE 过密；COUNT_ZERO 花数为零；LENGTH_ZERO 枝长为零；DIAMETER_ZERO 花径为零；INVALID 非法。 */
enum class StepMark {
    READY,
    TOO_DENSE,
    COUNT_ZERO,
    LENGTH_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过密；Empty 零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
