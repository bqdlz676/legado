package io.legado.app.core.host.chrysostep

/**
 * 菊瓣分层排布模型：圈数与圈径推每圈瓣数（外圈递增）、总瓣数与是否需限圈，纯 JVM 纯整数。
 *
 * 为什么外圈瓣数多：外圈弧长更长，等角排布时可容瓣更多，故内圈起排、每外一圈加固定档。
 */

/** 分层归因：READY 排布正常；RING_TOO_MANY 圈数超上限；RING_ZERO 圈数为零；DIAMETER_ZERO 圈径为零；INVALID 入参非法。 */
enum class RingReason {
    READY,
    RING_TOO_MANY,
    RING_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/**
 * 分层排布结论（全部整数，禁 null 兜底）。
 *
 * @property reason 分层归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常分层落瓣。
 * @property ringCount 圈数（入参原值）。
 * @property ringDiameter 圈径（入参原值）。
 * @property perRingPetals 每圈瓣数序列，下标 0 为最内圈，外圈依次递增。
 * @property totalPetals 总瓣数 = 各圈瓣数之和。
 * @property capRings 圈数是否大于 4、需限圈。
 */
data class RingResolution(
    val reason: RingReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val ringCount: Int,
    val ringDiameter: Int,
    val perRingPetals: List<Int>,
    val totalPetals: Int,
    val capRings: Boolean,
)

/** 事件封闭集合：壳层发动作，分层规则收口在 [ChrysostepHost]。 */
sealed interface RingEvent {

    /** 按圈数、圈径排布；负值落 Failed，圈数为零或圈径为零落 Empty，超圈落 Degraded。 */
    data class Inspect(
        val ringCount: Int,
        val ringDiameter: Int,
        val nowMs: Long,
    ) : RingEvent

    /** 复位：清空排布结论（累计统计不清零）。 */
    data object Reset : RingEvent
}

/** 收口标记：READY 正常；RING_TOO_MANY 超圈；RING_ZERO 圈数为零；DIAMETER_ZERO 圈径为零；INVALID 入参非法。 */
enum class RingMark {
    READY,
    RING_TOO_MANY,
    RING_ZERO,
    DIAMETER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 正常；Degraded 超圈；Empty 零值；Failed 入参非法。 */
sealed interface RingStage {

    data object Ready : RingStage

    data object Degraded : RingStage

    data object Empty : RingStage

    data object Failed : RingStage
}
