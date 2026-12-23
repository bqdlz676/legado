package io.legado.app.core.host.lilacform

/**
 * 丁香纹压印层位配比模型：小花数与花序长推每花层高、层内朵距与是否过挤，纯 JVM 纯整数。
 *
 * 口径：小花数、花序长均 ≥0；层高 = 花序长 / 小花数，朵距 = 花序长 / max(小花数−1, 1)；
 * 层高小于基准朵径判层内过挤。基准朵径为本包常量，不另收朵径入参。
 */

/** 层位归因：READY 配比正常；FLOWER_ZERO 小花数为零；LENGTH_ZERO 花序长为零；CROWDED 层内过挤；INVALID 入参非法。 */
enum class FormReason {
    READY,
    FLOWER_ZERO,
    LENGTH_ZERO,
    CROWDED,
    INVALID,
}

/**
 * 层位结论（全部整数，禁 null 兜底）。
 *
 * @property reason 层位归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出丁香层位纹。
 * @property flowerCount 小花数（入参原值）。
 * @property racemeLength 花序长（入参原值）。
 * @property layerHeight 每花层高 = 花序长 / 小花数（整数商）。
 * @property innerGap 层内朵距 = 花序长 / max(小花数−1, 1)（整数商）。
 * @property crowded 是否过挤（层高 < 基准朵径）。
 * @property flowerDiameter 基准朵径（常量 6）。
 * @property advisedLength 建议花序长 = 小花数 × 基准朵径，使层高恰好不小于朵径。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val racemeLength: Int,
    val layerHeight: Int,
    val innerGap: Int,
    val crowded: Boolean,
    val flowerDiameter: Int,
    val advisedLength: Int,
)

/** 事件封闭集合：壳层发动作，层位规则收口在 [LilacformHost]。 */
sealed interface FormEvent {

    /** 按小花数、花序长配比；负值落 Failed，零值落 Empty，过挤落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val racemeLength: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空层位结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；FLOWER_ZERO 小花数为零；LENGTH_ZERO 花序长为零；CROWDED 过挤；INVALID 入参非法。 */
enum class FormMark {
    READY,
    FLOWER_ZERO,
    LENGTH_ZERO,
    CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过挤；Empty 零值；Failed 入参非法。 */
sealed interface FormStage {

    data object Ready : FormStage

    data object Degraded : FormStage

    data object Empty : FormStage

    data object Failed : FormStage
}
