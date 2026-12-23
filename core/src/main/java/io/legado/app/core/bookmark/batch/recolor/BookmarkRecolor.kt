package io.legado.app.core.bookmark.batch.recolor

/**
 * 批量改色门面：选中书签统一改色，未知 id 留痕，同色跳过不写，结果计数回执。
 *
 * 为什么归 core：本件只做选择归类与计数回执，不读时钟、不读网络、不写库表，
 * 可在纯 JVM 下单测；真正落库写值归接线层，本件产出的明细即接线层的执行清单。
 * 纯度闸：不 import android / androidx / java.io / java.time / coroutines / 日志 / 随机。
 *
 * 〔口径冻结〕
 * - 选择集合为空：落 [RecolorResult.EmptySelection]，不产出写值回执，不崩。
 * - 未知 id（快照查无）计入 skipped 留痕，不计改色数；同色项跳过不写，进 unchanged 计数。
 * - 重复选中只认首次；空白选择 id 用 `sel#N` 定位留痕。
 * - 时间戳由 [nowMs] 入参注入：本件不读系统钟，同输入两次结论逐位一致。
 */
object BookmarkRecolor {

    /**
     * 改色主入口：快照 + 选中 id 集合 + 目标色 + 入参时间戳，出封闭回执。
     *
     * 分支顺序：空选择闸 → 准入归类 → 规划装配 → 汇总回执；纯函数，不就地改动入参。
     */
    fun recolor(
        bookmarks: List<RecolorBookmark>,
        selectedIds: List<String>,
        targetColor: Int,
        nowMs: Long,
    ): RecolorResult {
        // 空集是合法输入：不进入逐项归类，直接落封闭空态分支，避免下游拿到空 NPE。
        if (selectedIds.isEmpty()) {
            return RecolorResult.EmptySelection(
                reason = "选择为空：待改色书签共 0 条，不进入逐项归类。",
            )
        }

        val validation = RecolorValidator.validate(bookmarks, selectedIds, targetColor)
        val planned = RecolorPlanner.plan(validation, targetColor)
        return RecolorResult.Done(
            RecolorSummary(
                changedCount = planned.changedCount,
                unchangedCount = planned.unchangedCount,
                changes = planned.changes,
                skipped = planned.skipped,
                nowMs = nowMs,
            ),
        )
    }
}
