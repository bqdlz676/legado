package io.legado.app.core.a2.host2

/**
 * 主机层计数只读快照：校验总量、allowed / denied / throttled / invalid 支路。
 * 与既有统计快照同口径：不可变一帧，对账不读到半更新的数字。
 *
 * @param checks 主机决策总次数（放行 + 拒绝 + 限流）。
 * @param allowed 白名单放行次数。
 * @param denied 白名单拒绝次数。
 * @param throttled 令牌桶限流次数。
 * @param invalid 装配期跳过的非法规则条数；不计入主机决策总量。
 */
data class HostStats(
    val checks: Long,
    val allowed: Long,
    val denied: Long,
    val throttled: Long,
    val invalid: Long,
) {

    companion object {
        /** 空基线：五项归零。 */
        val Empty: HostStats = HostStats(0, 0, 0, 0, 0)
    }
}

/** 可变累加器：名单判定与限流决策点就地递增，取 [snapshot] 冻结一帧上报；本层不做决策。 */
class HostStatsRecorder {

    private var checks = 0L
    private var allowed = 0L
    private var denied = 0L
    private var throttled = 0L
    private var invalid = 0L

    /** 登记一次白名单放行；计入校验总量。 */
    fun recordAllowed() {
        checks++
        allowed++
    }

    /** 登记一次白名单拒绝；计入校验总量。 */
    fun recordDenied() {
        checks++
        denied++
    }

    /** 登记一次限流；计入校验总量。 */
    fun recordThrottled() {
        checks++
        throttled++
    }

    /** 登记一条装配期跳过的非法规则；属配置质量问题，不计入主机决策总量。 */
    fun recordInvalidRule() { invalid++ }

    /** 取当前计数只读快照。 */
    fun snapshot(): HostStats = HostStats(checks, allowed, denied, throttled, invalid)
}
