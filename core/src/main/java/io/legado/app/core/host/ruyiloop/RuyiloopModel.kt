package io.legado.app.core.host.ruyiloop

/**
 * 如意云头排头模型：云头数与边宽推单头宽、头间距与是否需减头，纯 JVM 纯整数，本包独立声明。
 *
 * 为什么纯整数：云头压印只在整型边宽上落刀，浮点误差会让间距在减头边界上反复横跳。
 */

/** 排头归因：READY 排妥；COUNT_ZERO 云头数为零；WIDTH_ZERO 边宽为零；CROWDED 间距过窄；INVALID 入参非法。 */
enum class LoopReason {
    READY,
    COUNT_ZERO,
    WIDTH_ZERO,
    CROWDED,
    INVALID,
}

/**
 * 排头结论（全部整数，禁 null 兜底）。
 *
 * @property reason 排头归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出如意云头纹。
 * @property headCount 云头数（入参原值）。
 * @property edgeWidth 边宽（入参原值）。
 * @property slot 单头占位宽 = 边宽 / 云头数（整数商）。
 * @property headWidth 单个云头宽 = 占位宽 * 6 / 10（整数商）。
 * @property gap 头间距 = 占位宽 - 单头宽。
 * @property needReduce 间距 < 4，是否需减头重排。
 */
data class LoopResolution(
    val reason: LoopReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val headCount: Int,
    val edgeWidth: Int,
    val slot: Int,
    val headWidth: Int,
    val gap: Int,
    val needReduce: Boolean,
)

/** 事件封闭集合：壳层发动作，排头规则收口在 [RuyiloopHost]。 */
sealed interface LoopEvent {

    /** 按云头数、边宽排头；负值零落 Failed，云头数为零/边宽为零落 Empty，间距过窄落 Degraded。 */
    data class Inspect(
        val headCount: Int,
        val edgeWidth: Int,
        val nowMs: Long,
    ) : LoopEvent

    /** 复位：清空排头结论（累计统计不清零）。 */
    data object Reset : LoopEvent
}

/** 收口标记：READY 排妥；COUNT_ZERO 云头数为零；WIDTH_ZERO 边宽为零；CROWDED 间距过窄；INVALID 入参非法。 */
enum class LoopMark {
    READY,
    COUNT_ZERO,
    WIDTH_ZERO,
    CROWDED,
    INVALID,
}

/** 宿主显式四态：Ready 排妥；Degraded 间距过窄需减头；Empty 云头数或边宽为零；Failed 入参非法。 */
sealed interface LoopStage {

    data object Ready : LoopStage

    data object Degraded : LoopStage

    data object Empty : LoopStage

    data object Failed : LoopStage
}
