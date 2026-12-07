package io.legado.app.core.readpace.forecast

/**
 * 完成时刻估算入参：剩余字数、本日已读节奏与当前时刻。
 *
 * 为什么当前时刻由入参传入：纯 JVM 层不读系统时钟；同一份入参两次估算结果必须完全一致，
 * 离线可重放、测试可固定断言。
 *
 * @param bookId 书标识；估算结果回源用
 * @param remainingWords 尚未读完的字数；小于等于 0 视为已读完
 * @param readWordsToday 本日已读字数；小于等于 0 视为今日无节奏样本
 * @param elapsedMsToday 本日已读时长（毫秒）；小于等于 0 视为时长不可用
 * @param nowMs 当前时刻（epoch 毫秒）；小于 0 视为时刻非法，回落不确定态
 * @param offsetSeconds 本地日界相对 UTC 的偏移秒数（如东八区 28800），用于跨日判定
 */
data class ForecastRequest(
    val bookId: String,
    val remainingWords: Long,
    val readWordsToday: Long,
    val elapsedMsToday: Long,
    val nowMs: Long,
    val offsetSeconds: Long = 8L * 3_600L,
)
