package io.legado.app.core.peoplegraph.kinship

/**
 * 归约后的亲属关系（不可变视图）。
 *
 * @param fromId 起点人物标识。
 * @param toId 终点人物标识。
 * @param canonicalTerm 归一后的标准称谓。
 * @param role 亲等角色（见 [KinTermRule] 常量）。
 * @param bidirectional 是否存在反向互指边。
 * @param sourceBooks 出处书目并集，保序去重。
 * @param sourceTitles 出处篇目并集，保序去重。
 * @param aggregatedWeight 归并权重（重复有向边频次累加）。
 */
data class KinRelation(
    val fromId: String,
    val toId: String,
    val canonicalTerm: String,
    val role: String,
    val bidirectional: Boolean,
    val sourceBooks: List<String>,
    val sourceTitles: List<String>,
    val aggregatedWeight: Int,
)

/**
 * 亲属图谱归约封闭结论三态：
 * - [Reduced] 归约完成；[cycles] 为环检回执（只记不抛），[cycleCount] 为闭环条数。
 * - [Empty] 入参无边：空态结论带原因码，不崩、不产空图伪装成正常结果。
 * - [Unacceptable] 存在非法边（空白标识／称谓、负权重），列坏边标识交接线层修数据。
 */
sealed class KinVerdict {

    /** 归约成功：[relations] 为归约后亲属关系清单。 */
    data class Reduced(
        val relations: List<KinRelation>,
        val cycleCount: Int,
        val cycles: List<KinCycleRecord>,
    ) : KinVerdict()

    /** 空态：[reason] 带原因码。 */
    data class Empty(val reason: String) : KinVerdict()

    /** 不可受理：[badEdgeIds] 为坏边标识清单。 */
    data class Unacceptable(val reason: String, val badEdgeIds: List<String>) : KinVerdict()
}

/**
 * 亲属图谱归约入口：校验 → 称谓归一 → 有向去重 → 互指合并 → 环检留痕。
 *
 * 纯函数：不联网、不读存储、不读时钟、不取随机；同入参两次调用结论逐字段一致。
 * 环检结果只附在回执里，不影响归约主流程（见 [KinCycleDetector] 口径）。
 */
object KinProcessor {

    /** 空态原因码：入参无边。 */
    const val EMPTY_NO_EDGE: String = "NO_EDGE"

    /** 键分隔符：取不可见单位分隔符，避免人物标识内普通字符串位造成伪撞键。 */
    private const val KEY_SEP: String = "\u001F"

    /**
     * 归约主入口。
     *
     * @param edges 原始亲属有向边清单。
     * @param nowMs 调用方带入的时刻（毫秒），只写进环检回执；本件内部不取系统钟。
     */
    fun reduce(edges: List<KinEdge>, nowMs: Long): KinVerdict {
        if (edges.isEmpty()) {
            return KinVerdict.Empty("$EMPTY_NO_EDGE：入参无边，亲属图谱为空态")
        }

        val bad = edges.filter { isInvalid(it) }
            .map { it.edgeId.trim().ifEmpty { "<空白edgeId>" } }
        if (bad.isNotEmpty()) {
            return KinVerdict.Unacceptable("存在非法亲属边：空白标识／称谓或负权重", bad)
        }

        // 第一遍：按 起＋止＋标准称谓＋出处书目 去重，频次累加、出处并集。
        val deduped = LinkedHashMap<String, Accum>()
        edges.forEach { edge ->
            val canonical = KinTermRule.normalize(edge.rawTerm)
            val key = listOf(
                edge.fromId.trim(), edge.toId.trim(), canonical, edge.sourceBook.trim(),
            ).joinToString(KEY_SEP)
            val existing = deduped[key]
            if (existing == null) {
                deduped[key] = Accum(
                    fromId = edge.fromId.trim(),
                    toId = edge.toId.trim(),
                    canonicalTerm = canonical,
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

        // 第二遍：互指边合并为双向；先出现者作正向，反向边类型不回填（亲属线各记一侧）。
        val single = deduped.values.toMutableList()
        val merged = mutableListOf<Accum>()
        val consumed = BooleanArray(single.size)
        single.forEachIndexed { i, a ->
            if (consumed[i]) return@forEachIndexed
            val j = (i + 1 until single.size).firstOrNull { k ->
                !consumed[k] && a.fromId == single[k].toId && a.toId == single[k].fromId
            }
            if (j == null) {
                merged.add(a)
                consumed[i] = true
            } else {
                val b = single[j]
                consumed[i] = true
                consumed[j] = true
                a.books.addAll(b.books)
                a.titles.addAll(b.titles)
                a.weight += b.weight
                a.bidirectional = true
                merged.add(a)
            }
        }

        // 环检只登记不抛：在原始边上跑，拓扑不受称谓归一影响。
        val cycles = KinCycleDetector.detect(edges, nowMs)

        val relations = merged.map { acc ->
            KinRelation(
                fromId = acc.fromId,
                toId = acc.toId,
                canonicalTerm = acc.canonicalTerm,
                role = KinTermRule.classify(acc.canonicalTerm),
                bidirectional = acc.bidirectional,
                sourceBooks = acc.books.toList(),
                sourceTitles = acc.titles.toList(),
                aggregatedWeight = acc.weight,
            )
        }.sortedWith(compareBy({ it.fromId }, { it.toId }, { it.canonicalTerm }))

        return KinVerdict.Reduced(relations, cycles.size, cycles)
    }

    /** 非法判定：空白起终点／称谓／标识、负权重；任一命中即坏边。 */
    private fun isInvalid(edge: KinEdge): Boolean =
        edge.edgeId.trim().isEmpty() || edge.fromId.trim().isEmpty() ||
            edge.toId.trim().isEmpty() || edge.rawTerm.trim().isEmpty() || edge.weight < 0

    /** 内部聚合记录；bidirectional 在互指合并步回填。 */
    private data class Accum(
        val fromId: String,
        val toId: String,
        val canonicalTerm: String,
        val books: LinkedHashSet<String>,
        val titles: LinkedHashSet<String>,
        var weight: Int,
        var bidirectional: Boolean = false,
    )
}
