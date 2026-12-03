package io.legado.app.core.search.suggest

/**
 * 跨域候选合并器：把各路 provider 的建议条目统一去重、排序、保底裁剪，出一屏候选。
 *
 * 〔去重口径〕同一 `(kind, id)` 视为同一条目：跨 provider 重复时取最高分保留，来源记为
 * 胜出方；被压制的低分候选进轨迹留痕。跨域同 label（展示词相同）不合并：同一字面在不同
 * 域可能指不同实体（如「周公」既是人物又是典故出处），按 label 压掉会丢消歧入口；只做
 * 相邻展示，让用户对照取舍。
 *
 * 〔排序口径〕score 降序；同分按 [SuggestKind] 声明固定序（字 > 词 > 人物 > 地名 > 典故 >
 * 专题）；再同分按 provider 注入次序稳定兜底，杜绝集合遍历顺序抖动。
 *
 * 〔裁剪口径〕总数按 limit 截断；被保留候选的每个非空 kind 至少留 1 条。kind 数超过 limit
 * 时保底让位于硬上限（边界兜底：配额装不下全部类别，退化为按总分取前 N）。
 *
 * 〔兜底〕provider 抛异常被吞掉计入 failures，不拖垮整屏；超预算 provider 跳过并标 skipped；
 * 空 providers 返空表不抛。纯函数：同输入两次调用逐字段一致；不读时钟 / 网络 / 文件。
 */
object SuggestionMerger {

    /** 默认本屏条数上限。兜底：搜索建议一屏 20 条足以覆盖六类候选，再多上屏即滚动噪声。 */
    const val DEFAULT_LIMIT: Int = 20

    /** 分数上界；下界 0。越界候选在收集时夹回区间，避免脏分冲垮排序。 */
    private const val SCORE_MAX: Int = 1000

    /**
     * 合并入口。
     *
     * @param query 用户查询串，原样透传给各 provider，本层不做规整
     * @param providers 各域供给引用；注入次序即同分兜底次序
     * @param limit 本屏条数上限；0 表示不出条目，负数按 0 处理
     * @param maxElapsedMs 单 provider 耗时阈值，超出跳过；默认 [SuggestionBudget.DEFAULT_MAX_ELAPSED_MS]
     * @param maxCalls 单 provider 调用次数配额，超出跳过
     * @param elapsedMs 各 provider 域外实测耗时（毫秒），键为 provider 名；未实测按 0
     */
    fun merge(
        query: String,
        providers: List<SuggestionProviderRef>,
        limit: Int = DEFAULT_LIMIT,
        maxElapsedMs: Long = SuggestionBudget.DEFAULT_MAX_ELAPSED_MS,
        maxCalls: Int = SuggestionBudget.DEFAULT_MAX_CALLS,
        elapsedMs: Map<String, Long> = emptyMap(),
    ): SuggestionMergeResult {
        val effectiveLimit = if (limit < 0) 0 else limit

        val failures = mutableListOf<ProviderOutcome.Failure>()
        val skipped = mutableListOf<ProviderOutcome.Skipped>()
        val raw = mutableListOf<RawEntry>()
        val callsUsed = mutableMapOf<String, Int>()

        providers.forEachIndexed { index, ref ->
            val used = callsUsed[ref.name] ?: 0
            val verdict = SuggestionBudget.evaluate(
                maxElapsedMs = maxElapsedMs,
                maxCalls = maxCalls,
                elapsedMs = elapsedMs[ref.name] ?: 0L,
                callsUsed = used,
            )
            if (verdict is SuggestionBudget.Verdict.Rejected) {
                skipped += ProviderOutcome.Skipped(ref.name, verdict.reason, verdict.detail)
                return@forEachIndexed
            }
            callsUsed[ref.name] = used + 1

            val entries = try {
                ref.provider.suggest(query, effectiveLimit)
            } catch (t: Throwable) {
                failures += ProviderOutcome.Failure(
                    source = ref.name,
                    errorType = t.javaClass.simpleName,
                    message = t.message ?: "",
                )
                return@forEachIndexed
            }

            entries.forEach { entry ->
                // 防御：空 id / 空 label 无法上屏也无法对账，静默丢弃，不计失败。
                if (entry.id.isBlank() || entry.label.isBlank()) return@forEach
                raw += RawEntry(
                    entry = entry.copy(score = entry.score.coerceIn(0, SCORE_MAX)),
                    source = ref.name,
                    originIndex = index,
                )
            }
        }

        // 去重：同 (kind, id) 取最高分；并列取先注入方；被压制者进轨迹。
        val winnerByKey = LinkedHashMap<Pair<SuggestKind, String>, RawEntry>()
        val suppressedByKey = LinkedHashMap<Pair<SuggestKind, String>, MutableList<SuppressedEntry>>()
        raw.forEach { cand ->
            val key = cand.entry.kind to cand.entry.id
            val winner = winnerByKey[key]
            when {
                winner == null -> winnerByKey[key] = cand
                cand.entry.score > winner.entry.score -> {
                    suppressedByKey.getOrPut(key) { mutableListOf() } +=
                        SuppressedEntry(winner.source, winner.entry.score, winner.entry.label)
                    winnerByKey[key] = cand
                }
                else -> suppressedByKey.getOrPut(key) { mutableListOf() } +=
                    SuppressedEntry(cand.source, cand.entry.score, cand.entry.label)
            }
        }

        // 主排序：score 降序 → kind 固定序 → 注入次序稳定兜底。
        val ordered = winnerByKey.values.toMutableList()
        ordered.sortWith(
            compareByDescending<RawEntry> { it.entry.score }
                .thenBy { it.entry.kind.ordinal }
                .thenBy { it.originIndex },
        )

        // 同 label 跨域相邻：按首次出现位置聚簇，同词后续条目提到紧邻；组内次序与组间
        // 首次出现次序都保持主排序结果，只拉拢孪生条目，不重排跨域先后。
        val adjacent = groupByLabelAdjacent(ordered)

        val kept = truncateWithKindFloor(adjacent, effectiveLimit)

        val entries = kept.map { it.entry.copy(source = it.source) }
        val traces = kept.associate { raw ->
            val key = raw.entry.kind to raw.entry.id
            traceKey(raw.entry.kind, raw.entry.id) to
                SuggestionTrace(raw.source, raw.entry.score, suppressedByKey[key].orEmpty())
        }

        return SuggestionMergeResult(
            entries = entries,
            traces = traces,
            failures = failures.toList(),
            skipped = skipped.toList(),
        )
    }

