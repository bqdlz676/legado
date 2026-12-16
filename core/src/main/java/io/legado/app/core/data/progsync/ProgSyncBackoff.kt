package io.legado.app.core.data.progsync

import kotlin.math.pow

/**
 * 阅读进度云同步 · 离线重试指数退避常序列（纯 JVM 内核，常量集中登记）。
 *
 * 〔口径〕推送失败后不立刻重打，按失败次数指数退避：第 1 次重试等 [BASE_DELAY_MS]，
 * 之后每回翻一倍，封顶 [MAX_DELAY_MS]；超过 [MAX_ATTEMPTS] 次仍失败的条目留在队列里标
 * 死信原因，不丢（进程重启后仍在），等待下次网络恢复 / 手动触发再进重试。
 *
 * 〔为什么指数而不是固定间隔〕弱网下固定间隔会在断网期间持续打空请求、放大耗电与服务器
 * 压力；指数退避把重试间隔随失败次数拉长，封顶后不再无限增长。
 *
 * 〔序列取值〕attempt 从 1 起：1000 → 2000 → 4000 → 8000 → 16000（毫秒），
 * 第 6 次起被 [MAX_DELAY_MS] 截到 30000。单测逐档钉死这些取值。
 */
object ProgSyncBackoff {

    /** 首次重试基础间隔（毫秒）。 */
    const val BASE_DELAY_MS: Long = 1_000L

    /** 退避倍率：间隔 = 基础 × 倍率^(attempt-1)。 */
    const val MULTIPLIER: Double = 2.0

    /** 单次重试间隔上限（毫秒），防止长尾退避无限拉长。 */
    const val MAX_DELAY_MS: Long = 30_000L

    /** 同一条目进入死信留痕前的最大尝试次数。 */
    const val MAX_ATTEMPTS: Int = 5

    /**
     * 计算第 [attempt] 次失败后的等待间隔（毫秒）。
     *
     * @param attempt 已失败次数，从 1 起；小于 1 按 1 处理
     */
    fun delayMillis(attempt: Int): Long {
        val n = attempt.coerceAtLeast(1)
        val raw = BASE_DELAY_MS * MULTIPLIER.pow(n - 1)
        return raw.toLong().coerceAtMost(MAX_DELAY_MS)
    }

    /** 是否已达最大尝试次数（死信留痕，条目仍保留不删）。 */
    fun isDeadLetter(attempts: Int): Boolean = attempts >= MAX_ATTEMPTS
}
