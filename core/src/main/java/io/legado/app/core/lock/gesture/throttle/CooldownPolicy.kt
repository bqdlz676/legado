package io.legado.app.core.lock.gesture.throttle

/**
 * 冷却策略与退避窗口（W625 · 纯函数常量单一来源）。
 *
 * 〔规则口径·冻结〕连续失败达 [FAILURE_THRESHOLD] 进入冷却；冷却窗口按连败档位
 * 指数退避：基础窗口逐档翻倍，封顶 [MAX_COOLDOWN_MS]，避免越败等越久到不可用。
 * 〔为何指数退避〕线性退避对机器穷举约束弱，指数抬升让连续试错的等待成本快速放大；
 * 封顶则保证用户最坏情况仍可在有限时间后重试。
 */
object CooldownPolicy {

    /** 进入冷却的失败次数阈值（含）；达此值起后续尝试受时间窗约束。 */
    const val FAILURE_THRESHOLD: Int = 3

    /** 基础冷却窗口毫秒；第一次进冷却等待此值。 */
    const val BASE_COOLDOWN_MS: Long = 1_000L

    /** 退避倍率：每多一档连败，窗口翻倍。 */
    const val BACKOFF_FACTOR: Long = 2L

    /** 冷却窗口封顶毫秒；退避不得超过此值。 */
    const val MAX_COOLDOWN_MS: Long = 30_000L

    /**
     * 按连败次数算冷却窗口毫秒。
     *
     * @param failures 当前连续失败次数；负值钳 0，极大值按封顶档算
     * @return 退避窗口；未达阈值也返回建议窗口（是否进冷却由裁决层判定）
     */
    fun cooldownWindowMs(failures: Int): Long {
        val f = failures.coerceIn(FailureCounter.MIN_FAILURES, FailureCounter.MAX_FAILURES)
        if (f <= 0) return BASE_COOLDOWN_MS
        // 档位从 0 起：阈值档（第 3 次）为基础窗口，每多败一次翻倍。
        val tier = (f - FAILURE_THRESHOLD).coerceAtLeast(0)
        var window = BASE_COOLDOWN_MS
        repeat(tier) {
            window *= BACKOFF_FACTOR
            if (window >= MAX_COOLDOWN_MS) return MAX_COOLDOWN_MS // 封顶即出，不继续放大
        }
        return window.coerceAtMost(MAX_COOLDOWN_MS)
    }

    /** 是否达冷却阈值：次数 ≥ [FAILURE_THRESHOLD]。 */
    fun isCoolingDue(failures: Int): Boolean = failures >= FAILURE_THRESHOLD
}
