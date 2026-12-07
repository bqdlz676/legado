package io.legado.app.core.peoplegraph.cluster

/**
 * 阵营聚团成员（入参快照；处理器只读不改）。
 *
 * 与既有 `graph.settle.collide.CollisionBody` 同含坐标字段，按 FQN 隔离：
 * 本件归属阵营聚团口径，不含半径／碰撞语义；两包互不 import。
 *
 * @param memberId 成员稳定标识；空白落 Unacceptable。
 * @param faction 阵营标签（如「蜀」「魏」「吴」）；空白落 Unacceptable。
 * @param x 成员横坐标（确定性快照，不取随机偏移）。
 * @param y 成员纵坐标。
 * @param weight 归属权重；负权重非法，簇心加权平均时使用。
 */
data class ClusterMember(
    val memberId: String,
    val faction: String,
    val x: Float,
    val y: Float,
    val weight: Int,
)
