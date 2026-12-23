package io.legado.app.core.annotfold.summary

/**
 * 提炼留痕条目：一次处置的口径快照 + 原因。
 *
 * 为什么留痕：回落首句、空兜底、超长截断不静默发生；原值口径完整保留，上层可回显
 * 「这条摘要从哪来、有没有被截」，符合不空白态、不丢身份的口径。
 *
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 * @param detail 补充细节（如原长 / 截断后长度），空串表示无补充
 */
data class DistillTrace(
    val reason: String,
    val detail: String,
)

/**
 * 摘要提炼结果统计（不可变纯数据）。
 *
 * @param rawUsed 走自带摘要路径的条数
 * @param fallbackSentence 回落首句路径的条数
 * @param truncatedCount 发生超长截断的条数
 * @param emptyFallback 正文与自带摘要皆空、回落空串的条数
 * @param traces 全部处置留痕，按处置先后排列（确定性顺序，同输入两次调用逐字一致）
 */
data class SummaryReport(
    val rawUsed: Int,
    val fallbackSentence: Int,
    val truncatedCount: Int,
    val emptyFallback: Int,
    val traces: List<DistillTrace>,
)
