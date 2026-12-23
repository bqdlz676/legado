package io.legado.app.core.host.gardeniastep

/**
 * 栀子纹压印圈层排布模型：圈径与圈数推每圈瓣数、总瓣数与是否需限圈，纯 JVM 纯整数。
 *
 * 为什么用整数瓣数：每圈瓣数按圈径整格折算，总瓣数 = 每圈瓣数 × 圈数，可逐圈核对。
 */

/** 排布归因：READY 排布正常；TOO_MANY_RINGS 圈数超限需限圈；COUNT_ZERO 圈数为零；DIAMETER_ZERO 圈径为零；INVALID 入参非法。 */
enum class StepReason {
    READY,
    TOO_MANY_RINGS,
    COUNT_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 圈层排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常排布栀子圈纹。
 * @property ringDiameter 圈径（入参原值）。
 * @property ringCount 圈数（入参原值）。
 * @property petalsPerRing 每圈瓣数 = 圈径 / 每瓣径格（整数商）。
 * @property totalPetals 总瓣数 = 每圈瓣数 × 圈数。
 * @property needCap 是否需限圈（圈数 > 2）。
 * @property advisedRings 建议圈数：超限时取上限 2，其余维持现状。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val ringDiameter: Int,
    val ringCount: Int,
    val petalsPerRing: Int,
    val totalPetals: Int,
    val needCap: Boolean,
    val advisedRings: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [GardeniastepHost]。 */
sealed interface StepEvent {

    /** 按圈径、圈数排布；负值落 Failed，圈数/圈径为零落 Empty，超圈落 Degraded。 */
    data class Inspect(
        val ringDiameter: Int,
        val ringCount: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；TOO_MANY_RINGS 超圈；COUNT_ZERO 圈数为零；DIAMETER_ZERO 圈径为零；INVALID 非法。 */
enum class StepMark {
    READY,
    TOO_MANY_RINGS,
    COUNT_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 超圈；Empty 零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
