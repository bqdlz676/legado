package io.legado.app.core.host.magnolform

/**
 * 玉兰纹压印花瓣配比模型：瓣数与花径推每瓣角、瓣厚与是否需减瓣，纯 JVM 纯整数。
 *
 * 为什么角度取整数分度：落刀按整格分度，小数角度无法转成刻模档位，故一律整数商。
 */

/** 配比归因：READY 配比正常；NEED_REDUCE 瓣角小于 45 度需减瓣；PETAL_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class FormReason {
    READY,
    NEED_REDUCE,
    PETAL_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 花瓣配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落玉兰瓣纹。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property anglePerPetal 每瓣角（度）= 基准分度 / 瓣数（整数商）。
 * @property petalThickness 瓣厚分度 = 花径 / 瓣数（整数商）。
 * @property needReduce 是否需减瓣（瓣角 < 45 度）。
 * @property baseSpan 分度基准（常量 360）。
 * @property advisedCount 建议瓣数：需减瓣时按 45 度反推，其余维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val anglePerPetal: Int,
    val petalThickness: Int,
    val needReduce: Boolean,
    val baseSpan: Int,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，花瓣规则收口在 [MagnolformHost]。 */
sealed interface FormEvent {

    /** 按瓣数、花径配比；负值落 Failed，瓣数/花径为零落 Empty，瓣角过小落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；NEED_REDUCE 需减瓣；PETAL_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；INVALID 非法。 */
enum class FormMark {
    READY,
    NEED_REDUCE,
    PETAL_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 瓣角过小；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