    /** 轨迹键：kind 与 id 拼成可对账字符串，供 explain 回查。 */
    fun traceKey(kind: SuggestKind, id: String): String = "${kind.name}:$id"

    /** 同 label 聚簇：保留各组首次出现的先后，组内保持主排序次序。 */
    private fun groupByLabelAdjacent(list: List<RawEntry>): List<RawEntry> {
        val byLabel = LinkedHashMap<String, MutableList<RawEntry>>()
        list.forEach { byLabel.getOrPut(it.entry.label) { mutableListOf() }.add(it) }
        return byLabel.values.flatten()
    }

    /**
     * 保底裁剪：硬上限内每个非空 kind 至少留 1 条。
     *
     * 实现：先标记各 kind 的首条为保底条目；遍历主排序结果，保底条目必收，其余条目按序
     * 补满剩余槽位。kind 数超过 limit 时保底装不下，退化为严格前 N。
     */
    private fun truncateWithKindFloor(list: List<RawEntry>, limit: Int): List<RawEntry> {
        if (limit <= 0) return emptyList()
        if (list.size <= limit) return list

        val protectedEntries = list.distinctBy { it.entry.kind }.toSet()
        if (protectedEntries.size > limit) return list.take(limit)

        val result = mutableListOf<RawEntry>()
        var nonProtectedSlots = limit - protectedEntries.size
        for (item in list) {
            when {
                item in protectedEntries -> result += item
                nonProtectedSlots > 0 -> {
                    result += item
                    nonProtectedSlots--
                }
            }
        }
        return result
    }

    /** 内部持有件：候选本体 + 来源 + 注入次序；不对外暴露。 */
    private data class RawEntry(
        val entry: Suggestion,
        val source: String,
        val originIndex: Int,
    )
}

/**
 * 合并结论：上屏条目 + 逐条溯源轨迹 + 失败 / 跳过留痕。
 *
 * @param entries 已去重、排序、裁剪的候选；顺序即上屏顺序
 * @param traces 溯源轨迹，键为 [SuggestionMerger.traceKey]，供 [SuggestionExplain] 拼说明
 * @param failures 抛异常被吞掉的 provider 清单；整屏不因此中断
 * @param skipped 超预算被跳过的 provider 清单；带跳过原因与明细
 */
data class SuggestionMergeResult(
    val entries: List<Suggestion>,
    val traces: Map<String, SuggestionTrace>,
    val failures: List<ProviderOutcome.Failure>,
    val skipped: List<ProviderOutcome.Skipped>,
)

/** provider 级结果留痕封闭接口：失败（抛异常）与跳过（超预算）分列，便于分别统计。 */
sealed interface ProviderOutcome {

    /** 抛异常被吞掉：来源域、异常类型名、异常消息（缺考为空串）。 */
    data class Failure(
        val source: String,
        val errorType: String,
        val message: String,
    ) : ProviderOutcome

    /** 超预算被跳过：来源域、跳过原因、判定明细。 */
    data class Skipped(
        val source: String,
        val reason: SuggestionBudget.RejectReason,
        val detail: String,
    ) : ProviderOutcome
}
