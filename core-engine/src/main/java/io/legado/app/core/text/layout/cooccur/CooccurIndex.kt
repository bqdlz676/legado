package io.legado.app.core.text.layout.cooccur

/**
 * 一对实体在一章内的共现键；键按字典序规整（A<B），同一对不论谁先出现都归一条。
 */
data class CooccurPair(
    val entityA: String,
    val entityB: String,
    val chapterIndex: Int,
) {
    companion object {
        /** 规整键：两个实体名按字典序排，保证 (X,Y) 与 (Y,X) 是同一对。 */
        fun of(x: String, y: String, chapterIndex: Int): CooccurPair {
            val (a, b) = if (x <= y) x to y else y to x
            return CooccurPair(a, b, chapterIndex)
        }
    }
}

/**
 * 共现索引：按章分桶，桶内按 (段, 句, 字) 排序；候选对去重、无自对。
 *
 * 为什么先分桶再配对：跨章不算共现（权重 0），章内配对才需要几何距离；
 * 桶内排序让最近一次共现可直接取首条，不必全量扫描。
 */
class CooccurIndex private constructor(
    private val byChapter: Map<Int, List<MentionSpan>>,
) {
    constructor(mentions: List<MentionSpan>) : this(
        mentions.groupBy { it.chapterIndex }
            .mapValues { (_, list) ->
                list.sortedWith(
                    compareBy(
                        { it.paragraphIndex },
                        { it.sentenceIndex },
                        { it.charOffset },
                    ),
                )
            },
    )

    /** 全部实体标识（去重、字典序）；空输入返回空表。 */
    fun entityIds(): List<String> =
        byChapter.values.flatten().map { it.entityId }.distinct().sorted()

    /** 某实体的全部提及；未出现返回空表。 */
    fun mentionsOf(entityId: String): List<MentionSpan> =
        byChapter.values.flatten().filter { it.entityId == entityId }

    /**
     * [entityId] 的候选对：同章共现的其他实体，章内一对一条；无自对、无重复。
     *
     * 同一对在一章里出现多次只留一条——次数归 [Strength] 按对数累积，
     * 索引层只回答「谁和谁在同章共现过」，不背强度口径。
     */
    fun pairsOf(entityId: String): List<CooccurPair> {
        val result = mutableSetOf<CooccurPair>()
        for ((chapter, list) in byChapter) {
            val others = list.filter { it.entityId != entityId }.map { it.entityId }.toSet()
            for (other in others) {
                result.add(CooccurPair.of(entityId, other, chapter))
            }
        }
        return result.sortedWith(
            compareBy({ it.chapterIndex }, { it.entityA }, { it.entityB }),
        )
    }

    /** 全部章内候选对（章内去重）；供统计层汇总。 */
    fun allPairs(): List<CooccurPair> {
        val result = mutableSetOf<CooccurPair>()
        for ((chapter, list) in byChapter) {
            val ids = list.map { it.entityId }.distinct()
            for (i in ids.indices) {
                for (j in i + 1 until ids.size) {
                    result.add(CooccurPair.of(ids[i], ids[j], chapter))
                }
            }
        }
        return result.sortedWith(
            compareBy({ it.chapterIndex }, { it.entityA }, { it.entityB }),
        )
    }

    /** 章桶只读快照；测试与统计层回源用。 */
    fun chapters(): Map<Int, List<MentionSpan>> = byChapter
}
