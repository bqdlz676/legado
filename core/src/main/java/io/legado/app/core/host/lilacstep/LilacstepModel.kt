package io.legado.app.core.host.lilacstep

/**
 * 丁香纹花序排布模型：花序数与本宽推每序间距、末序余宽与是否需减序，纯 JVM 纯整数。
 *
 * 口径：花序数、本宽均 ≥0，花序数必须 >0；间距 = 本宽 / 花序数，余宽 = 本宽 % 花序数；
 * 间距小于基准间距 6 判序间相压，需减序。基准间距为本包常量，不另收间距入参。
 */

/** 花序归因：READY 排布正常；WIDTH_ZERO 本宽为零；CROWDED 需减序；INVALID 入参非法。 */
enum class StepReason {
    READY,
    WIDTH_ZERO,
    CROWDED,
    INVALID,
}

/**
 * 花序结论（全部整数，禁 null 兜底）。
 *
 * @property reason 花序归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出丁香花序排布。
 * @property racemeCount 花序数（入参原值）。
 * @property panelWidth 本宽（入参原值）。
 * @property spacing 每序间距 = 本宽 / 花序数（整数商）。
 * @property remainder 末序余宽 = 本宽 % 花序数。
 * @property reduceRacemes 是否需减序（间距 < 基准间距）。
 * @property minSpacing 基准间距（常量 6）。
 * @property advisedCount 建议花序数：需减序时取本宽 / 基准间距，其余维持现状。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val racemeCount: Int,
    val panelWidth: Int,
    val spacing: Int,
    val remainder: Int,
    val reduceRacemes: Boolean,
    val minSpacing: Int,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，花序规则收口在 [LilacstepHost]。 */
sealed interface StepEvent {

    /** 按花序数、本宽排布；负值或花序数为零落 Failed，本宽为零落 Empty，需减序落 Degraded。 */
    data class Inspect(
        val racemeCount: Int,
        val panelWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空花序结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 正常；WIDTH_ZERO 本宽为零；CROWDED 需减序；INVALID 入参非法。 */
enum class StepMark {
    READY,
    WIDTH_ZERO,
    CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 需减序；Empty 本宽为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
