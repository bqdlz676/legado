package io.legado.app.core.importsdeepen.progress

/**
 * 批量导入四计数：总数 / 成功 / 跳过 / 失败。
 *
 * 为什么四计数分开而不是一个 done：跳过与失败语义不同——跳过是有意不要，失败是要了没成，
 * 上层统计与重试入口各取一路；pending 由四者推得，不允许外部直接写。
 */
data class ProgressCount(
    val total: Int,
    val success: Int,
    val skipped: Int,
    val failed: Int,
) {
    /** 已处理 = 成功 + 跳过 + 失败；三路互不重叠。 */
    val done: Int get() = success + skipped + failed

    /** 待处理：总数减已处理，下限钳 0，避免越界计数出负 pending。 */
    val pending: Int get() = (total - done).coerceAtLeast(0)

    companion object {
        /** 空批次起点：四计数全 0；空输入是合法状态，落「无内容」分支。 */
        fun empty(): ProgressCount = ProgressCount(0, 0, 0, 0)
    }
}
