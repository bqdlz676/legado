package io.legado.app.core.dictgroup.order

/**
 * 词典组内排序纯 JVM 内核：桶内条目稳定排序，同名按来源序，重复项保留首现。
 *
 * 〔排序口径〕
 * 1. 词面归一：空白折叠后为空的条目剔入留痕、不占位；
 * 2. 重复剔除：同词面 + 同来源标识判重复，首现保留，后到记 [DuplicateDropped] 剔除；
 * 3. 排序键：词面字典序升序 → 显式来源序位次（未列入者垫底）→ 来源优先级升序
 *    → 来源标识字典序 → 原始下标升序；全键确定性，等值保持输入首现次序；
 * 4. 空桶剔除：剔除空白 / 重复后无存活条目的桶不计入输出，计入 droppedEmptyBuckets；
 * 5. 桶次序：按组键字典序升序；本包不跨桶合并条目。
 *
 * 〔边界〕空输入、全空白、全重复、来源序清单为空 / 含未知来源均有显式口径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不读时钟、不持可变状态，可并发调用。
 */
object BucketOrderer {

    /**
     * 排序入口：多桶输入 → sealed 结论。
     *
     * @param buckets 待排序桶序列
     * @param sourceOrder 显式来源优先级序列；靠前先排；未列入的来源位次垫底
     */
    fun order(
        buckets: List<OrderBucketInput>,
        sourceOrder: List<String> = emptyList(),
    ): OrderOutcome {
        if (buckets.isEmpty()) {
            // 空输入直接落空态：给原因，不返空 list 让上层猜展示。
            return OrderOutcome.Empty(
                reason = "待排序桶序列为空，无可排序条目",
                droppedBlanks = emptyList(),
            )
        }

        val blanks = mutableListOf<BlankDropped>()
        val duplicates = mutableListOf<DuplicateDropped>()
        val orderedBuckets = mutableListOf<OrderedBucket>()
        var droppedEmptyBuckets = 0

        // 显式来源序位次表：位次小者排前；查表 O(1)，未列入返回垫底标记。
        val sourceRankIndex = sourceOrder.withIndex().associate { it.value to it.index }

        for (bucket in buckets) {
            // 空白剔除：逐条折叠，归一后为空的进留痕清单，存活条目保留原字段。
            val alive = mutableListOf<OrderItem>()
            for (item in bucket.items) {
                val folded = foldBlank(item.word)
                if (folded.isEmpty()) {
                    blanks += BlankDropped(originalIndex = item.originalIndex, rawWord = item.word)
                } else {
                    alive += item.copy(word = folded)
                }
            }

            // 重复剔除：键为词面 + 来源；首现留表，后到记痕并剔除，不覆盖首现释义。
            val seen = LinkedHashMap<String, OrderItem>()
            val bucketDuplicates = mutableListOf<DuplicateDropped>()
            for (item in alive) {
                val dedupKey = item.word + "" + item.sourceId
                val prev = seen[dedupKey]
                if (prev == null) {
                    seen[dedupKey] = item
                } else {
                    bucketDuplicates += DuplicateDropped(
                        duplicateIndex = item.originalIndex,
                        keptIndex = prev.originalIndex,
                        word = item.word!!,
                        sourceId = item.sourceId,
                    )
                }
            }
            duplicates += bucketDuplicates

            val entries = seen.values
                .sortedWith(
                    compareBy(
                        { it.word },
                        { sourceRankIndex[it.sourceId] ?: Int.MAX_VALUE },
                        { it.sourceRank },
                        { it.sourceId },
                        { it.originalIndex },
                    ),
                )
                .map { OrderedEntry(it.originalIndex, it.word!!, it.sourceId, it.sourceRank) }

            if (entries.isEmpty()) {
                // 空桶剔除：剔完无存活条目不进输出，计数留痕。
                droppedEmptyBuckets += 1
            } else {
                orderedBuckets += OrderedBucket(bucket.groupKey, entries)
            }
        }

        if (orderedBuckets.isEmpty()) {
            // 全空兜底：桶都被剔空，空态带回空白留痕；重复分量不进空态回执，由画像累计口径承接。
            return OrderOutcome.Empty(
                reason = "全部桶剔除空白与重复后无存活条目",
                droppedBlanks = blanks.toList(),
            )
        }

        // 桶次序：组键字典序升序；确定性，不依赖输入次序之外的因素。
        orderedBuckets.sortBy { it.groupKey }

        return OrderOutcome.Ordered(
            buckets = orderedBuckets.toList(),
            trace = Trace(
                droppedBlanks = blanks.toList(),
                duplicates = duplicates.toList(),
                entryCount = orderedBuckets.sumOf { it.entries.size },
                droppedEmptyBuckets = droppedEmptyBuckets,
            ),
        )
    }

    /**
     * 空白折叠：null 按空串；半角 / 全角空白连续段压成单个空格，首尾裁掉。
     * 为什么只折空白：排序只认表层写法差异，不改写字义、不做繁简折叠。
     */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        return raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
    }
}
