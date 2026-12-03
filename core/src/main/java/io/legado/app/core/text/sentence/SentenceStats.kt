package io.legado.app.core.text.sentence

/**
 * 句级统计结果；最长句以偏移区间返回，不回传句对象，供大段正文直接落数。
 *
 * @property sentenceCount 句数；0 表示片段无正文。
 * @property totalContentChars 正文总字符数（不含尾标点、不含保护括号外的标点串）。
 * @property averageLength 平均句长 = 总字符数 / 句数；句数为 0 时记 0.0，不做除零。
 * @property longestStart 最长句半开区间起点；无句时记 -1。
 * @property longestEnd 最长句半开区间排他上界；无句时记 -1。
 */
data class SentenceStats(
    val sentenceCount: Int,
    val totalContentChars: Int,
    val averageLength: Double,
    val longestStart: Int,
    val longestEnd: Int,
) {

    /** 最长句长度；与 `longestEnd - longestStart` 同值。 */
    val longestLength: Int get() = longestEnd - longestStart

    companion object {

        /** 空片段统计：最长句区间记 -1，避免 0 被误读成「第 0 位起的空句」。 */
        val Empty: SentenceStats = SentenceStats(0, 0, 0.0, -1, -1)
    }
}

/**
 * 句长统计：单趟扫描，只累加基本类型计数器，不建句对象数组，供大段正文直接过。
 *
 * 断句口径与 [SentenceSplitter] 一致（分类判定委托共享扫描 [scanSentenceRanges]）：
 * 保护括号、连续标点、末句无标点规则两处共用，不各写一份循环。平均句长口径见
 * [SentenceStats.averageLength]；统计不做空白修剪，句长与句列区间逐字对齐。
 */
class SentenceStatsAnalyzer(private val profile: SentenceProfile = SentenceProfile.Default) {

    /**
     * 一趟扫描出句数、总字符数、平均句长与最长句区间；无正文返回 [SentenceStats.Empty]。
     */
    fun analyze(source: String): SentenceStats {
        if (source.isEmpty()) return SentenceStats.Empty

        var count = 0
        var total = 0
        var longestStart = -1
        var longestEnd = -1

        scanSentenceRanges(source, profile) { start, end ->
            val length = end - start
            count += 1
            total += length
            if (length > longestEnd - longestStart) {
                longestStart = start
                longestEnd = end
            }
        }

        if (count == 0) return SentenceStats.Empty
        return SentenceStats(
            sentenceCount = count,
            totalContentChars = total,
            averageLength = total.toDouble() / count,
            longestStart = longestStart,
            longestEnd = longestEnd,
        )
    }
}
