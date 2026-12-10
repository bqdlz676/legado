package io.legado.app.ui.rss

/**
 * RSS 条目已读判定与可见区批量标记链路的纯函数迁移器（[ReadMarkState] 五态 × [ReadMarkEvent] 四类）。
 *
 * 为什么存在：把「单条标记 / 可见区批量 / 全部已读 / 失败集重试」的判定规则从 ViewModel 抽成
 * 无状态纯函数：同一 `(entries, event)` 两次调用结论逐字段一致；不联网、不读时钟、不持有可变
 * 台账，可在单测里逐分支推演。条目快照不可变，每次迁移产出新列表，不改入参。
 *
 * 〔迁移口径〕
 * - 单条幂等：未读翻已读落 [ReadMarkState.Marked]；已读再标落 [ReadMarkState.NoChange]，不产生变更；
 * - 批量逐条：按传入 id 顺序逐条处理，失败条目进失败清单，不中断、不影响其他条目落地；
 * - 批量上限：条数超 [ReadMarkLimits.MAX_BATCH_SIZE] 整批拒绝，不逐条落地、不静默截断；
 * - 可见区口径：批量只标记传入集合，集合外条目原样保留，机器不主动拉取全量；
 * - 排序不变：标记只翻转已读标记，条目顺序与发布时间原样保留，不重排；
 * - 失败重试：调用方从上次部分失败清单取失败 id 重提；机器不记历史，重试集合由入参给出；
 * - 空集合：返回无变更；同输入重复调用产出逐字段一致的快照（幂等）。
 */
object ReadMarkMachine {

    /**
     * 迁移入口：纯函数，返回更新后的条目快照与对应状态；不修改入参列表。
     *
     * @param entries 迁移前条目快照（顺序、发布时间原样保留）
     * @param event 待处理标记事件
     * @return 迁移结果（新快照 + 状态）；拒绝 / 无变更分支快照原样返回
     */
    fun apply(entries: List<ReadMarkEntry>, event: ReadMarkEvent): ReadMarkResult = when (event) {
        is ReadMarkEvent.MarkSingle -> onSingle(entries, event.id)
        is ReadMarkEvent.MarkVisible -> onBatch(entries, event.ids)
        is ReadMarkEvent.MarkAllRead -> onAllRead(entries)
        is ReadMarkEvent.RetryFailed -> onBatch(entries, event.failedIds)
    }

    /** 单条标记：空白 / 不存在拒绝；已读幂等无变更；未读翻已读，标记数 1、跳过数 0。 */
    private fun onSingle(entries: List<ReadMarkEntry>, id: String): ReadMarkResult {
        if (id.isBlank()) {
            return reject(entries, ReadMarkRejectReason.BLANK_ID, "条目标识为空，未标记已读")
        }
        val index = indexOf(entries, id)
            ?: return reject(entries, ReadMarkRejectReason.UNKNOWN_ENTRY, "条目不存在：$id")
        val target = entries[index]
        if (target.isRead) {
            return ReadMarkResult(entries, ReadMarkState.NoChange)
        }
        val updated = entries.toMutableList().also { it[index] = target.copy(isRead = true) }
        return ReadMarkResult(updated, ReadMarkState.Marked(markedCount = 1, skippedCount = 0))
    }

    /**
     * 批量 / 重试集统一入口：空集合无变更；超上限整批拒绝；逐条分类为成功新标 / 已读跳过 / 失败，
     * 失败逐条入清单不影响其余条目。
     */
    private fun onBatch(entries: List<ReadMarkEntry>, ids: List<String>): ReadMarkResult {
        if (ids.isEmpty()) {
            return ReadMarkResult(entries, ReadMarkState.NoChange)
        }
        if (ids.size > ReadMarkLimits.MAX_BATCH_SIZE) {
            return reject(
                entries,
                ReadMarkRejectReason.BATCH_LIMIT,
                "批量条目数 ${ids.size} 超上限 ${ReadMarkLimits.MAX_BATCH_SIZE}，整批未落地",
            )
        }
        val indexById = entries.withIndex().associate { it.value.id to it.index }
        val failures = mutableListOf<ReadMarkFailure>()
        val flipped = BooleanArray(entries.size)
        var successCount = 0
        var skippedCount = 0

        for (id in ids) {
            val index = indexById[id]
            when {
                id.isBlank() -> failures += ReadMarkFailure(id, ReadMarkRejectReason.BLANK_ID)
                index == null -> failures += ReadMarkFailure(id, ReadMarkRejectReason.UNKNOWN_ENTRY)
                entries[index].isRead -> skippedCount++
                else -> {
                    flipped[index] = true
                    successCount++
                }
            }
        }

        val updated = entries.mapIndexed { index, entry ->
            if (flipped[index]) entry.copy(isRead = true) else entry
        }

        return when {
            failures.isNotEmpty() -> ReadMarkResult(
                entries = updated,
                state = ReadMarkState.BatchPartialFailure(
                    failures = failures,
                    failedIds = failures.map { it.id }.distinct(),
                    successCount = successCount,
                ),
            )
            successCount > 0 -> ReadMarkResult(
                entries = updated,
                state = ReadMarkState.Marked(markedCount = successCount, skippedCount = skippedCount),
            )
            else -> ReadMarkResult(entries, ReadMarkState.NoChange)
        }
    }

    /** 全部已读：空快照或已全读返回无变更；其余逐条置已读，顺序与发布时间不变。 */
    private fun onAllRead(entries: List<ReadMarkEntry>): ReadMarkResult {
        if (entries.isEmpty() || entries.all { it.isRead }) {
            return ReadMarkResult(entries, ReadMarkState.NoChange)
        }
        val updated = entries.map { it.copy(isRead = true) }
        return ReadMarkResult(updated, ReadMarkState.AllRead)
    }

    /** 拒绝结果：快照原样保留，携带细分码与可展示原因。 */
    private fun reject(
        entries: List<ReadMarkEntry>,
        reason: ReadMarkRejectReason,
        reasonText: String,
    ): ReadMarkResult = ReadMarkResult(
        entries = entries,
        state = ReadMarkState.Rejected(reason = reason, reasonText = reasonText),
    )

    /** 按 id 定位条目下标；重复 id 取首个命中，不存在返回 `null`。 */
    private fun indexOf(entries: List<ReadMarkEntry>, id: String): Int? =
        entries.indexOfFirst { it.id == id }.takeIf { it >= 0 }
}
