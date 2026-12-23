package io.legado.app.core.host.pearstep

/**
 * 梨花纹压印枝上布花模型：花数与枝距推每花节距、末花余距、是否需减花，纯 JVM 纯整数。
 *
 * 为什么用整数商与余数：节距按枝长均分到花数，先判花数为零再取商；余距即整除后的零头。
 */

/** 布花归因：READY 排布正常；COUNT_ZERO 花数为零；DIAM_ZERO 花径为零；REDUCE 节距过密需减花；INVALID 入参非法。 */
enum class StepReason {
    READY,
    COUNT_ZERO,
    DIAM_ZERO,
    REDUCE,
    INVALID,
}

/**
 * 布花结论（全部整数，禁 null 兜底）。
 *
 * @property reason 布花归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常沿枝布花。
 * @property flowerCount 花数（入参原值）。
 * @property branchLength 枝距（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property spacing 每花节距 = 枝距 / 花数（整数商）。
 * @property remainder 末花余距 = 枝距 % 花数（整数余数）。
 * @property needReduce 是否需减花（节距 < 花径）。
 * @property suggestedCount 建议花数：需减花时取枝距 / 花径，正常态维持现状。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val branchLength: Int,
    val flowerDiameter: Int,
    val spacing: Int,
    val remainder: Int,
    val needReduce: Boolean,
    val suggestedCount: Int,
)

/** 事件封闭集合：壳层发动作，布花规则收口在 [PearstepHost]。 */
sealed interface StepEvent {

    /** 按花数、枝距、花径排布；负值落 Failed，花数/花径为零落 Empty，节距过密落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val branchLength: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空布花结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；COUNT_ZERO 花数为零；DIAM_ZERO 花径为零；REDUCE 节距过密；INVALID 非法。 */
enum class StepMark {
    READY,
    COUNT_ZERO,
    DIAM_ZERO,
    REDUCE,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 节距过密；Empty 花数/花径为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
