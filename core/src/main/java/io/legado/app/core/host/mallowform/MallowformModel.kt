package io.legado.app.core.host.mallowform

/**
 * 葵纹瓣形配比模型：瓣数与花径推每瓣角、外瓣长与是否需减瓣，纯 JVM 纯整数。
 *
 * 为什么角度取整：每瓣角 = 360 / 瓣数（整数商），阈值 20 度即角 <20 判需减瓣，全程不涉小数。
 */

/** 瓣形归因：READY 瓣形正常；NO_SIZE 花径为零；TOO_MANY 瓣角过窄需减瓣；INVALID 入参非法。 */
enum class FormReason {
    READY,
    NO_SIZE,
    TOO_MANY,
    INVALID,
}

/**
 * 瓣形结论（全部整数，禁 null 兜底）。
 *
 * @property reason 瓣形归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常压印葵纹。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property perPetalAngle 每瓣角 = 360 / 瓣数（整数商）。
 * @property petalLength 外瓣长 = 花径 / 2（整数商）。
 * @property needReduce 是否需减瓣（每瓣角 <20 度）。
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
)

/** 事件封闭集合：壳层发动作，瓣形规则收口在 [MallowformHost]。 */
sealed interface FormEvent {

    /** 按瓣数、花径收口；负值或瓣数为零落 Failed，花径为零落 Empty，瓣角过窄落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空瓣形结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；NO_SIZE 花径为零；TOO_MANY 需减瓣；INVALID 入参非法。 */
enum class FormMark {
    READY,
    NO_SIZE,
    TOO_MANY,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 瓣角过窄；Empty 花径为零；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
