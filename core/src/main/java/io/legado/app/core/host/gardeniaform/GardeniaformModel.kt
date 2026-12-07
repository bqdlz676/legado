package io.legado.app.core.host.gardeniaform

/**
 * 栀子纹压印瓣位配比模型：瓣数与花径推每瓣角（默认六出）、瓣长与是否需减瓣，纯 JVM 纯整数。
 *
 * 为什么角度取整数度：压印纹样按分度落刀，小数度无法转成刻模档位，故一律整数商。
 */

/** 配比归因：READY 配比正常；TOO_MANY 每瓣角过小需减瓣；COUNT_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class FormReason {
    READY,
    TOO_MANY,
    COUNT_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 瓣位配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落栀子瓣纹。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property perPetalAngle 每瓣角（度）= 360 / 瓣数（整数商）。
 * @property petalLength 瓣长 = 花径 / 2（整数商，取半径）。
 * @property needReduce 每瓣角是否小于 30 度、需减瓣。
 * @property defaultCount 默认六出瓣数（常量 6）。
 * @property advisedCount 建议瓣数：需减瓣时回六出，其余维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val perPetalAngle: Int,
    val petalLength: Int,
    val needReduce: Boolean,
    val defaultCount: Int,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，瓣位规则收口在 [GardeniaformHost]。 */
sealed interface FormEvent {

    /** 按瓣数、花径配比；负值落 Failed，瓣数为零或花径为零落 Empty，角过小落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；TOO_MANY 角过小；COUNT_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class FormMark {
    READY,
    TOO_MANY,
    COUNT_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 角过小；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
