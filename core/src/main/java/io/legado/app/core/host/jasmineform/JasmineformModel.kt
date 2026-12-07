package io.legado.app.core.host.jasmineform

/**
 * 迎春纹压印花形配比模型：小花数与花枝长推每花层高、朵距与是否过挤，纯 JVM 纯整数。
 *
 * 为什么用整数分度：落模按整格分度，小数高度无法转刻模档位，故一律整数商，除法前先判小花数为零。
 */

/** 花形归因：READY 配比正常；FLOWER_ZERO 小花数为零；DIAMETER_ZERO 朵径为零；LENGTH_ZERO 枝长为零；CROWDED 层高小于朵径；INVALID 入参非法。 */
enum class FormReason {
    READY,
    FLOWER_ZERO,
    DIAMETER_ZERO,
    LENGTH_ZERO,
    CROWDED,
    INVALID,
}

/**
 * 花形配比结论（全部整数，禁 null 兜底）。
 *
 * @property reason 配比归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落迎春纹。
 * @property flowerCount 小花数（入参原值）。
 * @property branchLength 花枝长（入参原值）。
 * @property flowerDiameter 朵径（入参原值）。
 * @property layerHeight 每花层高 = 枝长 / 小花数（整数商）。
 * @property flowerGap 朵距 = 层高 - 朵径（整数，可为负）。
 * @property crowded 是否过挤（层高 < 朵径）。
 * @property advisedCount 建议小花数：过挤时按朵径反推，其余维持现状。
 */
data class FormResolution(
    val reason: FormReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val branchLength: Int,
    val flowerDiameter: Int,
    val layerHeight: Int,
    val flowerGap: Int,
    val crowded: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，花形规则收口在 [JasmineformHost]。 */
sealed interface FormEvent {

    /** 按小花数、枝长、朵径配比；负值落 Failed，零值落 Empty，过挤落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val branchLength: Int,
        val flowerDiameter: Int,
        val nowMs: Long,
    ) : FormEvent

    /** 复位：清空配比结论（累计统计不清零）。 */
    data object Reset : FormEvent
}

/** 收口标记：READY 正常；FLOWER_ZERO 小花数为零；DIAMETER_ZERO 朵径为零；LENGTH_ZERO 枝长为零；CROWDED 过挤；INVALID 非法。 */
enum class FormMark {
    READY,
    FLOWER_ZERO,
    DIAMETER_ZERO,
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
