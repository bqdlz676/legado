package io.legado.app.core.shelf

/**
 * 书架分组计数与摘要聚合器（纯 JVM 纯函数内核件，零平台依赖）。
 *
 * 为什么存在：把「按分组聚合书目数、未读数、组内最近阅读时间」的规则从 ViewModel / 列表适配器
 * 抽成无状态纯函数：同一书目表两次调用结论逐字段一致；不联网、不读系统时钟、不持有可变状态，
 * 可在单测里逐分支推演。入参列表不被修改。
 *
 * 〔聚合口径〕
 * - 书目数：组内条目计数；
 * - 未读数：未读 = 最近阅读时间戳缺失，或进度百分比 < 100；显式已读标记或进度 = 100 按已读；
 *   进度未知（null）且未显式已读，按未读兜底；进度 = 0 视为未读；
 * - 最近阅读时间：取组内非空时间戳的最大值；全组无时间戳为 null，不落 0；
 * - 空白组键：trim 后为空回落 [ShelfGroupSummaryLimits.UNGROUPED_KEY] 桶，条目不丢，
 *   回落计数在摘要 `absorbedBlankKeyCount` 与汇总 `remappedBlankKeyCount` 双重回报；
 * - 组内重复 id：同一规范化组键内重复书目 id 显式拒绝，带涉案 id，不静默去重；
 * - 输出：摘要按组键字典序稳定排序；同输入幂等，结果不依赖哈希序。
 *
 * 〔校验序〕按输入顺序逐条校验：负时间戳 → 进度越界 → 组内重复 id；
 * 命中第一条非法条目即落 [ShelfGroupSummaryState.Rejected]，后续条目不再聚合。
 *
 * 〔规格回源〕未读判定与进度区间切片无条文，属兜底口径，常量集中在
 * [ShelfGroupSummaryLimits]；规格补出条文后只改常量表与本件判定函数。
 */
object ShelfGroupSummarizer {

    /**
     * 主入口：一批书目条目 → 已汇总 / 空书架 / 拒绝三态之一；不修改入参列表。
     *
     * @param entries 待聚合书目条目；空列表落 [ShelfGroupSummaryState.EmptyShelf]
     * @return 聚合结果态；合法输入为 [ShelfGroupSummaryState.Summarized]
     */
    fun summarize(entries: List<ShelfGroupSummaryEntry>): ShelfGroupSummaryState {
        if (entries.isEmpty()) return ShelfGroupSummaryState.EmptyShelf

        val violation = validate(entries)
        if (violation != null) return violation

        val buckets = LinkedHashMap<String, MutableList<ShelfGroupSummaryEntry>>()
        var remappedBlankKeyCount = 0
        for (entry in entries) {
            val normalizedKey = normalizeGroupKey(entry.groupKey)
            if (entry.groupKey.isBlank()) remappedBlankKeyCount += 1
            buckets.getOrPut(normalizedKey) { mutableListOf() }.add(entry)
        }

        val summaries = buckets.entries
            .map { (key, bucket) -> summarizeBucket(key, bucket) }
            .sortedBy { it.groupKey }

        return ShelfGroupSummaryState.Summarized(
            summaries = summaries,
            remappedBlankKeyCount = remappedBlankKeyCount,
        )
    }

    /**
     * 事件 reducer：把事件迁到下一态；纯函数，不就地改前态。
     *
     * @param previous 当前状态（本函数不修改它）
     * @param event 待处理事件；提交条目走 [summarize]，复位回到空书架态
     * @return 迁移后状态
     */
    fun reduce(
        previous: ShelfGroupSummaryState,
        event: ShelfGroupSummaryEvent,
    ): ShelfGroupSummaryState = when (event) {
        is ShelfGroupSummaryEvent.BooksSubmitted -> summarize(event.entries)
        ShelfGroupSummaryEvent.Reset -> ShelfGroupSummaryState.EmptyShelf
    }

