package io.legado.app.core.dict.historyglue.merge

/**
 * 查词历史命中归并纯 JVM 内核：同一词条多次查询合并为一条，次数累加，最近时刻取晚，
 * 词面保首见，空白 / 全角空白折叠后再判同。
 *
 * 〔归并口径〕
 * 1. 词面归一：首尾空白裁掉，内部连续空白（半角空格 / 制表 / 换行 / 全角 U+3000）压成单个空格；
 *    归一后为空即判空白条目，剔入留痕、不占位；
 * 2. 同词面合并：折叠后文本相同的查询并为一条，`count` 逐次累加；
 * 3. 时刻口径：`firstSeenAt` 取各次最早，`lastSeenAt` 取各次最晚；时刻由入参带入，本件不读时钟；
 * 4. 词面保首见：展示词面与首见词面都取第一次出现时折叠后的写法，后续变体不改写；
 * 5. 输出次序：首见时刻升序，同刻按首见原始下标升序；稳定确定性，不引入随机 / 哈希次序。
 *
 * 〔边界〕输入空列表、全空白、`null` 词面均有显式口径，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不持可变状态，可并发调用。
 */
object HistoryMerger {

    /**
     * 归并入口：原始查询序列 → sealed 结论。
     *
     * @param queries 上游落库的单次查询序列；[HistoryQuery.originalIndex] 为回源下标
     * @return [MergeOutcome.Merged] 或 [MergeOutcome.Empty]
     */
    fun merge(queries: List<HistoryQuery>): MergeOutcome {
        if (queries.isEmpty()) {
            // 空输入直接落空态：给原因，不返空 list 让上层猜展示。
            return MergeOutcome.Empty(
                reason = "输入查询记录为空，无可归并词条",
                droppedBlanks = emptyList(),
            )
        }

        // 空白剔除：逐条折叠，归一后为空的条目进留痕清单，存活条目保留原始下标与时刻。
        val blanks = mutableListOf<BlankQuery>()
        val alive = mutableListOf<HistoryQuery>()
        for (q in queries) {
            val folded = foldBlank(q.rawWord)
            if (folded.isEmpty()) {
                blanks += BlankQuery(originalIndex = q.originalIndex, rawWord = q.rawWord)
            } else {
                alive += q.copy(rawWord = folded)
            }
        }

        if (alive.isEmpty()) {
            // 全空白兜底：空态照样带回完整空白留痕，便于上游核对脏数据。
            return MergeOutcome.Empty(
                reason = "全部查询词面折叠后为空白，已逐条剔入留痕",
                droppedBlanks = blanks.toList(),
            )
        }

        // 归并累加器：键为折叠词面；LinkedHashMap 保首见插入次序，供确定性排序使用。
        val merged = LinkedHashMap<String, Acc>()
        val duplicates = mutableListOf<MergedDuplicate>()
        for (q in alive) {
            val word = q.rawWord!!
            val prev = merged[word]
            if (prev == null) {
                // 首见：次数记 1，首见 / 最近时刻都取本次，词面保本次折叠写法。
                merged[word] = Acc(
                    word = word,
                    firstIndex = q.originalIndex,
                    firstSeenAt = q.queriedAt,
                    lastSeenAt = q.queriedAt,
                    count = 1,
                    firstSeenWord = word,
                )
            } else {
                // 重复：次数累加；时刻取早 / 取晚；首见词面与首见下标不动。
                duplicates += MergedDuplicate(
                    duplicateIndex = q.originalIndex,
                    keptIndex = prev.firstIndex,
                    mergedWord = word,
                )
                merged[word] = prev.copy(
                    count = prev.count + 1,
                    firstSeenAt = minOf(prev.firstSeenAt, q.queriedAt),
                    lastSeenAt = maxOf(prev.lastSeenAt, q.queriedAt),
                )
            }
        }

        // 确定性排序：首见时刻升序 → 同刻首见下标升序；不依赖哈希遍历次序。
        val entries = merged.values
            .sortedWith(compareBy({ it.firstSeenAt }, { it.firstIndex }))
            .map {
                MergedEntry(
                    word = it.word,
                    count = it.count,
                    firstSeenAt = it.firstSeenAt,
                    lastSeenAt = it.lastSeenAt,
                    firstSeenWord = it.firstSeenWord,
                )
            }

        return MergeOutcome.Merged(
            entries = entries,
            trace = Trace(
                droppedBlanks = blanks.toList(),
                duplicates = duplicates.toList(),
            ),
        )
    }

    /**
     * 空白折叠：`null` 按空串；半角 / 全角空白连续段压成单个空格，首尾裁掉。
     * 为什么只折空白：归并只认表层写法差异，不改写字义、不做繁简 / 全半角字母折叠（那是检索层职责）。
     */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        return raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
    }

    /** 归并过程中的累加态：仅本件内部使用，对外不暴露可变字段。 */
    private data class Acc(
        val word: String,
        val firstIndex: Int,
        val firstSeenAt: Long,
        val lastSeenAt: Long,
        val count: Int,
        val firstSeenWord: String,
    )
}
