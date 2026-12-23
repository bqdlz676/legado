package io.legado.app.core.dict.entry.sense

/**
 * 义项三段排序纯 JVM 内核：词性 → 常用度 → 来源优先级，同分按下标确定性兜底；
 * 归一去重保首条，剔除与去重逐条留痕、可回源原始下标。
 *
 * 〔排序口径〕
 * 1. 第一段词性：[SensePos.rank] 升序（名 → 动 → 形 → 副 → 其他 / 未知）；
 * 2. 第二段常用度：同词性内频率降序；负值频率先钳 0，脏数据不把常用义压到末位；
 * 3. 第三段来源优先级：同词性同频率时来源码升序；负值钳 `Int.MAX_VALUE` 视同最低；
 * 4. 同分确定性：三段键全同则按原始下标升序，保证同输入两次调用次序逐字段一致；
 * 5. 归一去重：文本归一后相同的义项只保首现者，其余进留痕清单，不静默丢。
 *
 * 〔边界〕空列表、全空白、`null` 文本 / 词性、负频率 / 负来源码均有显式口径，
 * 不留空白态与崩溃路径。纯函数、不可变；不联网、不读时钟、不持可变状态，可并发调用。
 */
object SenseOrderer {

    /**
     * 排序入口：原始义项序列 → sealed 结论。
     *
     * @param items 上游字典件落成的原始义项；[SenseItem.originalIndex] 为回源下标
     * @return [SenseOrderOutcome.Ordered] 或 [SenseOrderOutcome.Empty]
     */
    fun order(items: List<SenseItem>): SenseOrderOutcome {
        if (items.isEmpty()) {
            // 空输入直接落空态：给原因，不返空 list 让上层猜展示。
            return SenseOrderOutcome.Empty(
                reason = "输入义项列表为空，无义项可排",
                droppedBlanks = emptyList(),
            )
        }

        // 空白剔除：逐条归一，归一后为空的条目不占位，逐条理入留痕。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<Normalized>()
        for (item in items) {
            val normalized = normalizeText(item.text)
            if (normalized.isEmpty()) {
                blanks += BlankDropped(originalIndex = item.originalIndex, rawText = item.text)
            } else {
                alive += Normalized(
                    originalIndex = item.originalIndex,
                    text = normalized,
                    pos = SensePos.fromTag(item.posTag),
                    frequency = maxOf(0, item.frequency),
                    sourceRank = if (item.sourceRank < 0) Int.MAX_VALUE else item.sourceRank,
                )
            }
        }

        if (alive.isEmpty()) {
            // 全空白兜底：空态照样带回完整空白留痕，便于上游核对脏数据。
            return SenseOrderOutcome.Empty(
                reason = "全部义项文本归一后为空白，已逐条剔入留痕",
                droppedBlanks = blanks.toList(),
            )
        }

        // 归一去重：同文本保首现者；被去重条目连同保留下标进留痕，可回源比对。
        val dedupTrace = mutableListOf<DedupDropped>()
        val winners = LinkedHashMap<String, Normalized>()
        for (sense in alive) {
            val kept = winners[sense.text]
            if (kept == null) {
                winners[sense.text] = sense
            } else {
                dedupTrace += DedupDropped(
                    duplicateIndex = sense.originalIndex,
                    keptIndex = kept.originalIndex,
                    normalizedText = sense.text,
                )
                // 保首条：重复出现者不覆盖先到者的档位 / 频率 / 来源。
            }
        }

        // 三段排序 + 下标兜底：词性升序 → 频率降序 → 来源码升序 → 原始下标升序。
        val sorted = winners.values.sortedWith(
            compareBy<Normalized>({ it.pos.rank }, { -it.frequency }, { it.sourceRank }, { it.originalIndex }),
        )

        val senses = sorted.map {
            OrderedSense(
                originalIndex = it.originalIndex,
                text = it.text,
                pos = it.pos,
                frequency = it.frequency,
                sourceRank = it.sourceRank,
            )
        }

        return SenseOrderOutcome.Ordered(
            senses = senses,
            trace = Trace(
                droppedBlanks = blanks.toList(),
                deduplicated = dedupTrace.toList(),
            ),
        )
    }

    /**
     * 文本归一：首尾空白裁掉、内部连续空白压成单个空格；`null` 按空串处理。
     * 为什么只折空白：去重只认表层写法差异，不改写字义、不做繁简 / 全半角折叠（那是检索层职责）。
     */
    private fun normalizeText(raw: String?): String {
        if (raw == null) return ""
        return raw.trim().replace(Regex("\\s+"), " ")
    }

    /** 排序过程中的中间形态：文本已归一、脏值已钳制，仅本件内部使用。 */
    private data class Normalized(
        val originalIndex: Int,
        val text: String,
        val pos: SensePos,
        val frequency: Int,
        val sourceRank: Int,
    )
}
