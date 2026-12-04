package io.legado.app.core.text.layout.cooccur

/**
 * 全书层面的一对实体汇总：跨章强度累加、次数累加、出现章数。
 *
 * @property chapterCount 该对出现的章数；≥2 即跨章对。
 * @property count 全书共现次数（各章次数之和）。
 * @property strength 全书强度（各章强度之和；章内口径见 [PairStrength]）。
 */
data class BookPairSummary(
    val entityA: String,
    val entityB: String,
    val chapterCount: Int,
    val count: Int,
    val strength: Double,
)

/**
 * 统计快照：提及数、实体数、对数、跨章对数、最强三对。
 *
 * @property mentionCount 提及总条数（含被钳制的异常提及）。
 * @property entityCount 去重实体数。
 * @property pairCount 全书去重实体对数（不按章拆）。
 * @property crossChapterPairCount 出现在 ≥2 章的实体对数。
 * @property topPairs 强度降序前三；并列按实体名字典序。
 */
data class CooccurStats(
    val mentionCount: Int,
    val entityCount: Int,
    val pairCount: Int,
    val crossChapterPairCount: Int,
    val topPairs: List<BookPairSummary>,
) {

    companion object {
        /**
         * 统计汇总：与索引、强度读数同源，不在统计层另立配对口径。
         */

        /**
         * 从提及清单直接汇总；空输入返回全零快照、空前三，不抛异常。
         */
        fun summarize(
            mentions: List<MentionSpan>,
            strength: Strength = Strength(),
        ): CooccurStats {
            if (mentions.isEmpty()) {
                return CooccurStats(0, 0, 0, 0, emptyList())
            }
            val index = CooccurIndex(mentions)
            val bookPairCount = index.allPairs().map { it.entityA to it.entityB }.distinct().size

            val chapterStrength = strength.summarize(mentions)
            val merged = mutableMapOf<Pair<String, String>, BookPairSummary>()
            for (cs in chapterStrength) {
                val key = cs.entityA to cs.entityB
                val prev = merged[key]
                merged[key] = if (prev == null) {
                    BookPairSummary(
                        entityA = cs.entityA,
                        entityB = cs.entityB,
                        chapterCount = 1,
                        count = cs.count,
                        strength = cs.strength,
                    )
                } else {
                    prev.copy(
                        chapterCount = prev.chapterCount + 1,
                        count = prev.count + cs.count,
                        strength = prev.strength + cs.strength,
                    )
                }
            }
            val crossChapter = merged.values.count { it.chapterCount >= 2 }
            val top = merged.values.sortedWith(
                compareByDescending<BookPairSummary> { it.strength }
                    .thenBy { it.entityA }
                    .thenBy { it.entityB },
            ).take(3)

            return CooccurStats(
                mentionCount = mentions.size,
                entityCount = index.entityIds().size,
                pairCount = bookPairCount,
                crossChapterPairCount = crossChapter,
                topPairs = top,
            )
        }
    }
}

