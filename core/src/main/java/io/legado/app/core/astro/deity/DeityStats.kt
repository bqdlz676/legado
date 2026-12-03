package io.legado.app.core.astro.deity

/**
 * 神祇域对账统计：供体检页与单测对账，只做计数、不派生业务结论。
 *
 * @param total 神祇条目总数。
 * @param asterismBound 已挂星官对应键的条目数；未对应不计入。
 * @param relationEdges 入索引的关系边总数（含 other 类）。
 * @param otherRelations 归 `other` 的关系边数（敌对、同坛及未列白名单类型）。
 */
data class DeityStats(
    val total: Int,
    val asterismBound: Int,
    val relationEdges: Int,
    val otherRelations: Int,
) {
    companion object {
        /** 从索引一次性取账；计数口径与索引期入账口径一致，不在此重复归并。 */
        fun compute(index: DeityIndex): DeityStats = DeityStats(
            total = index.deities().size,
            asterismBound = index.deities().count { it.asterismId != null },
            relationEdges = index.edges().size,
            otherRelations = index.otherRelationCount(),
        )
    }
}
