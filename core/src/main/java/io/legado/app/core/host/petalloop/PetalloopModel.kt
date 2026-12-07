package io.legado.app.core.host.petalloop

/**
 * 卷草花边循环包：花边总长与花距推算花朵排布，纯 JVM 纯整数，本包独立声明，不引用其他 host 包。
 */

/**
 * 单朵花的排布位。
 *
 * @property seq 花序，从 1 起。
 * @property offset 距花边起点的偏移（闭端点，整数）。
 */
data class LoopFlower(
    val seq: Int,
    val offset: Int,
)

/**
 * 花边排布结果（全部整数，禁 null 兜底）。
 *
 * @property totalLength 花边总长（入参原值）。
 * @property pitch 花距（入参原值）。
 * @property flowerCount 可排布花朵数。
 * @property remainder 末花之后的余长。
 * @property needTail 是否需要收尾补边。
 * @property flowers 各花位序列，按花序排列。
 */
data class LoopResult(
    val totalLength: Int,
    val pitch: Int,
    val flowerCount: Int,
    val remainder: Int,
    val needTail: Boolean,
    val flowers: List<LoopFlower>,
)

/** 事件封闭集合：壳层发动作，排布规则收口在 [PetalloopHost]。 */
sealed interface LoopEvent {

    /** 按总长与花距排花；非法入参落 Failed，总长为 0 或花距为 0 落 Empty。 */
    data class Plan(
        val totalLength: Int,
        val pitch: Int,
        val nowMs: Long,
    ) : LoopEvent

    /** 复位：清空排布结果（累计统计不清零）。 */
    data object Reset : LoopEvent
}

/** 收口标记：READY 整除无尾；TAIL 有余长需收尾；LENGTH_ZERO 总长为零；PITCH_ZERO 花距为零；INVALID 入参非法。 */
enum class LoopMark {
    READY,
    TAIL,
    LENGTH_ZERO,
    PITCH_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 排布齐整；Degraded 有余长待收尾；Empty 总长或花距为零；Failed 入参非法。 */
sealed interface LoopStage {

    data object Ready : LoopStage

    data object Degraded : LoopStage

    data object Empty : LoopStage

    data object Failed : LoopStage
}
