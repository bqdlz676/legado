package io.legado.app.core.dictgroup.grouping

/**
 * 词典分组纯 JVM 内核：首字母 / 部首 / 来源三策略分桶，支持混合策略优先级链；
 * 空组剔除，未归类条目进兜底桶，空白条目剔入留痕。
 *
 * 〔分组口径〕
 * 1. 词面归一：首尾空白裁掉，内部连续空白（半角空格 / 制表 / 换行 / 全角 U+3000）压成单个空格；
 *    归一后为空的语料剔入留痕、不占位；
 * 2. 单策略归类：BY_FIRST_CHAR 取折叠词面首字符（拉丁字母归一大写）；BY_RADICAL 取折叠部首；
 *    BY_SOURCE 取折叠来源标识；归类键为空判本条不可归类；
 * 3. 混合优先级：按 [MixedStrategy.ordered] 顺序逐条尝试，首个非空键策略定桶；
 *    复合键带策略前缀，避免不同策略产出同键撞名，展示标签保留原键；
 * 4. 空组剔除：调用方给候选键清单时，无成员的候选桶不计入输出并计入 droppedEmptyGroups；
 *    引擎自建桶只收存活条目，永不发出空桶；
 * 5. 桶次序：普通桶按键字典序升序，兜底桶恒末位；桶内条目保输入首见次序，确定性不依赖哈希遍历。
 *
 * 〔边界〕空输入、全空白、null 词面、部首 / 来源缺失、混合链为空均有显式口径，不留空白态与崩溃路径。
 * 纯函数、不可变：同一输入两次调用结论逐字段一致；不联网、不读时钟、不持可变状态，可并发调用。
 */
object DictGrouper {

    /** 兜底桶键：全策略不可归类的条目落此桶；前缀 `__` 避免与真实字 / 部首 / 来源撞键。 */
    const val FALLBACK_KEY: String = "__other__"

    /** 兜底桶展示标签。 */
    const val FALLBACK_LABEL: String = "未归类"

    /**
     * 单策略分组入口。
     *
     * @param records 上游落成的语料序列
     * @param strategy 归类策略
     * @param candidateKeys 候选桶键清单；非空时无成员的候选桶被剔除并留痕，可空
     * @return [GroupOutcome.Grouped] / [GroupOutcome.Empty]
     */
    fun group(
        records: List<GroupRecord>,
        strategy: GroupStrategy,
        candidateKeys: List<String> = emptyList(),
    ): GroupOutcome = groupInternal(records, candidateKeys) { record ->
        classifySingle(strategy, record)?.let { Keyed(key = it, label = it, strategy = strategy) }
    }

    /**
     * 混合策略分组入口：按优先级链首条可归类策略定桶。
     *
     * @param records 上游落成的语料序列
     * @param mixed 优先级策略链
     * @param candidateKeys 候选桶键清单，口径同 [group]
     */
    fun groupMixed(
        records: List<GroupRecord>,
        mixed: MixedStrategy,
        candidateKeys: List<String> = emptyList(),
    ): GroupOutcome = groupInternal(records, candidateKeys) { record ->
        mixed.ordered.firstNotNullOfOrNull { strategy ->
            classifySingle(strategy, record)?.let { raw ->
                Keyed(key = "${strategy.name}::$raw", label = raw, strategy = strategy)
            }
        }
    }

    // ---- 内部实现 ----

    /** 归类中间态：复合键 + 展示标签 + 命中策略；仅本件内部使用。 */
    private data class Keyed(val key: String, val label: String, val strategy: GroupStrategy)

