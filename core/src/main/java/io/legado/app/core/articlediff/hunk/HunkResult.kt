package io.legado.app.core.articlediff.hunk

/**
 * 差异区间合并结果：区间清单 + 移动识别 / 相邻合并留痕。
 *
 * 为什么留痕：移动条数、被并入前一区间的条数都是「算法做过的归并动作」，
 * 可回源核对，不能只给最终区间而丢掉归并过程。
 *
 * @property hunks 合并后的区间清单，顺序即阅读顺序。
 * @property movedCount 识别为移动（MOVED）的段落条数；移动不另计删增。
 * @property collapsedCount 相邻同类区并时被并入前一区间的条目条数。
 * @property capped 是否触发锚点规模上限兜底（见 [HunkMerger.MAX_ANCHORS]）。
 * @property nowMs 调用方传入的时间戳毫秒；本件不读系统钟，只留存。
 */
data class HunkResult(
    val hunks: List<Hunk>,
    val movedCount: Int,
    val collapsedCount: Int,
    val capped: Boolean,
    val nowMs: Long,
) {
    /** 无差异区间条数。 */
    val matchCount: Int get() = hunks.count { it.kind == HunkKind.MATCH }

    /** 新增区间条数。 */
    val insertCount: Int get() = hunks.count { it.kind == HunkKind.INSERT }

    /** 删除区间条数。 */
    val deleteCount: Int get() = hunks.count { it.kind == HunkKind.DELETE }

    /** 替换区间条数。 */
    val replaceCount: Int get() = hunks.count { it.kind == HunkKind.REPLACE }
}
