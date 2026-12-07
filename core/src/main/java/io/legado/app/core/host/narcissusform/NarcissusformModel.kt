package io.legado.app.core.host.narcissusform

/**
 * 水仙纹压印·瓣形排布模型：瓣数与花径推每瓣角、副冠径（花径 1/3）与是否需减瓣，纯 JVM 纯整数。
 *
 * 为什么瓣角取整数商：压印纹样按分度落刀，小数角度无法转成刻模档位，故一律整数商。
 */

/** 排布归因：READY 瓣角合度；TOO_CROWDED 瓣角过窄需减瓣；PETAL_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class FormReason {
    READY,
    TOO_CROWDED,
    PETAL_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 瓣形排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落水仙瓣形。
 * @property petalCount 瓣数（入参原值）。
 * @property flowerDiameter 花径（入参原值）。
 * @property perPetalAngle 每瓣角 = 360 / 瓣数（整数商）。
 * @property angleRemainder 分度余角 = 360 % 瓣数。
 * @property coronaDiameter 副冠径 = 花径 / 3（整数商）。
 * @property needReduce 瓣角是否小于 24 度、需减瓣。
 * @property advisedPetalCount 建议瓣数：需减瓣时按 360 / 24 取整，下限 1；否则沿用原瓣数。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val petalCount: Int,
    val flowerDiameter: Int,
    val perPetalAngle: Int,
    val angleRemainder: Int,
    val coronaDiameter: Int,
    val needReduce: Boolean,
    val advisedPetalCount: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [NarcissusformHost]。 */
sealed interface FormEvent {

    /** 按瓣数、花径排布；负值落 Failed，瓣数为零或花径为零落 Empty，瓣角过窄落 Degraded。 */
    data class Inspect(
        val petalCount: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 合度；TOO_CROWDED 过窄；PETAL_ZERO 瓣数为零；DIAMETER_ZERO 花径为零；INVALID 入参非法。 */
enum class FormMark {
    READY,
    TOO_CROWDED,
    PETAL_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 瓣角合度；Degraded 瓣角过窄；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
