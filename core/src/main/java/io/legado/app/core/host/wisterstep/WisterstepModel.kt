package io.legado.app.core.host.wisterstep

/**
 * 紫藤纹压印·串列间距包：串数与本宽推算每串间距、末串余宽，判断是否需减串，纯 JVM 纯整数。
 *
 * 为什么减串阈值取 8：间距不足 8 像素，相邻两串花蒂相连，压印后串界不清，故间距 < 8 判需减串。
 */

/** 间距归因：READY 间距合规；REDUCE 需减串；CLUSTER_ZERO 串数为零；WIDTH_ZERO 本宽为零；INVALID 入参非法。 */
enum class StepReason {
    READY,
    REDUCE,
    CLUSTER_ZERO,
    WIDTH_ZERO,
    INVALID,
}

/**
 * 串列排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 间距归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出紫藤纹。
 * @property clusterCount 串数（入参原值）。
 * @property frameWidth 本宽（入参原值，整数像素）。
 * @property spacing 每串间距 = 本宽 / 串数（整数商）。
 * @property remainder 末串余宽 = 本宽 − 串数 × 间距（不足记 0）。
 * @property needReduce 是否需减串（间距严格小于基准 [SPACING_BOUND]）。
 * @property advisedCount 建议串数 = 本宽 / 间距基准（整数商，下限 1）。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val clusterCount: Int,
    val frameWidth: Int,
    val spacing: Int,
    val remainder: Int,
    val needReduce: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [WisterstepHost]。 */
sealed interface StepEvent {

    /** 按串数、本宽排布；负值落 Failed，串数为零或本宽为零落 Empty。 */
    data class Adjust(
        val clusterCount: Int,
        val frameWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 合规；REDUCE 需减串；CLUSTER_ZERO 串数为零；WIDTH_ZERO 本宽为零；INVALID 入参非法。 */
enum class StepMark {
    READY,
    REDUCE,
    CLUSTER_ZERO,
    WIDTH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 合规；Degraded 间距过紧；Empty 串数或本宽为零；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
