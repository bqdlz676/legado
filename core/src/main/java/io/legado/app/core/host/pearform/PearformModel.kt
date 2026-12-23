package io.legado.app.core.host.pearform

/**
 * 梨花纹压印瓣形配比模型：瓣数与花径推每瓣角、瓣长、是否需减瓣，纯 JVM 纯整数。
 *
 * 为什么用整数度：整周 360 度按瓣数均分，先判瓣数为零再取整商；瓣长取花径对半的半径。
 */

/** 配比归因：READY 瓣形正常；PETAL_ZERO 瓣数为零；DIAM_ZERO 花径为零；TRIM 角过窄需减瓣；INVALID 入参非法。 */
enum class FormReason {
    READY,
    PETAL_ZERO,
    DIAM_ZERO,
    TRIM,
    INVALID,
}

/**
 * 配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出梨花纹瓣形。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property anglePerPetal 每瓣角 = 360 / 瓣数（整数商）。
 * @property petalLength 瓣长 = 花径 / 2（整数商）。
 * @property needTrim 是否需减瓣（每瓣角 <36 度）。
 * @property suggestedCount 建议瓣数：需减瓣时取 10，正常态维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val anglePerPetal: Int,
    val petalLength: Int,
    val needTrim: Boolean,
    val suggestedCount: Int,
)

/** 事件封闭集合：壳层发动作，瓣形规则收口在 [PearformHost]。 */
sealed interface FormEvent {

    /** 按瓣数、花径配比；负值落 Failed，瓣数/花径为零落 Empty，角过窄落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；PETAL_ZERO 瓣数为零；DIAM_ZERO 花径为零；TRIM 角过窄；INVALID 非法。 */
enum class FormMark {
    READY,
    PETAL_ZERO,
    DIAM_ZERO,
    TRIM,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 角过窄；Empty 瓣数/花径为零；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
