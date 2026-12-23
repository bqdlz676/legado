package io.legado.app.core.host.wanblank

/**
 * 万字不到头纹空态收口模型：单元为零、线宽非法、边长为零三种空态归到文案键与建议，纯 JVM 纯整数。
 *
 * 为什么三态分键：壳层按文案键取提示语，归并成一键会让建议文案无法对症，故逐态独立出键。
 */

/** 空态归因：READY 无空态；CELL_ZERO 单元为零；STROKE_INVALID 线宽非法；SIDE_ZERO 边长为零。 */
enum class BlankReason {
    READY,
    CELL_ZERO,
    STROKE_INVALID,
    SIDE_ZERO,
}

/**
 * 空态归因结果（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出万字纹。
 * @property cells 单元数（入参原值）。
 * @property stroke 线宽（入参原值）。
 * @property side 单元边长（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val cells: Int,
    val stroke: Int,
    val side: Int,
)

/** 事件封闭集合：壳层发动作，归因规则收口在 [WanblankHost]。 */
sealed interface BlankEvent {

    /** 按单元数、线宽、边长归因；结构负值落 Failed，三类空值各落对应 Empty。 */
    data class Inspect(
        val cells: Int,
        val stroke: Int,
        val side: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；CELL_ZERO 单元为零；STROKE_INVALID 线宽非法；SIDE_ZERO 边长为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    CELL_ZERO,
    STROKE_INVALID,
    SIDE_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 可出纹；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
