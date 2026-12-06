package io.legado.app.core.importer.model

/**
 * 导入进度四计数：总量、完成、失败、跳过。
 *
 * 计数口径互斥：一条任务在任一时刻只落入 Done / Failed / Skipped 之一，Pending 与
 * Running 不计入终态计数，避免进度虚高。
 *
 * @param total 已入队任务总数。
 * @param done 完成数。
 * @param failed 失败数（含可重试与已超限）。
 * @param skipped 跳过数。
 */
data class ImportProgress(
    val total: Int,
    val done: Int,
    val failed: Int,
    val skipped: Int,
) {
    /**
     * 完成率 ∈ [0, 1]。总量为 0（或非正）时返回 `0f`，避免 `0/0` 产生 NaN 污染
     * 界面进度条；不做四舍五入，精度由上层展示口径决定。
     */
    fun percent(): Float = if (total <= 0) 0f else done.toFloat() / total
}
