package io.legado.app.core.peoplegraph.labelrank

/**
 * 标签引线降级留痕（不可变回执）。
 *
 * DUP：与既有 `graph.settle.{force,collide,stop}.Trace` 三包同名留痕模型按 FQN 隔离；
 * 本件更名 [LeaderTrace]，不沿用 Trace 简单名，两包互不 import。
 *
 * @param labelId 标签标识。
 * @param ownerId 标签所属人物标识。
 * @param ownerX 所属人物节点横坐标（引线起点）。
 * @param ownerY 所属人物节点纵坐标（引线起点）。
 * @param anchorX 标签落点横坐标（引线终点）。
 * @param anchorY 标签落点纵坐标（引线终点）。
 * @param degraded true＝原位与避让槽位均重叠，降级引线；false＝原位／避让位落定，未降级。
 * @param nowMs 调用方带入的时刻（毫秒）；本包不读系统钟。
 */
data class LeaderTrace(
    val labelId: String,
    val ownerId: String,
    val ownerX: Float,
    val ownerY: Float,
    val anchorX: Float,
    val anchorY: Float,
    val degraded: Boolean,
    val nowMs: Long,
)
