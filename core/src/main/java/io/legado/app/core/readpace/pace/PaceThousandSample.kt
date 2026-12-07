package io.legado.app.core.readpace.pace

/**
 * 每千字耗时样本：一段阅读读了多少字、花了多少毫秒。
 *
 * 为什么与 `core.readingtime.pace.PaceSample` 分 FQN：本件口径是「毫秒 / 千字」，且上游要做
 * 离群剔除与默认回落；既有件口径是「字 / 分钟」，两套口径不可互相赋值，按批单 DUP 行隔离。
 *
 * @param sampleId 样本标识；离群 / 无效留痕回源用
 * @param words 该段读完的字数；小于等于 0 视为缺字数，估算层按无效样本排除
 * @param durationMs 该段耗时（毫秒）；小于等于 0 视为零时长，估算层按无效样本排除
 */
data class PaceThousandSample(
    val sampleId: String,
    val words: Long,
    val durationMs: Long,
)
