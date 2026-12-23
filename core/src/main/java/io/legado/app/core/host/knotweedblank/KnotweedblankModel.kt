package io.legado.app.core.host.knotweedblank

/**
 * 蓼穗纹空态模型：穗长为零、粒数为零、本宽非法三类空态收口到文案键与建议键，纯 JVM 纯整数。
 *
 * 为什么空态也走四态：Empty 收穗长/粒数为零，Degraded 收本宽为零的临界空态，Failed 收本宽为负的非法态。
 */

/** 空态归因：READY 无空态；ZERO_LENGTH 穗长为零；ZERO_GRAIN 粒数为零；ZERO_PANEL 本宽为零；ILLEGAL_PANEL 本宽为负；INVALID 其余入参非法。 */
enum class BlankReason {
    READY,
    ZERO_LENGTH,
    ZERO_GRAIN,
    ZERO_PANEL,
    ILLEGAL_PANEL,
    INVALID,
}

/**
 * 空态结论（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取空态提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否不存在空态。
 * @property spikeLength 穗长（入参原值）。
 * @property grainCount 粒数（入参原值）。
 * @property panelWidth 本宽（入参原值）。
 * @property capturedAt 事件时间戳，由调用方入参透传，不读系统钟。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val spikeLength: Int,
    val grainCount: Int,
    val panelWidth: Int,
    val capturedAt: Long,
)

/** 事件封闭集合：壳层发动作，空态规则收口在 [KnotweedblankHost]。 */
sealed interface BlankEvent {

    /** 按穗长、粒数、本宽收口；负值落 Failed，穗长或粒数为零落 Empty，本宽为零落 Degraded。 */
    data class Inspect(
        val spikeLength: Int,
        val grainCount: Int,
        val panelWidth: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空空态结论（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 无空态；EMPTY 穗长或粒数为零；DEGRADED 本宽为零；FAILED 非法；INVALID 其余非法。 */
enum class BlankMark {
    READY,
    EMPTY,
    DEGRADED,
    FAILED,
    INVALID,
}

/** 宿主显式四态：Ready 无空态；Degraded 本宽为零；Empty 穗长或粒数为零；Failed 非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
