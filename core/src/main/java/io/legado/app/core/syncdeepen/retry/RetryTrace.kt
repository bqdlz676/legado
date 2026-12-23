package io.legado.app.core.syncdeepen.retry

/**
 * 重试裁决原因：指数退避 / 封顶 / 长冷却 / 耗尽 / 成功清零。
 * 为什么外露枚举：调度层按原因穷举展示本次重试走向；自由字符串拼错会静默漏判口径。
 */
enum class RetryReason {
    /** 正常指数退避，未触封顶。 */
    Exponential,

    /** 指数值超过单次上限，已封顶到 maxDelayMs。 */
    Capped,

    /** 连续失败达阈值，进入长冷却。 */
    LongCooldown,

    /** 已达最大尝试次数，不再退避。 */
    Exhausted,

    /** 本次成功，失败计数已清零。 */
    Succeeded,
}

/**
 * 一条重试留痕：原因 + 尝试序号 + 退避时长 + 裁决时刻 + 人读说明；不可变。
 * @param reason 裁决原因，见 [RetryReason]。
 * @param attempt 决策时的已尝试次数。
 * @param backoffMs 本次给出的退避时长（毫秒）；耗尽 / 成功为 0。
 * @param decidedAtMs 裁决时刻（毫秒），由调用方入参，本件不读系统时钟。
 * @param note 说明文本，只供回放展示。
 */
data class RetryTrace(
    val reason: RetryReason,
    val attempt: Int,
    val backoffMs: Long,
    val decidedAtMs: Long,
    val note: String,
)
