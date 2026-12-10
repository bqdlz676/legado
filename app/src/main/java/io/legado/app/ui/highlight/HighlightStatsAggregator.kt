package io.legado.app.ui.highlight

/**
 * 高亮统计与导出摘要聚合器：纯函数、零平台依赖，只做逐条校验、按色档 / 按标签聚合与排序。
 *
 * 为什么存在：导出摘要头部需要「按书 / 按色档 / 按标签」的条数与字符数合计，必须把
 * 「空集不汇总 / 负字符数拒绝 / 非法色档键拒绝并带键名 / 空白书 id 拒绝 / 总量守恒 /
 * 字典序稳定输出 / 同输入幂等」收敛到一处可单测的纯逻辑；本对象不持有可变状态，
 * 同一输入重复调用逐字段一致，索引加载、线程调度与 UI 提示均由外层接线。
 *
 * 校验顺序（逐条按序，首条畸形整体拒绝，不继续聚合）：
 *  1. 书 id 去空白后为空 → [HighlightStatsRejectReason.BLANK_BOOK_ID]；
 *  2. 字符数为负 → [HighlightStatsRejectReason.NEGATIVE_CHAR_COUNT]；
 *  3. 色档键不在 [HighlightStatsTierKeys.ALLOWED] → [HighlightStatsRejectReason.INVALID_TIER_KEY]。
 *
 * 守恒口径：总条数与总字符数等于各色档之和；标签分面一条多标签只计条数、字符数去重计一次，不参与条数守恒。
 */
object HighlightStatsAggregator {

    /**
     * 汇总一批高亮条目，收敛到状态机终态。
     *
     * @param entries 待汇总条目；空列表返回 [HighlightStatsState.Empty]，首条非法整体返回
     * [HighlightStatsState.Rejected]，合法批次返回 [HighlightStatsState.Summarized]。
     * @return 汇总态 / 空集态 / 拒绝态之一；拒绝态带原因与人读明细。
     */
    fun summarize(entries: List<HighlightStatEntry>): HighlightStatsState {
        if (entries.isEmpty()) {
            return HighlightStatsState.Empty
        }

        val rejected = firstRejected(entries)
        if (rejected != null) {
            return rejected
        }

        val tierCounts = mutableMapOf<String, Int>()
        val tierChars = mutableMapOf<String, Int>()
        val tagCounts = mutableMapOf<String, Int>()
        val tagChars = mutableMapOf<String, Int>()
        var totalCount = 0
        var totalChars = 0

        for (entry in entries) {
            val tier = entry.tierKey
            tierCounts[tier] = (tierCounts[tier] ?: 0) + 1
            tierChars[tier] = (tierChars[tier] ?: 0) + entry.charCount

            val normalizedTags = entry.tags
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            val firstTag = normalizedTags.firstOrNull()
            for (tag in normalizedTags) {
                tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
            }
            // 字符数按正文去重计一次：一条多标签的字符数只在标签分面归字典序首标签一次，
            // 不按标签数重复累计；其余标签只挂标签名与条数。
            if (firstTag != null) {
                tagChars[firstTag] = (tagChars[firstTag] ?: 0) + entry.charCount
            }

            totalCount += 1
            totalChars += entry.charCount
        }

        val tierBreakdown = tierCounts.keys.sorted().map { key ->
            TierStatEntry(
                tierKey = key,
                count = tierCounts[key] ?: 0,
                charCount = tierChars[key] ?: 0,
            )
        }
        val tagBreakdown = tagCounts.keys.sorted().map { tag ->
            TagStatEntry(
                tag = tag,
                count = tagCounts[tag] ?: 0,
                charCount = tagChars[tag] ?: 0,
            )
        }

        return HighlightStatsState.Summarized(
            HighlightStatsSummary(
                tierBreakdown = tierBreakdown,
                tagBreakdown = tagBreakdown,
                totalCount = totalCount,
                totalChars = totalChars,
            )
        )
    }

    /**
     * 状态机归约：事件驱动状态迁移。提交快照重新汇总；清空事件回到空集态。
     *
     * @param event 归一后的输入事件。
     * @param current 当前状态；本机器为纯函数归约，不读取旧状态做合并，仅清空事件出口固定。
     */
    fun reduce(
        event: HighlightStatsEvent,
        current: HighlightStatsState,
    ): HighlightStatsState = when (event) {
        is HighlightStatsEvent.Snapshot -> summarize(event.entries)
        HighlightStatsEvent.Cleared -> HighlightStatsState.Empty
    }

    /** 逐条前置合法性校验；首条非法整体拒绝并返回拒绝态，全部合法返回 null。 */
    private fun firstRejected(entries: List<HighlightStatEntry>): HighlightStatsState.Rejected? {
        entries.forEachIndexed { index, entry ->
            val reason = when {
                entry.bookId.isBlank() -> HighlightStatsRejectReason.BLANK_BOOK_ID to
                    "第 ${index + 1} 条书 id 为空白"

                entry.charCount < 0 -> HighlightStatsRejectReason.NEGATIVE_CHAR_COUNT to
                    "第 ${index + 1} 条字符数 ${entry.charCount} 为负"

                !HighlightStatsTierKeys.isValid(entry.tierKey) -> HighlightStatsRejectReason.INVALID_TIER_KEY to
                    "第 ${index + 1} 条色档键 \"${entry.tierKey}\" 不在五档白名单内"

                else -> null
            }
            if (reason != null) {
                return HighlightStatsState.Rejected(reason.first, reason.second)
            }
        }
        return null
    }
}
