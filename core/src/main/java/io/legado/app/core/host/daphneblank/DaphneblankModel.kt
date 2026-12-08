package io.legado.app.core.host.daphneblank

/**
 * 瑞香纹压印空态归因模型：花簇数为零 / 簇径非法 / 花序数为零三种空态收口文案键与建议键，纯 JVM 纯整数。
 *
 * 为什么单包归因：壳层只需一个入口判断该不该展示空态提示，三种空态的优先级在此固定。
 */

/** 空态归因：READY 无空态；COUNT_ZERO 花簇数为零；SPIKE_ZERO 花序数为零；DIAMETER_ILLEGAL 簇径非法；INVALID 入参非法（预留，尚未接线：当前负值归因走 BlankMark.INVALID，reason 未置本项）。 */
enum class BlankReason {
    READY,
    COUNT_ZERO,
    SPIKE_ZERO,
    DIAMETER_ILLEGAL,
    /** 预留，尚未接线。 */
    INVALID,
}

/**
 * 空态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否无空态可正常出纹。
 * @property clusterCount 花簇数（入参原值）。
 * @property clusterDiameter 簇径（入参原值）。
 * @property spikeCount 花序数（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val clusterCount: Int,
    val clusterDiameter: Int,
    val spikeCount: Int,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [DaphneblankHost]。 */
sealed interface BlankEvent {

    /** 按簇数、簇径、花序数归因；非法负值落 Failed，命中空态落 Empty，其余落 Ready。 */
    data class Inspect(
        val clusterCount: Int,
        val clusterDiameter: Int,
        val spikeCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 无空态；COUNT_ZERO 簇数为零；SPIKE_ZERO 花序数为零；DIAMETER_ILLEGAL 簇径非法；INVALID 非法。 */
enum class BlankMark {
    READY,
    COUNT_ZERO,
    SPIKE_ZERO,
    DIAMETER_ILLEGAL,
    INVALID,
}

/** 宿主显式四态：Ready 无空态；Degraded 本包不使用；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
