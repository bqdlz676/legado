package io.legado.app.core.peoplegraph.kinship

/**
 * 亲属称谓原始有向边（接线层从章节抽取的人物亲属条目；归约件只读不改）。
 *
 * 与既有 `people.dossier.relation.RelationEdge` 同概念，按 FQN 两层隔离：
 * 本件只描述亲属称谓方向，不混用盟友／同门等非亲属关系；两包互不 import。
 *
 * @param edgeId 边稳定标识；空白落 Unacceptable。
 * @param fromId 起点人物标识。
 * @param toId 终点人物标识。
 * @param rawTerm 原始称谓（如「父」「长子」「舅氏」）；空白落 Unacceptable。
 * @param sourceBook 出处书目标识；跨书归组按此归并。
 * @param sourceTitle 出处篇目／章节标题，留痕回源用。
 * @param weight 抽取频次；负权重非法，归约时同键累加。
 */
data class KinEdge(
    val edgeId: String,
    val fromId: String,
    val toId: String,
    val rawTerm: String,
    val sourceBook: String,
    val sourceTitle: String,
    val weight: Int,
)
