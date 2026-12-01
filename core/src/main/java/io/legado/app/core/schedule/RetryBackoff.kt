package io.legado.app.core.schedule

import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * 重试与退避策略（纯函数算下一次尝试时刻，零线程、零随机直读）。
 *
 * 为什么归 core：退避延迟 = 基数 × 指数因子^次数 × 抖动区间，是纯算术规则，可在纯 JVM
 * 下单测；随机源走注入端口 [JitterPort]，测试缝固定 0.0 / 1.0 即可钉住抖动上下界的精确值。
 *
 * 〔退避口径〕指数退避：`raw = base × factor^attempt`； capped 到 [BackoffPolicy.maxDelayMs]；
 * 等量抖动落在 `[capped*(1-ratio), capped]` 区间，`ratio = 0` 退化为纯指数退避。
 * 本件不记录失败历史、不判定该不该重试，只给「第 attempt 次失败后等多久」。
 */
object RetryBackoff {

    /**
     * 算第 [attempt] 次失败后的下一次退避延迟（毫秒）。
     *
     * @param attempt 已失败次数；< 0 按 0 处理（第 0 次 = 首次退避）。
     * @param policy 退避策略参数。
     * @param jitter 随机端口；生产实现接平台随机源，测试实现返回固定单位值。
     * @return 延迟毫秒（≥0）；基数 ≤ 0 时返回 0。
     */
    fun nextDelayMs(attempt: Int, policy: BackoffPolicy, jitter: JitterPort): Long {
        val base = policy.baseDelayMs.coerceAtLeast(0L)
        if (base == 0L) return 0L

        val attemptN = attempt.coerceAtLeast(0)
        val factor = if (policy.factor > 0.0) policy.factor else 2.0
        val ceiling = policy.maxDelayMs.coerceAtLeast(base).toDouble()

        val raw = base * factor.pow(attemptN.toDouble())
        val capped = raw.coerceAtMost(ceiling)

        val ratio = policy.jitterRatio.coerceIn(0.0, 1.0)
        val unit = jitter.nextUnit().coerceIn(0.0, 1.0)
        // 等量抖动：ratio=0 时 delay=capped；ratio=1 时 delay=capped*unit（[0, capped]）。
        val delay = capped * (1.0 - ratio + ratio * unit)
        return delay.roundToLong().coerceAtLeast(0L)
    }

    /**
     * 算下一次尝试时刻：失败时刻 + 退避延迟。
     *
     * @param failedAt 本次失败时刻（epoch 毫秒，调用方注入）。
     * @param attempt 已失败次数；口径同 [nextDelayMs]。
     * @param policy 退避策略参数。
     * @param jitter 随机端口。
     */
    fun nextAttemptAt(
        failedAt: Long,
        attempt: Int,
        policy: BackoffPolicy,
        jitter: JitterPort,
    ): Long = failedAt + nextDelayMs(attempt, policy, jitter)
}

/**
 * 抖动随机端口（可注入接缝）。
 *
 * 为什么单列端口：退避要可测确定性——直调 `Random` 单测无法断言精确值；注入后测试缝
 * 返回固定单位值，生产实现再接平台随机源。
 */
interface JitterPort {

    /** 下一个抖动随机单位，约定返回 [0.0, 1.0)；越界值由退避侧夹取，端口自身不校验。 */
    fun nextUnit(): Double
}

/**
 * 退避策略参数（不可变）。
 *
 * @param baseDelayMs 首次退避基数（毫秒）；≤0 时退避延迟恒 0。
 * @param maxDelayMs 退避上限（毫秒）；小于基数时按基数兜底。
 * @param factor 指数因子；≤0 时回退 2.0。
 * @param jitterRatio 抖动占比 [0.0, 1.0]；0 = 纯指数，1 = 全抖动。
 */
data class BackoffPolicy(
    val baseDelayMs: Long,
    val maxDelayMs: Long,
    val factor: Double = 2.0,
    val jitterRatio: Double = 0.2,
)