    /** 分组主流程：空白剔除 → 归类入桶 → 空组剔除 → 确定性排序出桶。 */
    private fun groupInternal(
        records: List<GroupRecord>,
        candidateKeys: List<String>,
        classify: (GroupRecord) -> Keyed?,
    ): GroupOutcome {
        if (records.isEmpty()) {
            // 空输入直接落空态：给原因，不返空 list 让上层猜展示。
            return GroupOutcome.Empty(
                reason = "输入语料为空，无可分组条目",
                droppedBlanks = emptyList(),
            )
        }

        // 空白剔除：逐条折叠词面，归一后为空的进留痕清单，存活条目保留原字段。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<GroupRecord>()
        for (r in records) {
            if (foldBlank(r.word).isEmpty()) {
                blanks += BlankDropped(originalIndex = r.originalIndex, rawWord = r.word)
            } else {
                alive += r
            }
        }

        if (alive.isEmpty()) {
            // 全空白兜底：空态照样带回完整留痕，便于上游核对脏数据。
            return GroupOutcome.Empty(
                reason = "全部语料词面折叠后为空白，已逐条剔入留痕",
                droppedBlanks = blanks.toList(),
            )
        }

        // 入桶累加器：复合键 → 条目；LinkedHashMap 保首见插入次序，排序前的确定性基础。
        val buckets = LinkedHashMap<String, MutableList<GroupRecord>>()
        val bucketLabel = LinkedHashMap<String, String>()
        val bucketStrategy = LinkedHashMap<String, GroupStrategy?>()
        var unclassified = 0
        for (r in alive) {
            val keyed = classify(r)
            if (keyed == null) {
                // 全策略不可归类：进兜底桶，条目不丢；策略记 null 供上层区分。
                unclassified += 1
                buckets.getOrPut(FALLBACK_KEY) { mutableListOf() } += r
                bucketLabel.putIfAbsent(FALLBACK_KEY, FALLBACK_LABEL)
                bucketStrategy.putIfAbsent(FALLBACK_KEY, null)
            } else {
                buckets.getOrPut(keyed.key) { mutableListOf() } += r
                bucketLabel.putIfAbsent(keyed.key, keyed.label)
                bucketStrategy.putIfAbsent(keyed.key, keyed.strategy)
            }
        }

        // 空组剔除：候选键清单中无成员的桶不计入输出；自建桶天然非空，无需再滤。
        val candidateSet = candidateKeys.toSet()
        val droppedEmptyGroups = if (candidateSet.isEmpty()) {
            0
        } else {
            candidateSet.count { it !in buckets }
        }

        // 确定性出桶：普通桶按键字典序升序，兜底桶恒末位；标签与策略随桶带出。
        val orderedKeys = buckets.keys
            .filter { it != FALLBACK_KEY }
            .sorted() + if (FALLBACK_KEY in buckets) listOf(FALLBACK_KEY) else emptyList()

        val resultBuckets = orderedKeys.map { key ->
            GroupBucket(
                key = key,
                label = bucketLabel.getValue(key),
                strategy = bucketStrategy[key],
                entries = buckets.getValue(key).toList(),
            )
        }

        return GroupOutcome.Grouped(
            buckets = resultBuckets,
            trace = Trace(
                droppedBlanks = blanks.toList(),
                groupCount = resultBuckets.size,
                droppedEmptyGroups = droppedEmptyGroups,
                unclassifiedCount = unclassified,
            ),
        )
    }

    /** 单策略归类：返回非空归类键；键不可得返回 null，交上层兜底桶。 */
    private fun classifySingle(strategy: GroupStrategy, record: GroupRecord): String? = when (strategy) {
        GroupStrategy.BY_FIRST_CHAR -> {
            val word = foldBlank(record.word)
            // 词面至少一个字符（空白已在主流程剔除）；小写拉丁字母归一大写，其余字符原样。
            val first = word.firstOrNull() ?: return null
            if (first.isLowerCase()) first.uppercaseChar().toString() else first.toString()
        }
        GroupStrategy.BY_RADICAL -> foldBlank(record.radical).ifEmpty { null }
        GroupStrategy.BY_SOURCE -> foldBlank(record.sourceId).ifEmpty { null }
    }

    /**
     * 空白折叠：null 按空串；半角 / 全角空白连续段压成单个空格，首尾裁掉。
     * 为什么只折空白：分组只认表层写法差异，不做繁简 / 全半角字母折叠（那是检索层职责）。
     */
    internal fun foldBlank(raw: String?): String {
        if (raw == null) return ""
        return raw.replace(Regex("[\\s\\u3000]+"), " ").trim()
    }
}
