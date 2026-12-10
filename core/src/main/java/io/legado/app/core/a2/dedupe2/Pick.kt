package io.legado.app.core.a2.dedupe2

import kotlin.math.max

/**
 * 组内择优后的单本：保留 / 淘汰标记、是否同分并列、综合评分。
 *
 * 为什么淘汰本仍保留在清单里而不是直接剔除：去重要留审计痕迹——上层事后能回查
 * 「哪几本被并掉、并的是哪一本」，清单丢了就无法复核误删。
 *
 * @param kept 组内保留本；每组至多一本
 * @param dropped 未保留的其余本，清单保留、标记淘汰
 * @param tie 与保留本同分并列；并列时按原始先后保留首本
 * @param score 综合评分（完整度与来源可信度加权），口径见 [Pick]
 */
data class PickedBook(
    val book: CandidateBook,
    val kept: Boolean,
    val dropped: Boolean,
    val tie: Boolean,
    val score: Double,
)

/**
 * 一个重复组的择优回执：组键、择优清单、保留本 id、是否并列。
 */
data class PickGroup(
    val key: String,
    val picked: List<PickedBook>,
    val keptBookId: String?,
    val tie: Boolean,
)

/**
 * 全书择优回执：逐组列出，组序与分组层传入次序一致。
 */
data class PickResult(val groups: List<PickGroup>)

/**
 * 组内保留：按字数完整度与来源可信度择优，其余标 dropped 但保留清单。
 *
 * 为什么完整度占大头、可信度占小头：同一本书的不同副本，缺章少回的残本阅读
 * 价值最低，字数是硬指标；来源可信度只影响取到脏文的风险，是修正项不是主项。
 */
object Pick {

    /** 完整度权重：同组内字数越接近满本越优先。 */
    const val COMPLETENESS_WEIGHT: Double = 0.7

    /** 来源可信度权重：在完整度接近时用来区分副本质量。 */
    const val TRUST_WEIGHT: Double = 0.3

    /** 同分判定容差：浮点评分差在容差内视为并列，避免抖动分挤出首本。 */
    private const val SCORE_EPSILON: Double = 1e-9

    /**
     * 对一个组内书目择优。
     *
     * 全组同分（含空组以外的并列情形）标 [PickGroup.tie]，保留原始次序的首本；
     * 空组返回空回执，保留本为 null，不抛错。
     */
    fun pickGroup(key: String, books: List<CandidateBook>): PickGroup {
        if (books.isEmpty()) {
            return PickGroup(key = key, picked = emptyList(), keptBookId = null, tie = false)
        }

        val maxWords = books.maxOfOrNull { max(it.wordCount, 0L) } ?: 0L
        val scored = books.map { book ->
            val completeness = if (maxWords > 0L) {
                max(book.wordCount, 0L).toDouble() / maxWords.toDouble()
            } else {
                0.0
            }
            val trustRatio = clampTrust(book.sourceTrust) / 100.0
            val score = COMPLETENESS_WEIGHT * completeness + TRUST_WEIGHT * trustRatio
            PickedBook(book = book, kept = false, dropped = false, tie = false, score = score)
        }

        val topScore = scored.maxOf { it.score }
        val contenders = scored.filter { topScore - it.score <= SCORE_EPSILON }
        val tie = contenders.size >= 2
        val kept = contenders.first()

        val picked = scored.map { entry ->
            when {
                entry.book.bookId == kept.book.bookId ->
                    entry.copy(kept = true, tie = tie)
                tie && entry in contenders ->
                    entry.copy(dropped = true, tie = true)
                else ->
                    entry.copy(dropped = true)
            }
        }

        return PickGroup(
            key = key,
            picked = picked,
            keptBookId = kept.book.bookId,
            tie = tie,
        )
    }

    /** 逐组择优；入参键值序沿用调用方分组结果的次序。 */
    fun pickAll(groups: Map<String, List<CandidateBook>>): PickResult {
        val result = groups.map { (key, books) -> pickGroup(key, books) }
        return PickResult(groups = result)
    }

    /** 可信度越界钳到 [0,100]：脏入参不该让评分溢出加权口径。 */
    private fun clampTrust(trust: Int): Int = when {
        trust < 0 -> 0
        trust > 100 -> 100
        else -> trust
    }
}
