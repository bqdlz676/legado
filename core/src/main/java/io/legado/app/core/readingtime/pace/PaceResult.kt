package io.legado.app.core.readingtime.pace

/**
 * 效率估算结果载体。
 *
 * 为什么速率与汇总量、样本数、状态捆在同一类型：上层渲染时必须同时知道「速率多少、
 * 由多少样本算出、能不能信」；拆开返回容易出现速率取了值、状态却漏判的错位。
 *
 * @param wordsPerMinute 估算字数 / 分钟；样本不足或分钟数为 0 时恒为 0.0，不做除零
 * @param totalWords 纳入汇总的有效字数之和
 * @param totalMs 纳入汇总的有效时长之和（毫秒）
 * @param sampleCount 纳入汇总的有效样本条数
 * @param status 样本充分性标记；[PaceStatus.Insufficient] 时 [wordsPerMinute] 不可信
 */
data class PaceResult(
    val wordsPerMinute: Double,
    val totalWords: Long,
    val totalMs: Long,
    val sampleCount: Int,
    val status: PaceStatus,
)
