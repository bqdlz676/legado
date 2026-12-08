package io.legado.app.core.host.wanloop

/**
 * 万字不到头纹单元落笔模型：单元边长与线宽推笔画总长、单元净空与是否需减笔，纯 JVM 纯整数。
 *
 * 为什么纯整数：纹样落刀只在整型尺寸上走，浮点会让净空在阈值 2 边界反复横跳，故全链路整型。
 */

/** 落笔归因：READY 净空充裕；CLEARANCE_LOW 净空不足需减笔；SIDE_ZERO 边长为零；INVALID 入参非法。 */
enum class LoopReason {
    READY,
    CLEARANCE_LOW,
    SIDE_ZERO,
    INVALID,
}

/**
 * 落笔结论（全部整数，禁 null 兜底）。
 *
 * @property reason 落笔归因。
 * @property messageKey 文案键，供壳层取提示语。
 * @property adviceKey 建议键，供壳层取处置建议。
 * @property resolved 是否可正常出万字单元。
 * @property side 单元边长（入参原值）。
 * @property stroke 线宽（入参原值）。
 * @property strokeTotal 单字笔画总长 = 4*side - 2*stroke（上横/竖折/底折/撇四段中心线段）。
 * @property clearance 单元净空 = side - 2*stroke（单边到笔画的留白）。
 * @property needReduce 净空 <2 是否需减笔让位。
 */
data class LoopResolution(
    val reason: LoopReason,
    val messageKey: String,
    val adviceKey: String,
    val resolved: Boolean,
    val side: Int,
    val stroke: Int,
    val strokeTotal: Int,
    val clearance: Int,
    val needReduce: Boolean,
)

/** 事件封闭集合：壳层发动作，落笔规则收口在 [WanloopHost]。 */
sealed interface LoopEvent {

    /** 按边长、线宽落笔；负值或线宽超边长落 Failed，边长为零落 Empty，净空不足落 Degraded。 */
    data class Inspect(
        val side: Int,
        val stroke: Int,
        val nowMs: Long,
    ) : LoopEvent

    /** 复位：清空落笔结论（累计统计不清零）。 */
    data object Reset : LoopEvent
}

/** 收口标记：READY 充裕；CLEARANCE_LOW 净空不足；SIDE_ZERO 边长为零；INVALID 入参非法。 */
enum class LoopMark {
    READY,
    CLEARANCE_LOW,
    SIDE_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 净空充裕；Degraded 需减笔；Empty 边长为零；Failed 入参非法。 */
sealed interface LoopStage {

    data object Ready : LoopStage

    data object Degraded : LoopStage

    data object Empty : LoopStage

    data object Failed : LoopStage
}
