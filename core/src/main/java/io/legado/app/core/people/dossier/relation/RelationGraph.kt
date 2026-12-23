package io.legado.app.core.people.dossier.relation

/**
 * 归约后的人物关系（不可变视图）。
 *
 * @param fromId 起点人物标识。
 * @param toId 终点人物标识。
 * @param relationType 正向关系类型。
 * @param bidirectional 是否存在互指反向边。
 * @param reverseType 反向关系类型；单向为 null。
 * @param sourceBooks 聚合后的出处书目并集，保序去重。
 * @param sourceTitles 聚合后的出处篇目并集，保序去重。
 * @param aggregatedWeight 归并权重（重复有向边频次累加）。
 */
data class ReducedRelation(
    val fromId: String,
    val toId: String,
    val relationType: String,
    val bidirectional: Boolean,
    val reverseType: String?,
    val sourceBooks: List<String>,
    val sourceTitles: List<String>,
    val aggregatedWeight: Int,
)

/**
 * 归约封闭结论三态：
 * - [Reduced] 归约完成；[dedupedCount] 为有向重复边剔除条数，[mergedPairs] 为互指合并对数。
 * - [Empty] 入参无边：空态结论带原因码，不崩、不产空图伪装成正常结果。
 * - [Unacceptable] 存在非法边（空白标识／类型、负权重），列坏边标识交接线层修数据。
 */
sealed class RelationVerdict {
    /** 归约成功：[relations] 为归约后关系清单。 */
    data class Reduced(
        val relations: List<ReducedRelation>,
        val dedupedCount: Int,
        val mergedPairs: Int,
    ) : RelationVerdict()

    /** 空态：[reason] 带原因码。 */
    data class Empty(val reason: String) : RelationVerdict()

    /** 不可受理：[badEdgeIds] 为坏边标识清单。 */
    data class Unacceptable(val reason: String, val badEdgeIds: List<String>) : RelationVerdict()
}
