package io.legado.app.core.host.apricotform

/**
 * 杏花纹压印花形配比模型：瓣数与花径推每瓣角、瓣宽与是否需减瓣，纯 JVM 纯整数。
 *
 * 为什么用整数分度：落模按整格分度，小数角度无法转刻模档位，故一律整数商，除法前先判瓣数为零。
 */

/** 花形归因：READY 配比正常；PETAL_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；TOO_NARROW 角小于 36 度；INVALID 入参非法。 */
enum class FormReason {
    READY,
    PETAL_ZERO,
    DIAMETER_ZERO,
    TOO_NARROW,
    INVALID,
}

/**
 * 花形配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落杏花纹。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property perPetalAngle 每瓣角（度）= 360 / 瓣数（整数商）。
 * @property petalWidth 瓣宽 = 花径 / 瓣数（整数商）。
 * @property needReduce 是否需减瓣（每瓣角 < 36 度）。
 * @property baseSpan 分度基准（常量 360）。
 * @property advisedCount 建议瓣数：需减瓣时按角界反推，其余维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val perPetalAngle: Int,
    val petalWidth: Int,
    val needReduce: Boolean,
    val baseSpan: Int,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，花形规则收口在 [ApricotformHost]。 */
sealed interface FormEvent {

    /** 按瓣数、花径配比；负值落 Failed，瓣数/花径为零落 Empty，角窄落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；PETAL_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；TOO_NARROW 角窄；INVALID 非法。 */
enum class FormMark {
    READY,
    PETAL_ZERO,
    DIAMETER_ZERO,
    TOO_NARROW,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 角窄；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
