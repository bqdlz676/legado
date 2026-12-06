package io.legado.app.core.port.impl.guard

/**
 * 守卫档调用计数器：总调用次数与失败次数分别计数，数值以 [Long] 承载、按入参推进。
 *
 * 为什么单列计数器而不是各守卫件自带字段：三件守卫端口的留痕口径必须一致（总次数 / 失败次数 /
 * 成功次数可推），集中本件后阈值告警、测试断言都复用同一组读数；计数纯内存累加，不读系统时钟、
 * 不碰 IO / 随机。
 *
 * 边界口径：
 * - 推进入参为 [Long]；负值入参钳 0（不把计数推成负数，不抛异常）；
 * - 失败次数 ≤ 总调用次数；成功次数 = 总调用 − 失败，不另存第三份状态；
 * - [reset] 归零，供复用件在用例间清空读数。
 */
class CallCounter {

    /** 总调用次数（含失败与成功）。 */
    private var calls: Long = 0L

    /** 失败次数（参数被守卫收敛、或下游回失败 / 未就绪 / 未知分型）。 */
    private var failures: Long = 0L

    /** 登记一次调用；[delta] 为推进量，负值钳 0。 */
    fun recordCall(delta: Long = 1L) {
        calls += delta.coerceAtLeast(0L)
    }

    /** 登记一次失败；[delta] 为推进量，负值钳 0；失败计数不超过总调用计数。 */
    fun recordFailure(delta: Long = 1L) {
        failures += delta.coerceAtLeast(0L).coerceAtMost(calls - failures)
    }

    /** 总调用次数读数。 */
    fun calls(): Long = calls

    /** 失败次数读数。 */
    fun failures(): Long = failures

    /** 成功次数读数：总调用 − 失败，不独立存状态。 */
    fun successes(): Long = calls - failures

    /** 归零：总次数与失败次数同时清空。 */
    fun reset() {
        calls = 0L
        failures = 0L
    }
}
