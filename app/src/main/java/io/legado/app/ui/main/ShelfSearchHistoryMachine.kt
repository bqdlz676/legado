package io.legado.app.ui.main

/**
 * WB68 · 书架搜索历史纯函数状态机（[ShelfSearchHistoryState] 四态 × [ShelfSearchHistoryEvent] 两类）。
 *
 * 为什么存在：把「记录归并 → 重复累加 → 超上限淘汰 → 排序出列」的迁移规则从 ViewModel 抽成
 * 无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变
 * 状态，可在单测里逐分支推演。空白词、负时刻、上限非法显式拒绝并留快照；淘汰条目逐条回报
 * 被淘汰键，不静默丢条目。
 *
 * 〔迁移口径〕
 * - 记录前先归一：裁首尾空白、内部连续空白压成单个空格；归一后为空落拒绝（BLANK_KEYWORD）；
 * - 时间戳 < 0 落拒绝（NEGATIVE_TIMESTAMP）；容量上限 ≤ 0 落拒绝（ILLEGAL_LIMIT），先于
 *   词面校验，配置非法时既有快照原样回读；
 * - 重复关键词（归一后相等）：归并到同一插槽，时间戳取两者较新者，命中次数累加，不重复占位；
 * - 超上限：按「旧且少命中」淘汰——存活优先级为时刻新 → 命中多 → 关键词字典序靠前；被淘汰键
 *   逐条随 [ShelfSearchHistoryState.Truncated.evictedKeys] 回报，淘汰优先级为时刻旧 → 命中少；
 * - 出列排序：时刻倒序；同一时刻按关键词字典序升序；比较器显式给定，结果不依赖集合 hash 序；
 * - 全量清空回 [ShelfSearchHistoryState.Empty]；重复清空幂等。
 *
 * 〔归一分工〕本件只做表层空白折叠；全角 / 繁简 / 异体 / 大小写归一归搜索域既有规整件，本件
 * 不另立字表，避免两套归一并存（W22）。
 */
object ShelfSearchHistoryMachine {

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前历史态
     * @param event 待处理事件
     * @param maxEntries 容量上限；默认 [ShelfSearchHistoryLimits.MAX_ENTRIES]，≤ 0 显式拒绝
     * @return 迁移后的状态；拒绝时按对应分支落态，旧快照随拒绝态保留
     */
    fun reduce(
        state: ShelfSearchHistoryState,
        event: ShelfSearchHistoryEvent,
        maxEntries: Int = ShelfSearchHistoryLimits.MAX_ENTRIES,
    ): ShelfSearchHistoryState = when (event) {
        is ShelfSearchHistoryEvent.Record -> onRecord(state, event.keyword, event.timestamp, event.hitCount, maxEntries)
        is ShelfSearchHistoryEvent.Clear -> ShelfSearchHistoryState.Empty
    }

    /**
     * 记录一条搜索：先验配置与词面，再归并累加、淘汰旧且少命中条目，最后按稳定序出列。
     */
    private fun onRecord(
        state: ShelfSearchHistoryState,
        raw: String,
        timestamp: Long,
        hitCount: Int,
        maxEntries: Int,
    ): ShelfSearchHistoryState {
        val snapshot = if (state is ShelfSearchHistoryState.Rejected) state.previous else state
        if (maxEntries <= 0) {
            return reject(
                snapshot,
                raw,
                ShelfSearchHistoryRejectReason.ILLEGAL_LIMIT,
                "容量上限 $maxEntries 非法（须 > 0），本次记录拒绝",
            )
        }
        val keyword = normalize(raw)
        if (keyword.isEmpty()) {
            return reject(snapshot, raw, ShelfSearchHistoryRejectReason.BLANK_KEYWORD, "关键词为空白，不入历史")
        }
        if (timestamp < 0) {
            return reject(
                snapshot,
                raw,
                ShelfSearchHistoryRejectReason.NEGATIVE_TIMESTAMP,
                "时间戳 $timestamp 为负值，视为坏数据，不入历史",
            )
        }
        val priorEvicted = (snapshot as? ShelfSearchHistoryState.Truncated)?.evictedKeys.orEmpty()
        val merged = mergeEntry(snapshot.entries, keyword, timestamp, hitCount)
        return classify(merged, maxEntries, priorEvicted)
    }

