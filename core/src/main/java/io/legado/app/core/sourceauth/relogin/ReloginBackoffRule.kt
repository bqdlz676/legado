package io.legado.app.core.sourceauth.relogin

/**
 * 重新登录失败退避规则；构造即校验，非法参数直接拒绝，不在运行期静默放宽。
 * 纯 JVM：参数全部为基础类型，不读系统时钟。
 *
 * @param baseDelayMs 首次失败后的基准退避（毫秒）；不得为负。
 * @param backoffFactor 指数底数；不得小于 1.0，小于 1 会让退避逐次缩短，失去退避意义。
 * @param maxDelayMs 单次普通退避封顶（毫秒）；不得小于基准退避。
 * @param escalateThreshold 连续失败达到该次数即升级提示档；至少 1。
 * @param escalatedDelayMs 升级档固定退避（毫秒）；连败说明站点持续拦登录，给长冷却而不是继续小步试探。
 * @param maxFailures 连败上限；达到后不再退避，判耗尽，提示人工介入。
 */
data class ReloginBackoffRule(
    val baseDelayMs: Long,
    val backoffFactor: Double,
    val maxDelayMs: Long,
    val escalateThreshold: Int,
    val escalatedDelayMs: Long,
    val maxFailures: Int,
) {
    init {
        require(baseDelayMs >= 0) { "baseDelayMs 不得为负" }
        require(backoffFactor >= 1.0) { "backoffFactor 不得小于 1.0" }
        require(maxDelayMs >= baseDelayMs) { "maxDelayMs 不得小于 baseDelayMs" }
        require(escalateThreshold >= 1) { "escalateThreshold 至少为 1" }
        require(escalatedDelayMs >= 0) { "escalatedDelayMs 不得为负" }
        require(maxFailures >= 1) { "maxFailures 至少为 1" }
        // 升级阈值不得高于耗尽上限：否则升级档成为死分支，连败直接跳耗尽。
        require(escalateThreshold <= maxFailures) { "escalateThreshold 不得大于 maxFailures" }
    }

    companion object {
        /** 出厂默认：1 秒起步、2 倍指数、30 秒封顶、3 连败升级、5 分钟升级冷却、6 连败耗尽。 */
        fun default(): ReloginBackoffRule = ReloginBackoffRule(
            baseDelayMs = 1_000L,
            backoffFactor = 2.0,
            maxDelayMs = 30_000L,
            escalateThreshold = 3,
            escalatedDelayMs = 300_000L,
            maxFailures = 6,
        )
    }
}