    /**
     * 逐条校验：负时间戳 / 进度越界 / 组内重复 id；命中首条非法条目即返回拒绝态。
     * 校验在输入原序上进行，拒绝结果不依赖条目排列以外的任何隐式序。
     */
    private fun validate(
        entries: List<ShelfGroupSummaryEntry>,
    ): ShelfGroupSummaryState.Rejected? {
        val seenPairs = mutableSetOf<String>()
        for (entry in entries) {
            val timestamp = entry.lastReadAt
            if (timestamp != null && timestamp < 0L) {
                return reject(
                    reason = ShelfSummaryRejectReason.NEGATIVE_TIMESTAMP,
                    detail = "最近阅读时间戳为负数（$timestamp），属非法台账",
                    entry = entry,
                )
            }
            val progress = entry.progressPercent
            if (progress != null &&
                (progress < ShelfGroupSummaryLimits.PROGRESS_PERCENT_MIN ||
                    progress > ShelfGroupSummaryLimits.PROGRESS_PERCENT_MAX)
            ) {
                return reject(
                    reason = ShelfSummaryRejectReason.PROGRESS_OUT_OF_RANGE,
                    detail = "进度百分比 $progress 越界，合法区间 " +
                        "[${ShelfGroupSummaryLimits.PROGRESS_PERCENT_MIN}," +
                        "${ShelfGroupSummaryLimits.PROGRESS_PERCENT_MAX}]",
                    entry = entry,
                )
            }
            val normalizedKey = normalizeGroupKey(entry.groupKey)
            val pairKey = "$normalizedKey|${entry.bookId}"
            if (!seenPairs.add(pairKey)) {
                return reject(
                    reason = ShelfSummaryRejectReason.DUPLICATE_BOOK_ID,
                    detail = "组内重复书目 id：${entry.bookId} 位于组 $normalizedKey",
                    entry = entry,
                )
            }
        }
        return null
    }

    /** 单组聚合：书目数 / 未读数 / 组内最大时间戳 / 空白键回落计数。 */
    private fun summarizeBucket(
        groupKey: String,
        bucket: List<ShelfGroupSummaryEntry>,
    ): ShelfGroupSummary {
        val unreadCount = bucket.count { isUnread(it) }
        val lastReadAt = bucket.mapNotNull { it.lastReadAt }.maxOrNull()
        val absorbedBlankKeyCount = bucket.count { it.groupKey.isBlank() }
        return ShelfGroupSummary(
            groupKey = groupKey,
            bookCount = bucket.size,
            unreadCount = unreadCount,
            lastReadAt = lastReadAt,
            absorbedBlankKeyCount = absorbedBlankKeyCount,
        )
    }

    /**
     * 未读判定（兜底口径）：显式已读或进度 = 100 为已读；其余情形——时间戳缺失、进度未知、
     * 进度 < 100（含 0）——按未读。进度 = 100 但未显式已读，仍按已读。
     */
    private fun isUnread(entry: ShelfGroupSummaryEntry): Boolean {
        if (entry.read) return false
        val progress = entry.progressPercent
        if (progress == ShelfGroupSummaryLimits.FINISHED_PROGRESS_PERCENT) return false
        return entry.lastReadAt == null ||
            progress == null ||
            progress < ShelfGroupSummaryLimits.FINISHED_PROGRESS_PERCENT
    }

    /** 组键归一：trim 后为空回落未分组桶；非空保留原文（不在本件做大小写 / 近义归并）。 */
    private fun normalizeGroupKey(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.isBlank()) ShelfGroupSummaryLimits.UNGROUPED_KEY else trimmed
    }

    /** 构造拒绝态：统一携带涉案书目 id 与规范化组键，细节串不替代原因码。 */
    private fun reject(
        reason: ShelfSummaryRejectReason,
        detail: String,
        entry: ShelfGroupSummaryEntry,
    ): ShelfGroupSummaryState.Rejected = ShelfGroupSummaryState.Rejected(
        reason = reason,
        detail = detail,
        offendingBookId = entry.bookId,
        offendingGroupKey = normalizeGroupKey(entry.groupKey),
    )
}
