package io.legado.app.core.importsdeepen.progress

/**
 * 批量导入进度跟踪器：四计数累加、失败按原因分组、进度分位单调不回退。
 *
 * 口径：
 * 1. 计数只增不减：成功 / 跳过 / 失败三路各自累加，不提供回退入口；
 * 2. 失败原因先归一（去空白、空串归「未知原因」），同原因进同一分组键累加；
 * 3. 进度分位 = 已处理 / 总数；快照分位不超过历史最高，保证推进单调不回退；
 * 4. 总数 0 且已处理 0 判空批次，报告固定给 [ProgressReport.EMPTY_MESSAGE]「无内容」；
 * 5. 时间一律由调用方经 nowMs 传入，内核不读系统钟、不引随机源。
 */
class ProgressTracker {

    private var total: Int = 0
    private var success: Int = 0
    private var skipped: Int = 0
    private var failed: Int = 0
    private val failureGroups = mutableMapOf<String, Int>()
    private val notes = mutableListOf<ProgressNote>()

    /** 历史最高进度分位：快照分位低于它时沿用它，落实单调不回退。 */
    private var lastProgress: Double = 0.0

    /**
     * 开局登记批次总数。
     *
     * @param total 批次条目总数；负数钳 0，非法输入不抛异常。
     * @param nowMs 调用方时间戳；本件只留存不解读。
     */
    fun begin(total: Int, nowMs: Long) {
        this.total = total.coerceAtLeast(0)
        if (this.total == 0) notes += ProgressNote.BATCH_EMPTY
    }

    /** 记一条成功；成功不进失败分组。 */
    fun recordSuccess(nowMs: Long) {
        success += 1
        notes += ProgressNote.RECORDED_SUCCESS
    }

    /** 记一条跳过：有意不收，单列计数，不计失败、不进失败分组。 */
    fun recordSkip(reason: String, nowMs: Long) {
        skipped += 1
        notes += ProgressNote.RECORDED_SKIP
    }

    /** 记一条失败：原因归一后按组累加；同原因第二次起记分组留痕。 */
    fun recordFail(reason: String, nowMs: Long) {
        failed += 1
        val key = normalizeReason(reason)
        val prev = failureGroups[key] ?: 0
        failureGroups[key] = prev + 1
        if (prev > 0) notes += ProgressNote.FAILURE_GROUPED
        notes += ProgressNote.RECORDED_FAILURE
    }

    /** 原因归一：去首尾空白；空串 / 纯空白归「未知原因」，避免空键散落多组。 */
    private fun normalizeReason(reason: String): String {
        val trimmed = reason.trim()
        return if (trimmed.isEmpty()) "未知原因" else trimmed
    }

    /**
     * 出一份不可变快照。
     *
     * 进度分位先算现值，再与历史最高取大；空批次分位固定 0.0，不出百分比数据源。
     */
    fun snapshot(nowMs: Long): ProgressReport {
        val count = ProgressCount(total, success, skipped, failed)
        val isEmpty = total == 0 && count.done == 0

        val rawProgress = when {
            total <= 0 -> 0.0
            else -> count.done.toDouble() / total
        }
        val progress = if (rawProgress > lastProgress) {
            lastProgress = rawProgress
            rawProgress
        } else {
            notes += ProgressNote.MONOTONIC_HELD
            lastProgress
        }

        val message = if (isEmpty) {
            ProgressReport.EMPTY_MESSAGE
        } else {
            "成功 $success / 跳过 $skipped / 失败 $failed，共 $total"
        }

        return ProgressReport(
            count = count,
            failureGroups = failureGroups.toMap(),
            progress = progress.coerceIn(0.0, 1.0),
            isEmptyBatch = isEmpty,
            message = message,
            updatedAtMs = nowMs,
        )
    }

    /** 留痕只读视图：供接线层核对事件序列，不允许外部回写。 */
    fun notes(): List<ProgressNote> = notes.toList()
}
