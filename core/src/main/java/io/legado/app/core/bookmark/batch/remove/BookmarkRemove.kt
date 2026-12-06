package io.legado.app.core.bookmark.batch.remove

/**
 * 批量删除门面：选中书签删除，跨书混选按书分组，越界 id 剔除留痕，空选择不崩。
 *
 * 为什么归 core：本件只出删除清单与计数回执，不读时钟、不读网络、不真删库表；
 * 真正落库删除归接线层。纯度闸：不 import android / androidx / java.io / java.time /
 * coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 选择集合为空：落 [RemoveResult.EmptySelection]，不崩、不出删除回执。
 * - 选择非空但全部被跳过：落 [RemoveResult.AllSkipped]，跳过清单带原因留痕。
 * - 越界 / 查无 id 不计删除数；重复选中只认首次；空白 id 用 `sel#N` 定位。
 * - 分组按 bookId 归并；bookCount 为去重后涉及的书本数。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟，同输入两次结论逐位一致。
 */
object BookmarkRemove {

    /**
     * 删除主入口：快照 + 选中 id 集合 + 入参时间戳，出封闭结论。
     *
     * 分支顺序：空选择闸 → 准入归类 → 按书归组 → 全跳过闸 → 汇总回执；纯函数。
     */
    fun remove(
        bookmarks: List<RemoveBookmark>,
        selectedIds: List<String>,
        nowMs: Long,
    ): RemoveResult {
        // 空集是合法输入：直接落封闭空态，避免下游遍历空集合拿 NPE。
        if (selectedIds.isEmpty()) {
            return RemoveResult.EmptySelection(
                reason = "选择为空：待删除书签共 0 条，不进入逐项归类。",
            )
        }

        val validation = RemoveValidator.validate(bookmarks, selectedIds)
        val planned = RemoveGrouper.group(validation)

        if (validation.valid.isEmpty()) {
            return RemoveResult.AllSkipped(
                skipped = planned.skipped,
                reason = "非空选择但全部条目被跳过，无可执行的删除项。",
            )
        }

        val deletedCount = planned.groups.sumOf { it.entries.size }
        return RemoveResult.Done(
            RemoveSummary(
                deletedCount = deletedCount,
                bookCount = planned.groups.size,
                groups = planned.groups,
                skipped = planned.skipped,
                nowMs = nowMs,
            ),
        )
    }
}
