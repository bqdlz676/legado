package io.legado.app.ui.code

/**
 * 多光标选区合并器：纯函数、零平台依赖，先校验选区合法性，再把相交或相接的区间并成一个，
 * 输出按起点升序、同起点按止点升序，并显式回报合并次数。
 *
 * 为什么存在：编辑器壳需要一个不依赖 `sora` / `TextView` 文本引擎的纯口径内核，先裁决
 * 「这批选区是否合法、哪些区间该并成一个、并完剩几组」，再接多光标绘制与批量替换；合并规则
 * 固定为确定性函数，同输入恒得同输出，结果顺序不依赖任何 hash 遍历序。
 *
 * 合并口径：区间为半开 `[start, end)`；下一条起点 ≤ 当前组止点即视为相接或相交，并入当前组，
 * 新止点取两组止点较大值；下一条起点 > 当前组止点才另起一组。零宽光标（`start == end`）合法。
 *
 * 与 `ui/replace/ReplaceBatchPlanner` 分工（W22）：后者按章节下标与同章序号切块编排批量
 * 替换执行与回滚点，单位是批次条目；本件按字符偏移区间做合法性校验与区间合并，单位是偏移对；
 * 两者输入体裁、决策对象不同，互不引用、可独立单测。
 */
object MultiCursorMerger {

    /**
     * 校验并合并一批选区；纯函数，不修改入参列表。
     *
     * 校验顺序固定：文档长度闸（负长度 / 超长）→ 选区条数上限闸 → 逐选区闸（倒置 → 越界）
     * → 排序合并。任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认选区、不静默裁剪尾部。
     *
     * @param selections 原始选区列表（顺序不限）。
     * @param textLength 基准文档长度（字符数）；越界校验以它为准。
     * @param limits 阈值配置，缺省取 [MultiCursorLimits.default]。
     * @return [MultiCursorState.Merged]（发生合并，带合并次数）/ [MultiCursorState.Unmerged]
     *   （零条 / 一条 / 互不相交不相接）/ [MultiCursorState.Rejected]（带原因与触发选区）。
     */
    fun coalesce(
        selections: List<TextSelection>,
        textLength: Int,
        limits: MultiCursorLimits = MultiCursorLimits.default,
    ): MultiCursorState {
        if (textLength < 0) {
            return MultiCursorState.Rejected(
                reason = SelectionRejectReason.NEGATIVE_TEXT_LENGTH,
                detail = "文档长度为负：$textLength；长度基准必须 ≥ 0",
            )
        }
        if (textLength > limits.maxTextLength) {
            return MultiCursorState.Rejected(
                reason = SelectionRejectReason.OUT_OF_BOUNDS,
                detail = "文档长度 $textLength 超过上限 ${limits.maxTextLength}",
            )
        }
        if (selections.size > limits.maxSelections) {
            return MultiCursorState.Rejected(
                reason = SelectionRejectReason.SELECTION_LIMIT_EXCEEDED,
                detail = "选区 ${selections.size} 条超过上限 ${limits.maxSelections} 条；不裁剪尾部，整段拒绝",
            )
        }
        if (selections.isEmpty()) {
            return MultiCursorState.Unmerged(emptyList())
        }

        selections.forEach { sel ->
            val reversed = sel.start > sel.end
            val outOfBounds = sel.start < 0 || sel.end > textLength
            when {
                reversed -> return MultiCursorState.Rejected(
                    reason = SelectionRejectReason.REVERSED,
                    detail = "选区起止倒置：start=${sel.start} > end=${sel.end}；禁止静默交换方向",
                    offendingSelection = sel,
                )
                outOfBounds -> return MultiCursorState.Rejected(
                    reason = SelectionRejectReason.OUT_OF_BOUNDS,
                    detail = "选区越界：start=${sel.start}、end=${sel.end}，文档长度 $textLength；" +
                        "起点须 ≥ 0 且止点须 ≤ 文档长度",
                    offendingSelection = sel,
                )
            }
        }

        val ordered = selections.sortedWith(selectionComparator)
        val merged = mutableListOf<TextSelection>()
        var mergeCount = 0

        for (sel in ordered) {
            val last = merged.lastOrNull()
            if (last == null || sel.start > last.end) {
                merged.add(sel)
            } else {
                // 相交或相接：并入当前组，止点取较大值；每并入一组记一次合并。
                val combined = TextSelection(
                    start = last.start,
                    end = maxOf(last.end, sel.end),
                )
                merged[merged.lastIndex] = combined
                mergeCount += 1
            }
        }

        return if (mergeCount == 0) {
            MultiCursorState.Unmerged(ordered)
        } else {
            MultiCursorState.Merged(merged, mergeCount)
        }
    }

    /**
     * 选区排序比较器：先按起点升序，起点相同按止点升序；显式比较器保证结果序与输入序、
     * 集合遍历序无关，幂等与确定序可被单测逐字核对。
     */
    private val selectionComparator: Comparator<TextSelection> =
        compareBy<TextSelection> { it.start }.thenBy { it.end }
}
