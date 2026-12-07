package io.legado.app.core.host.sigorder

/**
 * 帖序校核包：帖号与折标逐条比对前后序，纯 JVM 纯整数，本包独立声明，不引用其他 host 包。
 */

/**
 * 单条帖序记录。
 *
 * @property sigNo 帖号，从 1 起。
 * @property mark 折标位。
 */
data class OrderEntry(
    val sigNo: Int,
    val mark: Int,
)

/**
 * 序校核结果（全部整数，禁 null）。
 *
 * @property entries 入帖序原值序列。
 * @property ordered 是否严格递增（前帖号 < 后帖号）。
 * @property firstDisorder 首个错位相邻对的下标（0 起）；无错位为 -1。
 * @property swapCount 排成升序所需的相邻交换次数（逆序数）。
 * @property disorderPairs 相邻逆序对个数。
 */
data class OrderResult(
    val entries: List<OrderEntry>,
    val ordered: Boolean,
    val firstDisorder: Int,
    val swapCount: Int,
    val disorderPairs: Int,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [SigorderHost]。 */
sealed interface SigOrderEvent {

    /** 校核一组帖序；含负值落 Failed，空序列落 Empty。 */
    data class Arrange(
        val entries: List<OrderEntry>,
        val nowMs: Long,
    ) : SigOrderEvent

    /** 复位：清空校核结果（累计统计不清零）。 */
    data object Reset : SigOrderEvent
}

/** 收口标记：READY 序正常；DISORDER 存在错帖；EMPTY 序列为空；INVALID 入参非法。 */
enum class SigOrderMark {
    READY,
    DISORDER,
    EMPTY,
    INVALID,
}

/** 宿主显式四态：Ready 序正常；Degraded 存在错帖；Empty 序列为空；Failed 入参非法。 */
sealed interface SigOrderStage {

    data object Ready : SigOrderStage

    data object Degraded : SigOrderStage

    data object Empty : SigOrderStage

    data object Failed : SigOrderStage
}
