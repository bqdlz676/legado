package io.legado.app.core.people.dossier.relation

/**
 * 原始有向关系边（接线层从章节抽取的人物关系条目；归约件只读不改）。
 *
 * @param edgeId 边稳定标识；空白落 Unacceptable。
 * @param fromId 起点人物标识。
 * @param toId 终点人物标识。
 * @param relationType 关系类型（如「师事」「子」「盟友」）；空白落 Unacceptable。
 * @param sourceBook 出处书目标识；跨书聚合按此归组。
 * @param sourceTitle 出处篇目／章节标题，留痕用。
 * @param weight 抽取权重／频次；有向重复边归并时累加。
 */
data class RelationEdge(
    val edgeId: String,
    val fromId: String,
    val toId: String,
    val relationType: String,
    val sourceBook: String,
    val sourceTitle: String,
    val weight: Int,
)
