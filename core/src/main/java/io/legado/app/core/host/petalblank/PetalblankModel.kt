package io.legado.app.core.host.petalblank

/**
 * 花边空态包：总长为零、花距非法、花瓣为零三种空态收口到文案键与建议，纯 JVM 纯整数，本包独立声明。
 */

/** 空态归因：READY 无空态；LENGTH_ZERO 总长为零；PITCH_INVALID 花距为零；PETAL_ZERO 花瓣为零。 */
enum class BlankReason {
    READY,
    LENGTH_ZERO,
    PITCH_INVALID,
    PETAL_ZERO,
}

/**
 * 空态归因结果（全部整数，禁 null 兜底）。
 *
 * @property reason 空态归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出花边。
 * @property totalLength 花边总长（入参原值）。
 * @property pitch 花距（入参原值）。
 * @property petalCount 花瓣数（入参原值）。
 */
data class BlankResolution(
    val reason: BlankReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val totalLength: Int,
    val pitch: Int,
    val petalCount: Int,
)

/** 事件封闭集合：壳层发动作，归因规则收口在 [PetalblankHost]。 */
sealed interface BlankEvent {

    /** 按总长、花距、花瓣数归因；负值落 Failed，三类零值各落对应 Empty。 */
    data class Inspect(
        val totalLength: Int,
        val pitch: Int,
        val petalCount: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 复位：清空归因结果（累计统计不清零）。 */
    data object Reset : BlankEvent
}

/** 收口标记：READY 可出花边；LENGTH_ZERO 总长为零；PITCH_INVALID 花距为零；PETAL_ZERO 花瓣为零；INVALID 入参非法。 */
enum class BlankMark {
    READY,
    LENGTH_ZERO,
    PITCH_INVALID,
    PETAL_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 可出花边；Degraded 预留；Empty 命中空态；Failed 入参非法。 */
sealed interface BlankStage {

    data object Ready : BlankStage

    data object Degraded : BlankStage

    data object Empty : BlankStage

    data object Failed : BlankStage
}
