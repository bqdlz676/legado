package io.legado.app.core.host.mallowstep

/**
 * 葵纹花层配比模型：花数与叶距推每花层高、末花余与是否需减花，纯 JVM 纯整数。
 *
 * 为什么层高取整：层高 = 叶距 / 花数（整数商），末花余 = 叶距 % 花数，层高 < 花径即判需减花。
 */

/** 花层归因：READY 排布正常；NO_SPACE 叶距为零；TOO_CROWDED 层高不足需减花；INVALID 入参非法。 */
enum class StepReason {
    READY,
    NO_SPACE,
    TOO_CROWDED,
    INVALID,
}

/**
 * 花层结论（全部整数，禁 null 兜底）。
 *
 * @property reason 花层归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常压印葵纹。
 * @property flowerCount 花数（入参原值）。
 * @property leafSpacing 叶距（入参原值）。
 * @property flowerDiameter 花径（入参原值，层高比对基准）。
 * @property layerHeight 每花层高 = 叶距 / 花数（整数商）。
 * @property lastRemainder 末花余 = 叶距 % 花数。
 * @property needReduce 是否需减花（层高 < 花径）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val leafSpacing: Int,
    val flowerDiameter: Int,
    val layerHeight: Int,
    val lastRemainder: Int,
    val needReduce: Boolean,
)

/** 事件封闭集合：壳层发动作，花层规则收口在 [MallowstepHost]。 */
sealed interface StepEvent {

    /** 按花数、叶距、花径收口；负值或花数为零落 Failed，叶距为零落 Empty，层高不足落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val leafSpacing: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空花层结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；NO_SPACE 叶距为零；TOO_CROWDED 需减花；INVALID 入参非法。 */
enum class StepMark {
    READY,
    NO_SPACE,
    TOO_CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 层高不足；Empty 叶距为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
