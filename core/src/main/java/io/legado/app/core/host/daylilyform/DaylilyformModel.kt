package io.legado.app.core.host.daylilyform

/**
 * 萱草纹压印·花位排布模型：花数与茎长推每花间距（整数）、末花余长与是否需减花，纯 JVM 纯整数。
 *
 * 为什么间距取整数：压印纹样按分度落刀，小数间距无法转成刻模档位，故一律整数商。
 */

/** 排布归因：READY 间距合度；TOO_DENSE 间距过密需减花；FLOWER_ZERO 花数为零；STEM_ZERO 茎长为零；INVALID 入参非法。 */
enum class FormReason {
    READY,
    TOO_DENSE,
    FLOWER_ZERO,
    STEM_ZERO,
    INVALID,
}

/**
 * 花位排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落萱草花纹。
 * @property flowerCount 花数（入参原值）。
 * @property stemLength 茎长（入参原值）。
 * @property spacing 每花间距 = 茎长 / 花数（整数商）。
 * @property remainderTail 末花余长 = 茎长 % 花数。
 * @property needReduce 间距是否小于 6、需减花。
 * @property advisedCount 建议花数：需减花时按茎长 / 6 取整，下限 1；否则沿用原花数。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val stemLength: Int,
    val spacing: Int,
    val remainderTail: Int,
    val needReduce: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [DaylilyformHost]。 */
sealed interface FormEvent {

    /** 按花数、茎长排布；负值落 Failed，花数为零或茎长为零落 Empty，间距过密落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val stemLength: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 合度；TOO_DENSE 过密；FLOWER_ZERO 花数为零；STEM_ZERO 茎长为零；INVALID 入参非法。 */
enum class FormMark {
    READY,
    TOO_DENSE,
    FLOWER_ZERO,
    STEM_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 间距合度；Degraded 间距过密；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