    /**
     * 归并既有条目：同关键词归一后命中 → 时间戳取较新者、命中次数累加；新关键词追加到列表，
     * 栈内不存同词两条。
     */
    private fun mergeEntry(
        entries: List<ShelfSearchHistoryEntry>,
        keyword: String,
        timestamp: Long,
        hitCount: Int,
    ): List<ShelfSearchHistoryEntry> {
        val existing = entries.firstOrNull { it.keyword == keyword }
        return if (existing == null) {
            entries + ShelfSearchHistoryEntry(keyword, timestamp, hitCount)
        } else {
            val merged = existing.copy(
                timestamp = maxOf(existing.timestamp, timestamp),
                hitCount = existing.hitCount + hitCount,
            )
            entries.filterNot { it.keyword == keyword } + merged
        }
    }

    /**
     * 按容量归类目标态：超上限先按存活优先级淘汰，淘汰键随截断态回报；未淘汰按稳定序出列。
     * 跨多次溢出累计回报：先前已淘汰键保留在 [priorEvicted]，本轮新淘汰键追加其后，去重且不与存活条目重叠。
     */
    private fun classify(
        merged: List<ShelfSearchHistoryEntry>,
        maxEntries: Int,
        priorEvicted: List<String> = emptyList(),
    ): ShelfSearchHistoryState {
        if (merged.isEmpty()) return ShelfSearchHistoryState.Empty
        if (merged.size <= maxEntries) {
            return ShelfSearchHistoryState.Recorded(sortedForOutput(merged))
        }
        val ranked = merged.sortedWith(RETENTION_COMPARATOR)
        val survivors = ranked.take(maxEntries)
        val evicted = ranked.drop(maxEntries)
        val evictedKeys = (priorEvicted + evicted.sortedWith(EVICTION_COMPARATOR).map { it.keyword })
            .distinct()
            .filterNot { key -> survivors.any { it.keyword == key } }
        return ShelfSearchHistoryState.Truncated(
            entries = sortedForOutput(survivors),
            evictedKeys = evictedKeys,
        )
    }

    /**
     * 出列稳定序：时刻倒序 → 同时刻关键词字典序升序；比较器显式给定，不依赖集合遍历 / hash 序。
     */
    private fun sortedForOutput(entries: List<ShelfSearchHistoryEntry>): List<ShelfSearchHistoryEntry> =
        entries.sortedWith(OUTPUT_COMPARATOR)

    /** 拒绝态构造：拒绝前快照回读（若当前已是拒绝态，继续回读其前一快照，不叠拒态）。 */
    private fun reject(
        state: ShelfSearchHistoryState,
        raw: String,
        reason: ShelfSearchHistoryRejectReason,
        message: String,
    ): ShelfSearchHistoryState.Rejected = ShelfSearchHistoryState.Rejected(
        rejectedKeyword = raw,
        reason = reason,
        reasonMessage = message,
        previous = state,
    )

    /**
     * 表层空白归一：裁首尾空白，内部连续空白压成单个空格；不做全角 / 繁简 / 大小写折叠。
     * 归一结果为空串表示输入全空白。
     */
    private fun normalize(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    /**
     * 存活优先级：时刻新者留 → 同时刻命中多者留 → 再同按关键词字典序靠前；尾部即被淘汰段。
     */
    private val RETENTION_COMPARATOR: Comparator<ShelfSearchHistoryEntry> =
        compareByDescending<ShelfSearchHistoryEntry> { it.timestamp }
            .thenByDescending { it.hitCount }
            .thenBy { it.keyword }

    /** 淘汰回报序：时刻旧者先报 → 同时刻命中少者先报 → 再同按关键词字典序靠前。 */
    private val EVICTION_COMPARATOR: Comparator<ShelfSearchHistoryEntry> =
        compareBy<ShelfSearchHistoryEntry> { it.timestamp }
            .thenBy { it.hitCount }
            .thenBy { it.keyword }

    /** 出列比较器：时刻倒序，同时刻关键词字典序升序。 */
    private val OUTPUT_COMPARATOR: Comparator<ShelfSearchHistoryEntry> =
        compareByDescending<ShelfSearchHistoryEntry> { it.timestamp }
            .thenBy { it.keyword }
}
