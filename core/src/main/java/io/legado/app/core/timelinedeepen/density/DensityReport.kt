package io.legado.app.core.timelinedeepen.density

/**
 * 密度带归集封闭结果：成功 / 空表 / 参数非法，三态互斥禁 `null`。
 *
 * 为什么封成 sealed：坏数据（空表、坏 id、非法桶宽 / 桶数上限）必须落到可回源的结果态，
 * 而不是抛异常或返回空列表让上层猜；调用方按分支穷尽处理，漏态编译期即可暴露。
 */
sealed interface DensityReport {

    /**
     * 成功：网格桶已全部生成（含空桶），时长守恒已按桶归集。
     *
     * @param bucketWidthMs 实际使用的桶宽（毫秒）；触发上限加宽时为加宽后的值
     * @param escalated 是否因桶数上限自动加宽桶宽；false 表示沿用入参桶宽
     * @param totalEvents 入参事件总数（与回执桶内事件命中次数无关，跨桶事件会被多桶计数）
     * @param totalDurationMs 入参事件时长合计（归一后），全桶时长之和与此相等
     * @param buckets 网格桶序列，按时间升序；空桶原位保留，不跳号
     * @param recordedAtMs 回执时间戳；由接线层以 `nowMs` 传入，本件不读系统钟
     */
    data class Success(
        val bucketWidthMs: Long,
        val escalated: Boolean,
        val totalEvents: Int,
        val totalDurationMs: Long,
        val buckets: List<DensityBucket>,
        val recordedAtMs: Long,
    ) : DensityReport

    /**
     * 空表：入参事件表为空，出空回执而非崩溃或捏造空桶。
     *
     * @param reason 空表原因短句（中文，可回源展示）
     */
    data class Empty(val reason: String) : DensityReport

    /**
     * 参数非法：桶宽 ≤ 0、桶数上限 < 1，或存在空 id / 重复 id。
     *
     * @param reason 非法原因短句（中文，可回源展示）
     * @param badIds 坏 id 清单（空白 / 重复），去重升序留痕；参数数值非法时为空列表
     */
    data class InvalidParameter(
        val reason: String,
        val badIds: List<String>,
    ) : DensityReport
}
