package io.legado.app.core.host.narcissusstep

/**
 * 水仙纹压印·花茎分层模型：花数与茎高推每花层高、末花余高与是否需减花，纯 JVM 纯整数。
 *
 * 为什么层高取整数商：压印分层按落刀档位排布，小数层高无法转成刻度，故一律整数商。
 */

/** 分层归因：READY 层高合度；TOO_CROWDED 层高不足需减花；FLOWER_ZERO 花数为零；STEM_ZERO 茎高为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class StepReason {
    READY,
    TOO_CROWDED,
    FLOWER_ZERO,
    STEM_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 花茎分层结论（全部整数，禁 null 兜底）。
 *
 * @property reason 分层归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落水仙花茎。
 * @property flowerCount 花数（入参原值）。
 * @property stemHeight 茎高（入参原值）。
 * @property flowerDiameter 花径（入参原值，层高下限参照）。
 * @property layerHeight 每花层高 = 茎高 / 花数（整数商）。
 * @property tailHeight 末花余高 = 茎高 % 花数。
 * @property needReduce 层高是否小于花径、需减花。
 * @property advisedFlowerCount 建议花数：需减花时按茎高 / 花径取整，下限 1；否则沿用原花数。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val stemHeight: Int,
    val flowerDiameter: Int,
    val layerHeight: Int,
    val tailHeight: Int,
    val needReduce: Boolean,
    val advisedFlowerCount: Int,
)

/** 事件封闭集合：壳层发动作，分层规则收口在 [NarcissusstepHost]。 */
sealed interface StepEvent {

    /** 按花数、茎高、花径分层；负值落 Failed，三类零值各落对应 Empty，层高不足落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val stemHeight: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空分层结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 合度；TOO_CROWDED 层高不足；FLOWER_ZERO 花数为零；STEM_ZERO 茎高为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    TOO_CROWDED,
    FLOWER_ZERO,
    STEM_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 层高合度；Degraded 层高不足；Empty 零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
