package io.legado.app.core.dict.entry.lookup

/**
 * 字典条目检索纯 JVM 内核：按字 / 词做精确与前缀命中，同词面跨字典合并来源；
 * 无命中时给同首字近词建议并留痕，不编造释义。
 *
 * 〔命中口径〕
 * 1. 词面归一：首尾空白裁掉，内部连续空白（半角空格 / 制表 / 换行 / 全角 U+3000）压成单个空格；
 *    归一后为空的语料条目剔入留痕、不占位；
 * 2. 精确命中：归一后词面与查询全等；前缀命中：词面以查询开头且非全等；
 * 3. 跨字典合并：同词面多条记录并为一条，字典标识首见顺序去重，释义按对齐次序回传；
 * 4. 条目次序：精确组在前、前缀组在后；组内按组内最小来源优先级升序 → 词面字典序升序，
 *    稳定确定性，不依赖哈希遍历次序与调用次序之外的随机因素；
 * 5. 近词兜底：精确 / 前缀均为空时，取与查询同首字的词面，按词长升序 → 字典序升序，
 *    截断到 [nearLimit]；建议来源标记 `sameFirstChar` 留痕。
 *
 * 〔边界〕查询空白、语料全空白、无候选、近词上限越界均有显式口径，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不读时钟、不持可变状态，可并发调用。
 */
object DictionaryLookup {

    /** 近词建议默认条数；[nearLimit] ≤0 时回落到本值。集中一处，改口径只改这里。 */
    const val DEFAULT_NEAR_LIMIT: Int = 8

    /** 近词建议条数硬上限；[nearLimit] 超本值钳到本值，防止兜底清单过长挤占展示。 */
    const val MAX_NEAR_LIMIT: Int = 20

    /**
     * 检索入口：语料记录 + 查询请求 → sealed 结论。
     *
     * @param records 上游字典落成的语料序列
     * @param query 检索请求；词面归一与空白剔除在本件内完成
     * @param nearLimit 近词建议条数上限；≤0 取 [DEFAULT_NEAR_LIMIT]，超 [MAX_NEAR_LIMIT] 钳上限
     * @return [LookupOutcome.Hit] / [LookupOutcome.Suggested] / [LookupOutcome.Empty]
     */
    fun lookup(
        records: List<DictRecord>,
        query: LookupQuery,
        nearLimit: Int = DEFAULT_NEAR_LIMIT,
    ): LookupOutcome {
        val foldedQuery = foldBlank(query.rawWord)
        if (foldedQuery.isEmpty()) {
            // 空白查询直接落空态：记录原始下标与原文，不把全表当前缀命中。
            return LookupOutcome.Empty(
                reason = "查询词面折叠后为空白，无可检索内容",
                droppedBlanks = listOf(BlankDropped(query.originalIndex, query.rawWord)),
            )
        }

        // 空白剔除：逐条折叠，归一后为空的语料进留痕清单，存活条目保留来源与释义。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<DictRecord>()
        for (r in records) {
            val folded = foldBlank(r.word)
            if (folded.isEmpty()) {
                blanks += BlankDropped(originalIndex = r.originalIndex, rawWord = r.word)
            } else {
                alive += r.copy(word = folded)
            }
        }

        // 精确 / 前缀分流：全等归精确，开头匹配归前缀，互斥不重复计数。
        val exact = alive.filter { it.word == foldedQuery }
        val prefix = alive.filter {
            val w = it.word ?: return@filter false
            w != foldedQuery && w.startsWith(foldedQuery)
        }

        if (exact.isNotEmpty() || prefix.isNotEmpty()) {
            val exactEntries = exact
                .groupByWord(exact = true, prefixOf = null)
                .sortedWith(compareBy({ it.minSourceRank }, { it.word }))
                .map { it.toHit() }
            val prefixEntries = prefix
                .groupByWord(exact = false, prefixOf = foldedQuery)
                .sortedWith(compareBy({ it.minSourceRank }, { it.word }))
                .map { it.toHit() }
            return LookupOutcome.Hit(
                entries = exactEntries + prefixEntries,
                trace = Trace(
                    droppedBlanks = blanks.toList(),
                    exactCount = exactEntries.size,
                    prefixCount = prefixEntries.size,
                    nearCount = 0,
                ),
            )
        }

        // 近词兜底：同首字候选；查询至少一个字符（空白已在前面拦截），first() 安全。
        val limit = clampNearLimit(nearLimit)
        val firstChar = foldedQuery.first()
        val near = alive.filter {
            val w = it.word ?: return@filter false
            w.first() == firstChar
        }
            .groupByWord(exact = false, prefixOf = null)
            .sortedWith(compareBy({ it.word.length }, { it.word }))
            .take(limit)
            .map {
                NearSuggest(
                    word = it.word,
                    dictIds = it.sources,
                    reason = "sameFirstChar",
                )
            }

        if (near.isNotEmpty()) {
            return LookupOutcome.Suggested(
                suggestions = near,
                trace = Trace(
                    droppedBlanks = blanks.toList(),
                    exactCount = 0,
                    prefixCount = 0,
                    nearCount = near.size,
                ),
            )
        }

        // 全空兜底：语料剔完空白后无任何候选，空态照样带回空白留痕，便于上游核对脏数据。
        return LookupOutcome.Empty(
            reason = "语料中无精确、前缀或同首字候选",
            droppedBlanks = blanks.toList(),
        )
    }

    /** 近词上限钳制：≤0 回落默认值，超硬上限钳上限；保证兜底条数永远在确定区间内。 */
    private fun clampNearLimit(nearLimit: Int): Int = when {
        nearLimit <= 0 -> DEFAULT_NEAR_LIMIT
        nearLimit > MAX_NEAR_LIMIT -> MAX_NEAR_LIMIT
        else -> nearLimit
    }

    /** 词面折叠：`null` 按空串；半角 / 全角空白连续段压成单个空格，首尾裁掉。 */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        return raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
    }

    /** 分组中间态：同词面记录聚合，命中标记与排序键随构造带出，不持外层可变映射。 */
    private data class Group(
        val word: String,
        val records: List<DictRecord>,
        val sources: List<String>,
        val minSourceRank: Int,
        val exact: Boolean,
        val prefixOf: String?,
    )

    /** 按词面分组：字典标识首见顺序去重；组内最小来源优先级作为确定性排序键。 */
    private fun List<DictRecord>.groupByWord(exact: Boolean, prefixOf: String?): List<Group> {
        val byWord = LinkedHashMap<String, MutableList<DictRecord>>()
        for (r in this) {
            val word = r.word ?: continue
            byWord.getOrPut(word) { mutableListOf() } += r
        }
        return byWord.map { (word, rs) ->
            val sources = mutableListOf<String>()
            for (r in rs) {
                if (r.dictId !in sources) sources += r.dictId
            }
            Group(
                word = word,
                records = rs,
                sources = sources.toList(),
                minSourceRank = rs.minOf { it.sourceRank },
                exact = exact,
                prefixOf = prefixOf,
            )
        }
    }

    /** 分组转命中条目：释义与去重后的来源按首见次序对齐；同字典重复出现保留首条释义。 */
    private fun Group.toHit(): LookupHit {
        val texts = sources.map { dictId ->
            records.first { it.dictId == dictId }.text
        }
        return LookupHit(
            word = word,
            sources = sources,
            exact = exact,
            prefixOf = prefixOf,
            texts = texts,
        )
    }
}
