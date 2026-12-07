package io.legado.app.core.host.jasminestep

/**
 * 迎春纹排布间距模型：花枝数与本宽推每枝间距、末枝余宽与是否需减枝，纯 JVM 纯整数。
 *
 * 为什么用整数分度：排枝按整格落位，小数间距无法转刻模档位，故一律整数商，除法前先判花枝数为零。
 */

/** 排布归因：READY 间距正常；COUNT_ZERO 花枝数为零；WIDTH_ZERO 本宽为零；TOO_DENSE 间距小于 6；INVALID 入参非法。 */
enum class StepReason {
    READY,
    COUNT_ZERO,
    WIDTH_ZERO,
    TOO_DENSE,
    INVALID,
}

/**
 * 排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排布归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常落枝。
 * @property branchCount 花枝数（入参原值）。
 * @property panelWidth 本宽（入参原值）。
 * @property branchGap 每枝间距 = 本宽 / 花枝数（整数商）。
 * @property trailing 末枝余宽 = 本宽 - 间距 × 花枝数。
 * @property needReduce 是否需减枝（间距 < 6）。
 * @property advisedBranches 建议花枝数：过密时按间距界反推，其余维持现状。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val branchCount: Int,
    val panelWidth: Int,
    val branchGap: Int,
    val trailing: Int,
    val needReduce: Boolean,
    val advisedBranches: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [JasminestepHost]。 */
sealed interface StepEvent {

    /** 按花枝数、本宽排布；负值落 Failed，零值落 Empty，过密布 Degraded。 */
    data class Inspect(
        val branchCount: Int,
        val panelWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；COUNT_ZERO 花枝数为零；WIDTH_ZERO 本宽为零；TOO_DENSE 过密；INVALID 非法。 */
enum class StepMark {
    READY,
    COUNT_ZERO,
    WIDTH_ZERO,
    TOO_DENSE,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 过密；Empty 零值；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
