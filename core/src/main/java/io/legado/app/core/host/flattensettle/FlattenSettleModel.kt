package io.legado.app.core.host.flattensettle

/**
 * 冷却判定四态。
 * Ready：冷却达阈可翻页；Degraded：冷却中未达阈；Empty：尚未开始冷却（开始时刻为 0）；Failed：时刻非法。
 */
sealed interface FlattenSettleState {
    object Ready : FlattenSettleState
    object Degraded : FlattenSettleState
    object Empty : FlattenSettleState
    object Failed : FlattenSettleState
}

/**
 * 冷却判定结果（毫秒均为入参给定的 Long，不取系统时钟）。
 * nowMs：当前时刻；startMs：开始时刻；cooledMs：已冷却毫秒；
 * flippable：是否可翻；remainMs：剩余毫秒；state：四态之一。
 */
data class FlattenSettleModel(
    val nowMs: Long,
    val startMs: Long,
    val cooledMs: Long,
    val flippable: Boolean,
    val remainMs: Long,
    val state: FlattenSettleState,
)
