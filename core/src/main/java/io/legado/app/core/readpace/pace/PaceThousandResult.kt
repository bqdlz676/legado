package io.legado.app.core.readpace.pace

/**
 * 每千字耗时估计结果载体。
 *
 * 为什么耗时与汇总量、样本数、离群数、状态捆在同一类型：上层渲染必须同时知道「耗时多少、
 * 由几条样本算出、剔了几条离群、能不能信」；拆开返回容易出现取值了却漏判状态的错位。
 *
 * @param msPerThousandWords 估算每千字耗时（毫秒）；样本不足时恒为默认值，不做除零
 * @param totalWords 纳入汇总的有效字数之和
 * @param totalMs 纳入汇总的有效时长之和（毫秒）
 * @param sampleCount 纳入汇总的有效样本条数（剔除离群后）
 * @param outlierCount 被判离群剔除的样本条数
 * @param status 样本充分性标记；[PaceThousandStatus.Insufficient] 时耗时为默认值
 * @param traces 剔除 / 回落留痕列表，按处理顺序排列
 */
data class PaceThousandResult(
    val msPerThousandWords: Long,
    val totalWords: Long,
    val totalMs: Long,
    val sampleCount: Int,
    val outlierCount: Int,
    val status: PaceThousandStatus,
    val traces: List<PaceThousandTrace>,
)
