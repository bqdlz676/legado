package io.legado.app.core.dict.historyglue.evict

import io.legado.app.core.text.order.LabelOrder

/**
 * 查词历史淘汰与召回纯 JVM 内核：容量上限 LRU 汰除，同刻确定性汰除，
 * 被汰词保留触发词供下次召回，容量 ≤0 全汰不崩。
 *
 * 〔汰除口径〕
 * 1. LRU：最近时刻 [HistorySlot.lastSeenAt] 越新越优先保留；超容量的旧词汰出；
 * 2. 同刻确定性：最近时刻相同 → 词频高者保留；词频再同 → 词面字典序靠前保留；
 *    次序全部固定，不依赖哈希 / 随机，同输入两次汰除结论一致；
 * 3. 召回种子：每条被汰槽位转 [EvictedSeed]，`trigger` 即被汰词面，供下次检索召回；
 * 4. 容量边界：`capacity <= 0` 走 [EvictOutcome.Cleared] 全汰态，全部转种子，不抛异常；
 * 5. 空白口径：词面折叠后为空白的槽位剔入留痕、不参与排序。
 *
 * 纯函数、不可变：不联网、不读时钟、不持可变状态，可并发调用。
 */
object Evictor {

    /**
     * 汰除入口。
     *
     * @param slots 历史槽位序列
     * @param capacity 保留条数上限；非正按全汰处理
     * @return [EvictOutcome.Kept] / [EvictOutcome.Cleared] / [EvictOutcome.Empty]
     */
    fun evict(slots: List<HistorySlot>, capacity: Int): EvictOutcome {
        if (slots.isEmpty()) {
            // 空表兜底：空历史态，不返空 list 让上层猜展示。
            return EvictOutcome.Empty(
                reason = "历史槽位为空，无词可汰",
                droppedBlanks = emptyList(),
            )
        }

        if (capacity <= 0) {
            // 容量非正：全汰不崩，逐条转召回种子；原始容量留痕便于识别配置异常。
            val seeds = slots.map { it.toSeed() }
            return EvictOutcome.Cleared(
                reason = "容量上限非正，全部历史词汰出并留召回种子",
                evicted = seeds,
                requestedCapacity = capacity,
            )
        }

        // 空白槽位剔除：折叠后为空进留痕，存活槽位保留折叠词面。
        val blanks = mutableListOf<BlankSlot>()
        val alive = mutableListOf<HistorySlot>()
        slots.forEachIndexed { index, slot ->
            val folded = foldBlank(slot.word)
            if (folded.isEmpty()) {
                blanks += BlankSlot(originalIndex = index, rawWord = slot.word)
            } else {
                alive += slot.copy(word = folded)
            }
        }

        if (alive.isEmpty()) {
            // 全空白兜底：空态照样带回完整空白留痕。
            return EvictOutcome.Empty(
                reason = "全部槽位词面折叠后为空白，已剔入留痕",
                droppedBlanks = blanks.toList(),
            )
        }

        // 确定性排序：时刻降序 → 词频降序 → 字典序升序；保留前缀，后缀汰出。
        val ranked = alive.sortedWith(
            compareByDescending<HistorySlot> { it.lastSeenAt }
                .thenByDescending { it.frequency }
                .thenComparator { a, b -> LabelOrder.compare(a.word, b.word) },
        )
        val kept = ranked.take(capacity)
        val evicted = ranked.drop(capacity).map { it.toSeed() }

        return EvictOutcome.Kept(
            kept = kept,
            evicted = evicted,
            capacity = capacity,
            trace = Trace(
                evicted = evicted,
                droppedBlanks = blanks.toList(),
            ),
        )
    }

    /** 槽位转召回种子：触发词取词面本身，下次召回凭它回捞。 */
    private fun HistorySlot.toSeed(): EvictedSeed =
        EvictedSeed(word = word, lastSeenAt = lastSeenAt, frequency = frequency, trigger = word)

    /** 空白折叠：半角 / 全角空白连续段压单空格并首尾裁掉；包内独立实现不跨包引用。 */
    private fun foldBlank(raw: String): String =
        raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
}
