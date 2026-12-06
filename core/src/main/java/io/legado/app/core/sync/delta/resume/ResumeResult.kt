package io.legado.app.core.sync.delta.resume

/**
 * 续传状态机转移结果（sealed 两态：合法转移 / 非法转移被拒）。
 *
 * 为什么非法转移单独成态而不是返回原状态：上层要能区分「状态没变是因为被拒绝」与
 * 「状态本来就没变」，拒绝分支必须带非空原因，便于同步日志定位非法触发。
 */
sealed class ResumeResult {

    /** 合法转移已落态：[newState] 为目标态，[offset] 为转移后断点偏移，[atMs] 为入参时间戳。 */
    data class Transitioned(
        val newState: ResumeState,
        val offset: Long,
        val notes: List<ResumeNote>,
        val reason: String,
        val atMs: Long,
    ) : ResumeResult()

    /** 非法转移：状态保持 [state] 不变，[reason] 说明被拒原因与该态允许的事件。 */
    data class Rejected(
        val state: ResumeState,
        val reason: String,
    ) : ResumeResult()
}

/**
 * 转移过程留痕项；枚举可穷举，便于单测逐分支断言。
 */
enum class ResumeNote {
    /** 新会话启动，偏移归零。 */
    FreshStart,

    /** 分片到达，断点偏移向前推进。 */
    OffsetAdvanced,

    /** 偏移超出总长度，已回 0 并留痕。 */
    OffsetOutOfBoundReset,

    /** 偏移为负，已钳到 0 并留痕。 */
    NegativeOffsetClamped,

    /** 失败重试，从上次断点偏移继续续传。 */
    ResumedFromOffset,

    /** 全部收齐，进入完成态。 */
    Completed,

    /** 传输失败，进入失败态并保留断点。 */
    Failed,

    /** 复位回未开始态，偏移归零。 */
    ResetToIdle,
}
