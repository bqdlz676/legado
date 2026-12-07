package io.legado.app.core.host.plumbloom

/**
 * 梅纹压印·花距排布模型：花朵数与枝长推每花间距、末花余长与是否需减花，纯 JVM 纯整数。
 *
 * 为什么阈值取 6：间距低于 6 个单位即显拥挤、需减花；用整数比较避免分数与浮点误差。
 */

/** 花距归因：READY 排布舒展；TOO_DENSE 间距不足需减花；NO_FLOWER 花数为零；INVALID 入参非法。 */
enum class BloomReason {
    READY,
    TOO_DENSE,
    NO_FLOWER,
    INVALID,
}

/**
 * 花距排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 花距归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出梅纹花距。
 * @property flowerCount 花朵数（入参原值）。
 * @property branchLength 枝长（入参原值）。
 * @property spacing 每花间距 = 枝长 / 花朵数（整数商）。
 * @property remainder 末花余长 = 枝长 % 花朵数。
 * @property needReduce 是否需减花（间距 <6）。
 * @property advisedCount 建议花朵数上限 = 枝长 / 6（整数商）。
 */
data class BloomResolution(
    val reason: BloomReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val branchLength: Int,
    val spacing: Int,
    val remainder: Int,
    val needReduce: Boolean,
    val advisedCount: Int,
)

/** 事件封闭集合：壳层发动作，花距规则收口在 [PlumbloomHost]。 */
sealed interface BloomEvent {

    /** 按花朵数、枝长收口；负值落 Failed，花数为零落 Empty，间距不足落 Degraded。 */
    data class Inspect(
        val flowerCount: Int,
        val branchLength: Int,
        val nowMs: Long,
    ) : BloomEvent

    /** 复位：清空花距结论（累计统计不清零）。 */
    data object Reset : BloomEvent
}

/** 收口标记：READY 舒展；TOO_DENSE 需减花；NO_FLOWER 无花；INVALID 入参非法。 */
enum class BloomMark {
    READY,
    TOO_DENSE,
    NO_FLOWER,
    INVALID,
}

/** 宿主显式四态：Ready 排布舒展；Degraded 间距拥挤；Empty 花数为零；Failed 入参非法。 */
sealed interface BloomStage {

    data object Ready : BloomStage

    data object Degraded : BloomStage

    data object Empty : BloomStage

    data object Failed : BloomStage
}
