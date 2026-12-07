package io.legado.app.core.host.knotweedstep

/**
 * 蓼穗纹穗距模型：穗数与本宽推每穗间距、末穗余宽与减穗判定，纯 JVM 纯整数。
 *
 * 为什么余宽用本宽减穗数乘间距：整数除法取整后，余数即末穗位置之外剩下的纸面宽度。
 */

/** 穗距归因：READY 间距舒展；TIGHT 间距偏紧需减穗；NO_EAR 无穗；NO_WIDTH 无本宽；INVALID 入参非法。 */
enum class StepReason {
    READY,
    TIGHT,
    NO_EAR,
    NO_WIDTH,
    INVALID,
}

/**
 * 穗距结论（全部整数，禁 null 兜底）。
 *
 * @property reason 穗距归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常排布蓼穗。
 * @property earCount 穗数（入参原值）。
 * @property panelWidth 本宽（入参原值）。
 * @property spacing 每穗间距（整数商）。
 * @property remainder 末穗余宽 = 本宽 - 穗数 * 间距。
 * @property needReduce 是否需减穗（间距 < 6）。
 * @property capturedAt 事件时间戳，由调用方入参透传，不读系统钟。
 */
data class StepResolution(
    val reason: StepReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val earCount: Int,
    val panelWidth: Int,
    val spacing: Int,
    val remainder: Int,
    val needReduce: Boolean,
    val capturedAt: Long,
)

/** 事件封闭集合：壳层发动作，穗距规则收口在 [KnotweedstepHost]。 */
sealed interface StepEvent {

    /** 按穗数、本宽收口；负值落 Failed，穗数或本宽为零落 Empty，间距偏紧落 Degraded。 */
    data class Inspect(
        val earCount: Int,
        val panelWidth: Int,
        val nowMs: Long,
    ) : StepEvent

    /** 复位：清空穗距结论（累计统计不清零）。 */
    data object Reset : StepEvent
}

/** 收口标记：READY 舒展；TIGHT 偏紧；EMPTY 空态；INVALID 入参非法。 */
enum class StepMark {
    READY,
    TIGHT,
    EMPTY,
    INVALID,
}

/** 宿主显式四态：Ready 舒展；Degraded 偏紧；Empty 无穗或无本宽；Failed 入参非法。 */
sealed interface StepStage {

    data object Ready : StepStage

    data object Degraded : StepStage

    data object Empty : StepStage

    data object Failed : StepStage
}
