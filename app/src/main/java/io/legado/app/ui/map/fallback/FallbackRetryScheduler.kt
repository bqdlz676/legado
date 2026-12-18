package io.legado.app.ui.map.fallback

/**
 * 重试调度端口（可注入）。
 *
 * 状态机只表达「多久之后再探一次」，真正排队到点由端口实现：生产实现走 Handler 或协程调度，
 * 测试实现把回调收进内存供断言。端口不读状态机内部字段，只接延迟与动作回调。
 */
interface FallbackRetryScheduler {

    /** 排一次延迟探活；[delayMillis] 由退避档位给出，[action] 到点执行。 */
    fun scheduleRetry(delayMillis: Long, action: () -> Unit)

    /** 取消未到点的重试：后端恢复、用户切走页面或重试次数用尽时清场。 */
    fun cancelPending()
}

/**
 * 指数退避档位配置；配置缺失回落 [DEFAULT] 内置默认值，不允许空配置把状态机卡在首探。
 *
 * [maxAttempts] 是自动重试次数上限：用尽后保持水墨可读（kill switch），不再自动排队，
 * 等下一次外部探活入口（用户手动恢复 / 页面重新进入）。
 */
data class FallbackBackoff(
    val baseDelayMillis: Long,
    val factor: Double,
    val maxDelayMillis: Long,
    val maxAttempts: Int,
) {

    companion object {

        /** 内置默认档：首探 800ms，1.6 倍退避，单次延迟上限 8s，最多 5 次自动重试。 */
        val DEFAULT: FallbackBackoff = FallbackBackoff(
            baseDelayMillis = 800L,
            factor = 1.6,
            maxDelayMillis = 8_000L,
            maxAttempts = 5,
        )
    }

    /** 第 [attempt] 次（从 1 起算）重试延迟；指数退避夹到上限，负值档回落首档。 */
    fun delayFor(attempt: Int): Long {
        val index = (attempt - 1).coerceAtLeast(0)
        val raw = baseDelayMillis * Math.pow(factor, index.toDouble())
        return raw.toLong().coerceIn(baseDelayMillis, maxDelayMillis)
    }
}
