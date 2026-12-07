package io.legado.app.core.host.plumblank

/**
 * 梅纹压印·空态收口模型：花数为零、枝长非法、枝段为零三种空态归到文案键与建议，纯 JVM 纯整数。
 *
 * 为什么三态分键：壳层按文案键取提示语，归并成一键会让建议文案无法对症，故逐态独立。
 */

/** 空态归因：READY 无空态；FLOWER_ZERO 花数为零；BRANCH_ILLEGAL 枝长非法；SEGMENT_ZERO 枝段为零。 */
enum class BlankReason {
    READY,
    FLOWER_ZERO,
    BRANCH_ILLEGAL,
    SEGMENT_ZERO,
}

/**
 * 空态归因结果（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出梅纹。
 * @property flowerCount 花朵数（入参原值）。
 * @property branchLength 枝长（入参原值）。
 * @property segmentCount 枝段数（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val branchLength: Int,
    val segmentCount: Int,
)

/** 事件封闭集合：壳层发动作，归因规则收口在 [PlumblankHost]。 */
sealed interface BlankEvent {

    /** 按花数、枝长、段数归因；负值落 Failed，三类零值各落对应 Empty 或非法键。 */
    data class Inspect(
        val flowerCount: Int,
        val branchLength: Int,
        val segmentCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；FLOWER_ZERO 花数为零；BRANCH_ILLEGAL 枝长非法；SEGMENT_ZERO 枝段为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    FLOWER_ZERO,
    BRANCH_ILLEGAL,
    SEGMENT_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 可出纹；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
