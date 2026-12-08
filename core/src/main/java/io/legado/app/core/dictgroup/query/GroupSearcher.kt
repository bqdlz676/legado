package io.legado.app.core.dictgroup.query

/**
 * 跨组检索纯 JVM 内核：在已分组候选上做精确 / 前缀检索，同词面跨组跨来源合并去重，
 * 回传命中组标记；不编造释义，不读系统钟。
 *
 * 〔检索口径〕
 * 1. 词面归一：首尾空白裁掉，内部连续空白（半角 / 制表 / 换行 / 全角 U+3000）压成单个空格；
 *    归一后为空的候选剔入留痕、不占位；
 * 2. 命中分流：词面与查询全等为精确；以查询开头且非全等为前缀；两类互斥不重复计数；
 * 3. 跨组合并：同词面多条候选并为一条，来源标识、分组键各自首见顺序去重，释义按来源对齐；
 * 4. 结果次序：精确组在前、前缀组在后；组内按最小来源优先级升序 → 词面字典序升序，确定性；
 * 5. 命中组标记：统计每个分组键覆盖的合并后条目数，组键按首见顺序回传，供上层角标高亮。
 *
 * 〔边界〕空白查询、候选全空白、无命中、前缀检索关闭均有显式口径，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不持可变状态，可并发调用。
 */
object GroupSearcher {

    /** 前缀检索默认开关；关闭后只出精确命中。 */
    const val DEFAULT_PREFIX_ENABLED: Boolean = true

    /**
     * 检索入口：分组候选 + 查询请求 → sealed 结论。
     *
     * @param candidates 分组后的候选序列
     * @param query 检索请求；词面归一与空白剔除在本件内完成
     * @param prefixEnabled `false` 时关闭前缀命中，仅保留精确命中
     */
    fun search(
        candidates: List<QueryCandidate>,
        query: GroupQuery,
        prefixEnabled: Boolean = DEFAULT_PREFIX_ENABLED,
    ): QueryOutcome {
        val foldedQuery = foldBlank(query.rawWord)
        if (foldedQuery.isEmpty()) {
            // 空白查询直接落空态：记录原始下标与原文，不把全当前缀命中。
            return QueryOutcome.Empty(
                reason = "查询词面折叠后为空白，无可检索内容",
                droppedBlanks = listOf(BlankDropped(query.originalIndex, query.rawWord)),
            )
        }

        // 空白剔除：逐条折叠，归一后为空的候选进留痕清单，存活候选保留原字段。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<QueryCandidate>()
        for (c in candidates) {
            val folded = foldBlank(c.word)
            if (folded.isEmpty()) {
                blanks += BlankDropped(originalIndex = c.originalIndex, rawWord = c.word)
            } else {
                alive += c.copy(word = folded)
            }
        }

        val exact = alive.filter { it.word == foldedQuery }
        val prefix = if (prefixEnabled) {
            alive.filter {
                val w = it.word ?: return@filter false
                w != foldedQuery && w.startsWith(foldedQuery)
            }
        } else {
            // 前缀关闭：前缀候选不计入，避免双重命中。
            emptyList()
        }

        if (exact.isEmpty() && prefix.isEmpty()) {
            // 无命中兜底：空态照样带回空白留痕，便于上游核对脏数据。
            return QueryOutcome.Empty(
                reason = "候选中无精确或前缀命中",
                droppedBlanks = blanks.toList(),
            )
        }

        val exactMatches = mergeByWord(exact, exact = true)
        val prefixMatches = mergeByWord(prefix, exact = false)
        val matches = exactMatches + prefixMatches

        // 命中组标记：按组键统计合并后命中数，组键首见顺序；计数只计合并条目，不计来源条数。
        val markOrder = mutableListOf<String>()
        val markCount = LinkedHashMap<String, Int>()
        for (m in matches) {
            for (groupKey in m.groupKeys) {
                if (groupKey !in markOrder) markOrder += groupKey
                markCount[groupKey] = (markCount[groupKey] ?: 0) + 1
            }
        }
        val marks = markOrder.map { GroupMark(groupKey = it, hitCount = markCount.getValue(it)) }

        return QueryOutcome.Matched(
            matches = matches,
            trace = Trace(
                droppedBlanks = blanks.toList(),
                exactCount = exactMatches.size,
                prefixCount = prefixMatches.size,
                markedGroups = marks,
            ),
        )
    }

    /** 按词面合并：来源 / 组键首见去重，释义与来源对齐；排序取最小来源优先级 → 词面字典序。 */
    private fun mergeByWord(records: List<QueryCandidate>, exact: Boolean): List<HitMatch> {
        val byWord = LinkedHashMap<String, MutableList<QueryCandidate>>()
        for (r in records) {
            val word = r.word ?: continue
            byWord.getOrPut(word) { mutableListOf() } += r
        }
        val merged = byWord.map { (word, rs) ->
            val sources = mutableListOf<String>()
            val groupKeys = mutableListOf<String>()
            for (r in rs) {
                if (r.sourceId !in sources) sources += r.sourceId
                if (r.groupKey !in groupKeys) groupKeys += r.groupKey
            }
            val texts = sources.map { sid -> rs.first { it.sourceId == sid }.text }
            Intermediate(
                word = word,
                sources = sources.toList(),
                groupKeys = groupKeys.toList(),
                exact = exact,
                texts = texts,
                minRank = rs.minOf { it.sourceRank },
            )
        }
        return merged
            .sortedWith(compareBy({ it.minRank }, { it.word }))
            .map { it.toMatch() }
    }

    /** 合并中间态：排序键随构造带出，对外不暴露可变字段。 */
    private data class Intermediate(
        val word: String,
        val sources: List<String>,
        val groupKeys: List<String>,
        val exact: Boolean,
        val texts: List<String>,
        val minRank: Int,
    ) {
        /** 中间态转对外命中条目；快照不可变，上层改不动合并内部表。 */
        fun toMatch(): HitMatch = HitMatch(word, sources, groupKeys, exact, texts)
    }

    /**
     * 空白折叠：null 按空串；半角 / 全角空白连续段压成单个空格，首尾裁掉。
     * 为什么只折空白：检索只认表层写法差异，不做繁简 / 全半角归一（那是词典归一层职责）。
     */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        return raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
    }
}
