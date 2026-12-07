package io.legado.app.core.host.osmanthblank

/**
 * 桂花纹空态归因模型：簇数为零 / 粒径非法 / 枝数为零三种空态的文案键与建议，纯 JVM 纯整数。
 *
 * 口径：三个入参均 ≥0，负值落 Failed；归因优先级为簇数为零 → 粒径为零 → 枝数为零；
 * 命中任一空态落 Empty 并回传空态序号 1/2/3；全部合法落 Ready。本包不做除法，不涉除零。
 */

/** 空态归因：READY 正常；CLUSTER_ZERO 簇数为零；GRAIN_INVALID 粒径非法；BRANCH_ZERO 枝数为零；INVALID 入参非法。 */
enum class BlankReason {
    READY,
    CLUSTER_ZERO,
    GRAIN_INVALID,
    BRANCH_ZERO,
    INVALID,
}

/**
 * 空态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否三参齐备可出纹。
 * @property clusterCount 簇数（入参原值）。
 * @property grainSize 粒径（入参原值）。
 * @property branchCount 枝数（入参原值）。
 * @property stateIndex 空态序号：1 簇数为零，2 粒径非法，3 枝数为零；就绪为 0。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val clusterCount: Int,
    val grainSize: Int,
    val branchCount: Int,
    val stateIndex: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [OsmanthblankHost]。 */
sealed interface BlankEvent {

    /** 归因三参；负值落 Failed，命中空态落 Empty，齐备落 Ready。 */
    data class Inspect(
        val clusterCount: Int,
        val grainSize: Int,
        val branchCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 正常；CLUSTER_ZERO 簇数为零；GRAIN_INVALID 粒径非法；BRANCH_ZERO 枝数为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    CLUSTER_ZERO,
    GRAIN_INVALID,
    BRANCH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
