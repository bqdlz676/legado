package io.legado.app.core.searchexpand.synonym

/**
 * 同义词扩展纯 JVM 内核：先做繁简 / 异体字折叠归一，再挂接内置同义词别名；
 * 别名按上限截断并留痕，不读外部词表文件、不联网、不持可变状态。
 *
 * 〔扩展口径〕
 * 1. 词面归一：首尾空白裁掉，内部连续空白（半角空格 / 制表 / 换行 / 全角 U+3000）压成单个空格；
 *    归一后为空的词面剔入留痕、不占位；
 * 2. 繁简 / 异体折叠：逐字查内置小样本折叠表，命中字替换为归一形；任一字符被替换即记 `folded`；
 * 3. 同义词挂接：归一后主词面查内置同义词表，别名首见顺序去重，主词面自身不进别名清单；
 * 4. 上限截断：每条词面别名超过 [expandLimit] 时按表内次序截断，丢弃条数计入留痕；
 * 5. 条目次序：按原始下标升序，稳定确定性，不依赖哈希遍历次序与调用次序之外的随机因素。
 *
 * 〔边界〕空输入、全空白、上限 ≤0 / 越界均有显式口径，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；可并发调用。
 */
object SynonymExpander {

    /** 别名默认条数；[expandLimit] ≤0 时回落到本值。集中一处，改口径只改这里。 */
    const val DEFAULT_EXPAND_LIMIT: Int = 6

    /** 别名条数硬上限；[expandLimit] 超本值钳到本值，防止单条扩展清单过长挤占检索展示。 */
    const val MAX_EXPAND_LIMIT: Int = 12

    /**
     * 繁简 / 异体小样本折叠表：键为待折叠字，值为归一后字；内置常量，不读外部词表文件。
     * 样本只覆盖单测与演示口径，真实大表由上层语料层注入，本包不承担全量字表。
     */
    private val FOLD_MAP: Map<Char, Char> = mapOf(
        '書' to '书',
        '國' to '国',
        '夢' to '梦',
        '學' to '学',
        '羣' to '群',
        '寳' to '宝',
    )

    /**
     * 同义词小样本表：键为归一后主词面，值为别名序列；内置常量，样本只覆盖演示与单测口径。
     * 别名次序即表内书写次序，截断与去重都按此次序，保证结论可复现。
     */
    private val SYNONYM_MAP: Map<String, List<String>> = mapOf(
        "书" to listOf("书籍", "书本"),
        "群" to listOf("群体"),
        "梦" to listOf("梦境", "梦乡"),
    )

    /**
     * 扩展入口：待扩展词面序列 → sealed 结论。
     *
     * @param terms 上游字典 / 历史落成的词面序列
     * @param expandLimit 单条别名条数上限；≤0 取 [DEFAULT_EXPAND_LIMIT]，超 [MAX_EXPAND_LIMIT] 钳上限
     * @return [SynonymOutcome.Expanded] / [SynonymOutcome.Empty]
     */
    fun expand(
        terms: List<SynonymTerm>,
        expandLimit: Int = DEFAULT_EXPAND_LIMIT,
    ): SynonymOutcome {
        if (terms.isEmpty()) {
            // 空输入直接落空态：无空白可剔，留痕清单为空，避免上层误判为全空白脏数据。
            return SynonymOutcome.Empty(
                reason = "输入序列为空，无可扩展词面",
                droppedBlanks = emptyList(),
            )
        }

        // 空白剔除：逐条折叠，归一后为空的进留痕清单，存活条目保留原始下标与来源标记。
        val blanks = mutableListOf<DroppedBlank>()
        val alive = mutableListOf<SynonymTerm>()
        for (t in terms) {
            val folded = foldBlank(t.surface)
            if (folded.isEmpty()) {
                blanks += DroppedBlank(originalIndex = t.originalIndex, rawSurface = t.surface)
            } else {
                alive += t.copy(surface = folded)
            }
        }

        if (alive.isEmpty()) {
            // 全空白兜底：照样带回完整留痕，便于上游核对脏数据。
            return SynonymOutcome.Empty(
                reason = "词面折叠后全部为空白，无可扩展内容",
                droppedBlanks = blanks.toList(),
            )
        }

        val limit = clampLimit(expandLimit)
        val variants = mutableListOf<ExpandedVariant>()
        var foldedCount = 0
        var synonymCount = 0
        var exactCount = 0
        var truncatedCount = 0

        // 存活条目按原始下标升序处理；输入次序本身即确定性次序，重排后凭 originalIndex 回源。
        for (t in alive.sortedBy { it.originalIndex }) {
            val (normalized, changed) = foldChars(t.surface!!)
            val reasons = mutableListOf<String>()
            if (changed) reasons += "folded"

            // 同义词挂接：别名首见顺序去重，主词面自身不进别名；与折叠前形体不重复挂接。
            val rawAliases = SYNONYM_MAP[normalized].orEmpty()
            val aliases = mutableListOf<String>()
            for (alias in rawAliases) {
                if (alias != normalized && alias !in aliases) aliases += alias
            }
            if (aliases.isNotEmpty()) reasons += "synonym" else reasons += "exact"

            // 上限截断：超出部分丢弃并逐条留痕；截断只影响别名，不动主词面。
            val removed = (aliases.size - limit).coerceAtLeast(0)
            truncatedCount += removed
            val keptAliases = if (aliases.size > limit) aliases.take(limit) else aliases.toList()

            if (changed) foldedCount += 1
            if (aliases.isNotEmpty()) synonymCount += 1 else exactCount += 1

            variants += ExpandedVariant(
                normalized = normalized,
                aliases = keptAliases,
                reasons = reasons.toList(),
            )
        }

        return SynonymOutcome.Expanded(
            variants = variants.toList(),
            trace = Trace(
                droppedBlanks = blanks.toList(),
                exactCount = exactCount,
                foldedCount = foldedCount,
                synonymCount = synonymCount,
                truncatedCount = truncatedCount,
            ),
        )
    }

    /** 别名上限钳制：≤0 回落默认值，超硬上限钳上限；保证单条别名数永远在确定区间内。 */
    private fun clampLimit(expandLimit: Int): Int = when {
        expandLimit <= 0 -> DEFAULT_EXPAND_LIMIT
        expandLimit > MAX_EXPAND_LIMIT -> MAX_EXPAND_LIMIT
        else -> expandLimit
    }

    /** 词面空白折叠：`null` 按空串；半角 / 全角空白连续段压成单个空格，首尾裁掉。 */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        return raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
    }

    /**
     * 逐字折叠繁简 / 异体；返回归一形与是否发生替换。
     * 未命中折叠表的字符原样保留，保证非样本字不被误改。
     */
    private fun foldChars(raw: String): Pair<String, Boolean> {
        val builder = StringBuilder(raw.length)
        var changed = false
        for (ch in raw) {
            val mapped = FOLD_MAP[ch]
            if (mapped != null) {
                builder.append(mapped)
                changed = true
            } else {
                builder.append(ch)
            }
        }
        return builder.toString() to changed
    }
}
