package io.legado.app.core.host.lilacblank

/**
 * 丁香纹空态归因模型：小花数为零 / 花序长非法 / 花序数为零三种空态的文案键与建议，纯 JVM 纯整数。
 *
 * 口径：三个入参均 ≥0，负值落 Failed；归因优先级为小花数为零 → 花序长为零 → 花序数为零；
 * 命中任一空态落 Empty 并回传空态序号 1/2/3；全部合法落 Ready。本包不做除法，不涉除零。
 */

/** 空态归因：READY 正常；FLOWER_ZERO 小花数为零；LENGTH_INVALID 花序长非法；RACEME_ZERO 花序数为零；INVALID 入参非法。 */
enum class BlankReason {
    READY,
    FLOWER_ZERO,
    LENGTH_INVALID,
    RACEME_ZERO,
    INVALID,
}

/**
 * 空态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否三参齐备可出纹。
 * @property flowerCount 小花数（入参原值）。
 * @property racemeLength 花序长（入参原值）。
 * @property racemeCount 花序数（入参原值）。
 * @property stateIndex 空态序号：1 小花数为零，2 花序长非法，3 花序数为零；就绪为 0。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val flowerCount: Int,
    val racemeLength: Int,
    val racemeCount: Int,
    val stateIndex: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [LilacblankHost]。 */
sealed interface BlankEvent {

    /** 归因三参；负值落 Failed，命中空态落 Empty，齐备落 Ready。 */
    data class Inspect(
        val flowerCount: Int,
        val racemeLength: Int,
        val racemeCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；FLOWER_ZERO 小花数为零；LENGTH_INVALID 花序长非法；RACEME_ZERO 花序数为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    FLOWER_ZERO,
    LENGTH_INVALID,
    RACEME_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
