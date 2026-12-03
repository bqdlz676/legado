package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationFoldHeightState.Fitted
import io.legado.app.core.annotate.AnnotationFoldHeightState.FoldHeightOutcome
import io.legado.app.core.annotate.AnnotationFoldHeightState.MAX_FOLD_INPUT_COUNT
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedCountOverflow
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedEmptyCount
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedMaxHeightNonPositive
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedMinVisibleUnsupported
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedRowHeightNonPositive
import io.legado.app.core.annotate.AnnotationFoldHeightState.RejectedZeroFoldedHeight

/**
 * 批注折叠窗高度折算纯函数：给定批注条数、单条行高、折叠窗最大高度、最小显示条数，
 * 产出 [Fitted]（窗高 / 可见条数 / 省略条数 / 是否折叠）或六类 [FoldHeightOutcome] 拒绝分支。
 *
 * 纯函数：不读时钟、不抛运行时异常、不就地改动入参；无 Android、无协程、无 IO；
 * 状态模型与拒绝族见 [AnnotationFoldHeightState]。
 *
 * 〔折算口径〕
 * - 总高 = 条数 × 单条行高；总高 ≤ 最大窗高：全显，`collapsed = false`，省略条数 0。
 * - 总高 > 最大窗高：高度容量 = 最大窗高 ÷ 单条行高（向下取整）；可见条数 = min(条数, 容量)，
 *   省略条数 = 条数 − 可见条数，窗高 = 可见条数 × 单条行高，`collapsed = true`。
 * - 容量为 0（一行都容不下）走零高度拒绝；容量小于最小显示条数走最小显示条数拒绝。
 * - 幂等：同一输入两次调用结果逐项一致，不依赖输入原序或外部状态。
 */
object AnnotationFoldHeightFitter {

    /**
     * 适配入口：按 条数 → 行高 → 窗高 → 最小显示条数 → 上限 → 折算 顺序封闭判定。
     *
     * @param count 批注条数；≤ 0 走 [RejectedEmptyCount]
     * @param rowHeight 单条行高（纯数值口径，内核不绑像素 / dp）；≤ 0 走 [RejectedRowHeightNonPositive]
     * @param maxHeight 折叠窗最大高度；≤ 0 走 [RejectedMaxHeightNonPositive]
     * @param minVisibleCount 最小显示条数；非正 / 大于条数 / 容量不足走 [RejectedMinVisibleUnsupported]
     */
    fun fit(
        count: Int,
        rowHeight: Int,
        maxHeight: Int,
        minVisibleCount: Int,
    ): FoldHeightOutcome {
        if (count <= 0) {
            return RejectedEmptyCount("批注条数为 $count，无对象可适配折叠窗")
        }
        if (rowHeight <= 0) {
            return RejectedRowHeightNonPositive(
                "单条行高 $rowHeight 非正，单条占高口径非法",
                rowHeight,
            )
        }
        if (maxHeight <= 0) {
            return RejectedMaxHeightNonPositive(
                "折叠窗最大高度 $maxHeight 非正，窗体口径非法",
                maxHeight,
            )
        }
        if (minVisibleCount < 1 || minVisibleCount > count) {
            return RejectedMinVisibleUnsupported(
                "最小显示条数 $minVisibleCount 非正或大于总条数 $count，无法确定保底露出行数",
                minVisibleCount,
                count,
                null,
            )
        }
        if (count > MAX_FOLD_INPUT_COUNT) {
            return RejectedCountOverflow(
                "批注条数 $count 超上限 $MAX_FOLD_INPUT_COUNT，不在窗内静默截断",
                count,
                MAX_FOLD_INPUT_COUNT,
            )
        }

        val totalHeight = count.toLong() * rowHeight.toLong()
        if (totalHeight <= maxHeight) {
            return Fitted(
                totalCount = count,
                visibleCount = count,
                omittedCount = 0,
                windowHeight = totalHeight,
                collapsed = false,
            )
        }

        val capacity = maxHeight / rowHeight
        if (capacity <= 0) {
            return RejectedZeroFoldedHeight(
                "单条行高 $rowHeight 超过最大窗高 $maxHeight，折算后折叠窗高度为 0，一行都容不下",
                rowHeight,
                maxHeight,
            )
        }
        if (capacity < minVisibleCount) {
            return RejectedMinVisibleUnsupported(
                "高度容量 $capacity 行小于最小显示条数 $minVisibleCount，保底露出行数在窗高内放不下",
                minVisibleCount,
                count,
                capacity,
            )
        }

        val visibleCount = minOf(count, capacity)
        val omittedCount = count - visibleCount
        return Fitted(
            totalCount = count,
            visibleCount = visibleCount,
            omittedCount = omittedCount,
            windowHeight = visibleCount.toLong() * rowHeight.toLong(),
            collapsed = true,
        )
    }
}
