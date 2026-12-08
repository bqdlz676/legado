package io.legado.app.core.host.curlblank

/**
 * 螭龙卷身空态归因模型：身长为零、卷数为零、线宽非法三种空态归到文案键与建议，纯 JVM 纯整数。
 *
 * 为什么三态分键：壳层按文案键取提示语，归并成一键会让建议文案无法对症，故逐态独立。
 */

/** 空态归因：READY 无空态；BODY_ZERO 身长为零；COIL_ZERO 卷数为零；WIDTH_INVALID 线宽非法；INVALID 入参非法。 */
enum class BlankReason {
    READY,
    BODY_ZERO,
    COIL_ZERO,
    WIDTH_INVALID,
    INVALID,
}

/**
 * 空态归因结果（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出螭龙卷身。
 * @property bodyLength 身长（入参原值）。
 * @property coilCount 卷数（入参原值）。
 * @property lineWidth 线宽（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val bodyLength: Int,
    val coilCount: Int,
    val lineWidth: Int,
)

/** 事件封闭集合：壳层发动作，归因规则收口在 [CurlblankHost]。 */
sealed interface BlankEvent {

    /** 按身长、卷数、线宽归因；负值落 Failed，三类零值各落对应 Empty。 */
    data class Inspect(
        val bodyLength: Int,
        val coilCount: Int,
        val lineWidth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；BODY_ZERO 身长为零；COIL_ZERO 卷数为零；WIDTH_INVALID 线宽非法；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    BODY_ZERO,
    COIL_ZERO,
    WIDTH_INVALID,
    INVALID,
}

/** 宿主显式四态：Ready 可出纹；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
