package io.legado.app.core.text.layout.batch

/**
 * 批处理盘点：总批数、已排章数、跳过章数、是否因连续失败停住、最长连续失败批数。
 *
 * 进度只记章数与批数对账，不出百分比文案；百分比 / 落字归上层 UI。
 *
 * @property totalBatches 全书批总数。
 * @property doneChapters 排成功的章数。
 * @property skippedChapters 失败跳过的章数（按失败批覆盖章数计）。
 * @property halted 是否连续失败达阈值主动停住；正常排完为 false。
 * @property longestConsecutiveFailures 全程出现过的最长连续失败批数；无失败为 0。
 */
data class BatchStats(
    val totalBatches: Int,
    val doneChapters: Int,
    val skippedChapters: Int,
    val halted: Boolean,
    val longestConsecutiveFailures: Int,
) {
    companion object {
        /** 空书 / 未起跑的零盘点；halted 恒 false。 */
        fun empty(totalBatches: Int): BatchStats =
            BatchStats(
                totalBatches = totalBatches,
                doneChapters = 0,
                skippedChapters = 0,
                halted = false,
                longestConsecutiveFailures = 0,
            )
    }
}
