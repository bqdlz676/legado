package io.legado.app.core.importsdeepen.progress

/**
 * 进度快照：四计数 + 失败原因分组 + 进度分位 + 空批次标记 + 人话消息。
 *
 * 为什么快照不可变：进度是只增不改的流，每次 snapshot 出一份新报告；接线层拿旧报告回滚
 * 计数也不会影响跟踪器内部状态，避免 UI 与内核互相污染。
 */
data class ProgressReport(
    val count: ProgressCount,
    /** 失败按原因分组：原因归一到短标签，同原因累加；键稳定、值只增。 */
    val failureGroups: Map<String, Int>,
    /** 进度分位 0.0..1.0；空批次为 0.0；单调不回退。 */
    val progress: Double,
    /** 是否空批次：总数 0 且已处理 0。 */
    val isEmptyBatch: Boolean,
    /** 人话消息：空批次给「无内容」，其余给进度描述。 */
    val message: String,
    /** 快照对应时刻，由调用方经 nowMs 传入；内核不读系统钟。 */
    val updatedAtMs: Long,
) {
    companion object {
        /** 空批次固定文案：不随语言环境在本件内拼装，上层可替换。 */
        const val EMPTY_MESSAGE = "无内容"
    }
}
