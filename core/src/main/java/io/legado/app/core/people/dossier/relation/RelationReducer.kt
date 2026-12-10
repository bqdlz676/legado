package io.legado.app.core.people.dossier.relation

/**
 * 关系归约入口：有向去重 → 互指合并双向 → 跨书同名关系按来源聚合。
 * 纯函数：不联网、不读存储、不读时钟、不取随机；同入参两次调用结论逐字段一致。
 *
 * 三遍流水：第一遍按有向键去重并累加频次；第二遍把互指边合并成双向；
 * 第三遍把跨书的同一关系并集出处。遍与遍之间只交换内部聚合记录，不碰外部模型。
 */
object RelationReducer {

    /**
     * 归约主入口。
     *
     * 为什么收口在本入口：边清单只由上层注入，本入口不就地改写；去重、双向合并、
     * 跨书聚合只随本入口推进，同输入重复归约结论一致。
     */
    fun reduce(edges: List<RelationEdge>): RelationVerdict {
        if (edges.isEmpty()) {
            return RelationVerdict.Empty("${RelationRule.EMPTY_NO_EDGE}：入参无边，关系图为空态")
        }

        val bad = edges.filter { isInvalid(it) }
            .map { it.edgeId.trim().ifEmpty { "<空白edgeId>" } }
        if (bad.isNotEmpty()) {
            return RelationVerdict.Unacceptable("存在非法关系边：空白标识／关系类型或负权重", bad)
        }

        // 第一遍：有向去重，同键重复边权重累加、出处并集。
        val deduped = LinkedHashMap<String, Accum>()
        edges.forEach { edge ->
            val key = RelationRule.dedupKey(edge)
            val existing = deduped[key]
            if (existing == null) {
                deduped[key] = Accum(
                    fromId = edge.fromId.trim(),
                    toId = edge.toId.trim(),
                    relationType = edge.relationType.trim(),
                    books = linkedSetOf(edge.sourceBook.trim()),
                    titles = linkedSetOf(edge.sourceTitle.trim()),
                    weight = edge.weight,
                )
            } else {
                existing.weight += edge.weight
                existing.books.add(edge.sourceBook.trim())
                existing.titles.add(edge.sourceTitle.trim())
            }
        }
        val dedupedCount = edges.size - deduped.size

        // 第二遍：互指边合并为双向；先出现者作正向，反向类型回填。
        val single = deduped.values.toMutableList()
        val merged = mutableListOf<Accum>()
        var mergedPairs = 0
        val consumed = BooleanArray(single.size)
        single.forEachIndexed { i, a ->
            if (consumed[i]) return@forEachIndexed
            val reverseEdge = a.toEdge()
            val j = (i + 1 until single.size).firstOrNull { k ->
                !consumed[k] && RelationRule.isReverseOf(reverseEdge, single[k].toEdge())
            }
            if (j == null) {
                merged.add(a)
                consumed[i] = true
            } else {
                val b = single[j]
                consumed[i] = true
                consumed[j] = true
                mergedPairs += 1
                a.books.addAll(b.books)
                a.titles.addAll(b.titles)
                a.weight += b.weight
                a.reverseType = b.relationType
                a.bidirectional = true
                merged.add(a)
            }
        }

        // 第三遍：跨书聚合，同关系的多条记录按 起＋止＋类型 并集出处、累加权重。
        val aggregated = LinkedHashMap<String, Accum>()
        merged.forEach { acc ->
            val key = RelationRule.aggregateKey(acc.fromId, acc.toId, acc.relationType)
            val existing = aggregated[key]
            if (existing == null) {
                aggregated[key] = acc
            } else {
                existing.books.addAll(acc.books)
                existing.titles.addAll(acc.titles)
                existing.weight += acc.weight
            }
        }

        val relations = aggregated.values.map { acc ->
            ReducedRelation(
                fromId = acc.fromId,
                toId = acc.toId,
                relationType = acc.relationType,
                bidirectional = acc.bidirectional,
                reverseType = acc.reverseType,
                sourceBooks = acc.books.toList(),
                sourceTitles = acc.titles.toList(),
                aggregatedWeight = acc.weight,
            )
        }.sortedWith(compareBy({ it.fromId }, { it.toId }, { it.relationType }))

        return RelationVerdict.Reduced(relations, dedupedCount, mergedPairs)
    }

    /** 非法判定：空白起终点／类型／标识、负权重；任一命中即坏边。 */
    private fun isInvalid(edge: RelationEdge): Boolean =
        edge.edgeId.trim().isEmpty() || edge.fromId.trim().isEmpty() ||
            edge.toId.trim().isEmpty() || edge.relationType.trim().isEmpty() || edge.weight < 0

    /** 内部聚合记录；reverseType／bidirectional 在互指合并步回填。 */
    private data class Accum(
        val fromId: String,
        val toId: String,
        val relationType: String,
        val books: LinkedHashSet<String>,
        val titles: LinkedHashSet<String>,
        var weight: Int,
        var reverseType: String? = null,
        var bidirectional: Boolean = false,
    ) {
        /** 还原为判定用临时边（互指比对只取两端标识）。 */
        fun toEdge(): RelationEdge = RelationEdge(
            edgeId = "",
            fromId = fromId,
            toId = toId,
            relationType = relationType,
            sourceBook = "",
            sourceTitle = "",
            weight = weight,
        )
    }
}
