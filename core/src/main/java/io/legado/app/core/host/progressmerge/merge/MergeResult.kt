package io.legado.app.core.host.progressmerge.merge

import io.legado.app.core.host.progressmerge.record.ProgressRecord

/**
 * 单书合并结论：采纳记录 + 冲突项列表 + 采纳来源。
 *
 * @property bookId 书标识（trim 后）。
 * @property adopted 采纳记录；候选全空 / 全被过滤时为 null。
 * @property conflicts 本书记下的冲突项；无冲突为空表。
 */
data class MergeResult(
    val bookId: String,
    val adopted: ProgressRecord?,
    val conflicts: List<MergeConflict>,
) {
    /** 采纳来源设备标识；无采纳记录时为 null。 */
    val sourceDevice: String? get() = adopted?.deviceId

    /** 是否有采纳结论。 */
    val hasAdoption: Boolean get() = adopted != null

    companion object {
        /**
         * 组装合并结论；书 id 优先取采纳记录，其次取冲突首条记录，都缺则空串兜底。
         */
        fun adopt(adopted: ProgressRecord?, conflicts: List<MergeConflict>): MergeResult {
            val bookId = adopted?.normalizedBookId
                ?: conflicts.firstOrNull()?.a?.normalizedBookId
                ?: ""
            return MergeResult(
                bookId = bookId,
                adopted = adopted,
                conflicts = conflicts.toList(),
            )
        }
    }
}
