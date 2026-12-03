package io.legado.app.ui.rss

/**
 * RSS 订阅源标签多选筛选与计数纯函数机器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 命中口径：并集（OR）——源携带任一被选归一标签即入选；被选标签之间不取交集。
 * 未选任何标签（归一后为空集）视为全选，全部源可见。
 *
 * 归一规则：首尾空白裁掉、内部连续空白压为单个空格、转小写；计数按归一后标签聚合，同一源内
 * 重复标签只计一次。
 *
 * 守卫顺序：空选择 → 空标签串 → 标签超长 → 选中标签数超限 → 选中标签不在目录；任一闸不过即终结，
 * 不再进入命中分支。拒绝不静默去重、不截断、不回退全选。
 *
 * 纯度承诺：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果逐项一致（幂等）；
 * 对外序列一律按字典序排序，结果不依赖输入 List / Set 的 hash 序。
 */
object FeedTagFilterMachine {

    /** 内部空白归一规则：连续空白（空格 / 制表 / 换行）压为单个半角空格。 */
    private val WHITESPACE = Regex("\\s+")

    /**
     * 筛选入口：直传被选标签，守卫校验后出封闭结论。
     *
     * @param sources 待筛选订阅源快照（入参列表本身不被改写）
     * @param selectedTags 被选标签原始串；归一与守卫由机器完成
     * @param catalogTags 全部可选标签集（目录）；缺省为空时由入参源标签并集推导。残留旧标签落在
     *   目录内但当前源池零命中时出 [FeedTagFilterState.EmptyResult]，不落未知拒绝
     * @return 已筛选 / 全选 / 空结果 / 拒绝四态之一
     */
    fun filter(
        sources: List<FeedTagSource>,
        selectedTags: List<String>,
        catalogTags: List<String> = emptyList(),
    ): FeedTagFilterState {
        val counts = aggregateCounts(sources)
        val catalog = resolveCatalog(catalogTags, sources)
        val selected = normalizeSelection(selectedTags)

        if (selected.isEmpty()) {
            return FeedTagFilterState.AllSelected(
                counts = counts,
                totalSourceCount = sources.size,
            )
        }

        selected.firstOrNull { it.isEmpty() }?.let {
            return FeedTagFilterState.Rejected(
                reason = FeedTagFilterRejectReason.EMPTY_TAG,
                reasonText = "存在空标签串，整批未筛选",
                offendingTags = selectedTags,
            )
        }

        selected.firstOrNull { it.length > FeedTagFilterLimits.MAX_TAG_LENGTH }?.let { long ->
            return FeedTagFilterState.Rejected(
                reason = FeedTagFilterRejectReason.TAG_TOO_LONG,
                reasonText = "标签「$long」长度 ${long.length} 超上限 " +
                    "${FeedTagFilterLimits.MAX_TAG_LENGTH}，整批未筛选",
                offendingTags = listOf(long),
            )
        }

        if (selected.size > FeedTagFilterLimits.MAX_SELECTED_TAG_COUNT) {
            return FeedTagFilterState.Rejected(
                reason = FeedTagFilterRejectReason.TAG_COUNT_EXCEEDED,
                reasonText = "选中标签 ${selected.size} 个超上限 " +
                    "${FeedTagFilterLimits.MAX_SELECTED_TAG_COUNT}，整批未筛选",
                offendingTags = selected,
            )
        }

        val unknown = selected.filter { it !in catalog }
        if (unknown.isNotEmpty()) {
            return FeedTagFilterState.Rejected(
                reason = FeedTagFilterRejectReason.UNKNOWN_TAG,
                reasonText = "选中标签 ${unknown.joinToString("、")} 不在全部标签集内，整批未筛选",
                offendingTags = unknown,
            )
        }

        val selectedSet = selected.toSet()
        val matched = sources.mapNotNull { source ->
            val sourceTags = source.tags.mapNotNull { normalize(it) }.toSet()
            if (sourceTags.any { it in selectedSet }) source.sourceId else null
        }.sorted()

        return if (matched.isEmpty()) {
            FeedTagFilterState.EmptyResult(
                selectedTags = selected.sorted(),
                counts = counts,
            )
        } else {
            FeedTagFilterState.Filtered(
                matchedSourceIds = matched,
                selectedTags = selected.sorted(),
                matchedCount = matched.size,
                selectedCount = selected.size,
                counts = counts,
            )
        }
    }

    /**
     * 事件入口：多选筛选走 [filter]；清空选择等价于空标签直传 [filter]，回到全选口径。
     *
     * @param sources 当前源池快照
     * @param event 多选筛选或清空选择事件
     */
    fun apply(sources: List<FeedTagSource>, event: FeedTagFilterEvent): FeedTagFilterState =
        when (event) {
            is FeedTagFilterEvent.SelectTags -> filter(sources, event.tags)
            FeedTagFilterEvent.ClearSelection -> filter(sources, emptyList())
        }

    /** 目录解析：显式目录归一去重；缺省时由入参源标签并集推导。 */
    private fun resolveCatalog(
        catalogTags: List<String>,
        sources: List<FeedTagSource>,
    ): Set<String> {
        val explicit = catalogTags.mapNotNull { normalize(it) }.toSet()
        if (explicit.isNotEmpty()) return explicit
        return sources.flatMap { it.tags }.mapNotNull { normalize(it) }.toSet()
    }

    /** 标签归一：首尾空白裁掉、内部连续空白压为单空格、转小写；归一后为空白返回 `null`。 */
    private fun normalize(raw: String?): String? {
        if (raw == null) return null
        val collapsed = raw.trim().replace(WHITESPACE, " ")
        if (collapsed.isEmpty()) return null
        return collapsed.lowercase()
    }

    /** 被选标签归一 + 去重（保留首次出现次序）；空标签不剔除，以空串占位交 EMPTY_TAG 闸显式拒绝。 */
    private fun normalizeSelection(raw: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        raw.forEach { item ->
            val normalized = normalize(item)
            if (normalized == null) {
                result.add("")
            } else if (seen.add(normalized)) {
                result.add(normalized)
            }
        }
        return result
    }

    /** 全量标签计数：每个源对其去重归一标签各贡献 1；输出按标签名字典序升序。 */
    private fun aggregateCounts(sources: List<FeedTagSource>): List<FeedTagCount> {
        val counter = HashMap<String, Int>()
        sources.forEach { source ->
            val distinct = LinkedHashSet<String>()
            source.tags.forEach { tag ->
                normalize(tag)?.let { distinct.add(it) }
            }
            distinct.forEach { tag ->
                counter[tag] = (counter[tag] ?: 0) + 1
            }
        }
        return counter.entries
            .sortedBy { it.key }
            .map { (tag, count) -> FeedTagCount(tag = tag, sourceCount = count) }
    }
}
