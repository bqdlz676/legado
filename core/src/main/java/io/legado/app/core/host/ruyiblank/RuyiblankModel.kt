package io.legado.app.core.host.ruyiblank

/**
 * 如意云头空态收口模型：云头为零、头宽非法、边宽为零三种空态归到文案键与建议，纯 JVM 纯整数。
 *
 * 为什么三态分键：壳层按文案键取提示语，归并成一键会让建议文案无法对症，故逐态独立。
 */

/** 空态归因：READY 无空态；HEAD_ZERO 云头为零；WIDTH_INVALID 头宽为零；EDGE_ZERO 边宽为零。 */
enum class BlankReason {
    READY,
    HEAD_ZERO,
    WIDTH_INVALID,
    EDGE_ZERO,
}

/**
 * 空态归因结果（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出如意云头纹。
 * @property headCount 云头数（入参原值）。
 * @property headWidth 头宽（入参原值）。
 * @property edgeWidth 边宽（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val headCount: Int,
    val headWidth: Int,
    val edgeWidth: Int,
)

/** 事件封闭集合：壳层发动作，归因规则收口在 [RuyiblankHost]。 */
sealed interface BlankEvent {

    /** 按云头数、头宽、边宽归因；负值零落 Failed，三类零值各落对应 Empty。 */
    data class Inspect(
        val headCount: Int,
        val headWidth: Int,
        val edgeWidth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；HEAD_ZERO 云头为零；WIDTH_INVALID 头宽为零；EDGE_ZERO 边宽为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    HEAD_ZERO,
    WIDTH_INVALID,
    EDGE_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 可出纹；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
