package io.legado.app.core.readingtime.pace

/**
 * 一段阅读效率样本：某段会话读了多少字、花了多少毫秒。
 *
 * 为什么字数与时长成对入参：效率估算必须同源——同一批样本的字数和时长不可拆开来自
 * 两次上报；捆成一条样本，估算层才能按样本逐条过滤脏值。
 *
 * @param sampleId 样本标识；留痕 / 回源用
 * @param words 该段读完的字数；小于 0 视为缺字数，估算层按无效样本排除
 * @param durationMs 该段耗时（毫秒）；小于等于 0 视为零分钟，估算层按无效样本排除
 */
data class PaceSample(
    val sampleId: String,
    val words: Long,
    val durationMs: Long,
)
