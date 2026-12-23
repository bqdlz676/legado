package io.legado.app.core.host.apricotstep

/**
 * 杏花纹压印排布间距模型：花数与枝长推每花节距、末花余长与是否需减花，纯 JVM 纯整数。
 *
 * 为什么用整数节距：排布只关心整格余量，除法取整后余长 = 枝长 - 节距 × 花数，可逐格核对。
 */

/** 排布归因：READY 节距充裕；COUNT_ZERO 花数为零；DIAMETER_ZERO 花径为零；LENGTH_ZERO 枝长为零；CROWDED 节距过密；INVALID 入参非法。 */
enum class StepReason {
    READY,
    COUNT_ZERO,
    DIAMETER_ZERO,
    LENGTH_ZERO,
    CROWDED,
    INVALID,
}

/**
 * 排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常排布杏花。
 * @property flowerCount 花数（入参原值）。
 * @property branchLength 枝长（入参原值）。
 * @property flowerDiameter 花径（入参原值，节距下界参照）。
 * @property spacing 每花节距 = 枝长 / 花数（整数商）。
 * @property trailing 末花余长 = 枝长 - 节距 × 花数。
 * @property crowded 是否需减花（节距 < 花径）。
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
    val spacing: Int,
    val trailing: Int,
    val crowded: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [ApricotstepHost]。 */
sealed interface StepEvent {

    /** 按花数、枝长、花径排布；负值落 Failed，零值落 Empty，过密落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val branchLength: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；COUNT_ZERO 花数为零；DIAMETER_ZERO 花径为零；LENGTH_ZERO 枝长为零；CROWDED 过密；INVALID 非法。 */
enum class StepMark {
    READY,
    COUNT_ZERO,
    DIAMETER_ZERO,
    LENGTH_ZERO,
    CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过密；Empty 零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
