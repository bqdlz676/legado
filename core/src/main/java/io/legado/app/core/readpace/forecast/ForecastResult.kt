package io.legado.app.core.readpace.forecast

/**
 * 完成时刻估算结果载体。
 *
 * 为什么时刻与剩余时长、跨日天数、节奏参考值捆在同一类型：上层提示必须同时知道「何时
 * 读完、还要多久、跨不跨日、节奏能不能信」；拆开返回容易出现取了时刻却漏判跨日的错位。
 *
 * @param status 估算状态；[ForecastStatus.Uncertain] 时时刻 / 时长 / 天数均为兜底值
 * @param finishAtMs 估算完成时刻（epoch 毫秒）；不确定态恒等于 [nowMs] 入参或 0
 * @param remainingMs 按今日节奏估算的剩余耗时（毫秒）；不确定态为 0
 * @param daysAhead 跨日天数；当日读完为 0，跨日为完成日与今日的日序号差；不确定态为 0
 * @param wordsPerMinute 参考节奏（字 / 分钟，由今日样本折算）；不确定态为 0
 * @param reason 不确定 / 兜底原因说明；正常态为空串
 */
data class ForecastResult(
    val status: ForecastStatus,
    val finishAtMs: Long,
    val remainingMs: Long,
    val daysAhead: Int,
    val wordsPerMinute: Long,
    val reason: String,
)
