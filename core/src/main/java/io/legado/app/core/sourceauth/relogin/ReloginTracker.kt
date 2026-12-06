package io.legado.app.core.sourceauth.relogin

/**
 * 重新登录失败追踪器（纯计算对象，纯 JVM，可纯 JVM 单测）。
 *
 * 为什么归 core：连败到第几档、退避多久、是否耗尽，是给定计数与规则后的纯规则判定；
 * 不接视图、不读时钟（裁决时刻由 nowMs 入参传入）、不打日志、不调随机数、不做抖动。
 *
 * 〔确定性口径〕
 * - 裁决优先级（高到低）：耗尽 > 升级 > 普通指数退避；耗尽后不再给退避时长。
 * - 普通档按连败次序指数增长，超过封顶即截断；升级档固定长冷却，不再放大。
 * - 成功即整份状态复位：上次连败与退避标记全部失效，保留旧值会让下一段会话误判还在冷却。
 */
object ReloginTracker {

    /**
     * 记录一次失败并裁决下一次重试策略。
     *
     * @param state 当前会话状态；入参不被原地修改，更新后状态挂在回执上
     * @param rule 退避规则参数
     * @param nowMs 裁决时刻（毫秒），由接线层传入，本件不读系统钟
     */
    fun recordFailure(
        state: ReloginState,
        rule: ReloginBackoffRule,
        nowMs: Long,
    ): ReloginDecision {
        val consecutive = state.consecutiveFailures + 1
        val total = state.totalFailures + 1

        // 耗尽优先：达到连败上限不再自动重试，避免对端被持续敲打。
        if (consecutive >= rule.maxFailures) {
            val updated = state.copy(
                consecutiveFailures = consecutive,
                totalFailures = total,
                lastBackoffMs = 0L,
            )
            val trace = ReloginTrace(
                level = ReloginLevel.EXHAUSTED,
                consecutiveFailures = consecutive,
                backoffMs = 0L,
                note = "连败 ${consecutive} 次达上限，不再自动重试，等待人工介入",
                decidedAtMs = nowMs,
            )
            return ReloginDecision(
                proceed = false,
                backoffMs = 0L,
                level = ReloginLevel.EXHAUSTED,
                note = trace.note,
                state = updated,
                trace = trace,
                decidedAtMs = nowMs,
            )
        }

        // 升级档：连败成趋势，固定长冷却并给上层升级提示，跳过本次指数放大。
        if (consecutive >= rule.escalateThreshold) {
            val updated = state.copy(
                consecutiveFailures = consecutive,
                totalFailures = total,
                lastBackoffMs = rule.escalatedDelayMs,
            )
            val trace = ReloginTrace(
                level = ReloginLevel.ESCALATED,
                consecutiveFailures = consecutive,
                backoffMs = rule.escalatedDelayMs,
                note = "连续 ${consecutive} 次失败，升级长冷却 ${rule.escalatedDelayMs}ms，提示稍后再试",
                decidedAtMs = nowMs,
            )
            return ReloginDecision(
                proceed = true,
                backoffMs = rule.escalatedDelayMs,
                level = ReloginLevel.ESCALATED,
                note = trace.note,
                state = updated,
                trace = trace,
                decidedAtMs = nowMs,
            )
        }

        // 普通档：base × factor^(连败-1)，超过封顶即截断。
        val backoff = exponential(rule.baseDelayMs, rule.backoffFactor, consecutive, rule.maxDelayMs)
        val capped = backoff >= rule.maxDelayMs && consecutive > 1
        val updated = state.copy(
            consecutiveFailures = consecutive,
            totalFailures = total,
            lastBackoffMs = backoff,
        )
        val trace = ReloginTrace(
            level = ReloginLevel.NORMAL,
            consecutiveFailures = consecutive,
            backoffMs = backoff,
            note = if (capped) "指数值超过上限，封顶到 ${backoff}ms" else "指数退避 ${backoff}ms",
            decidedAtMs = nowMs,
        )
        return ReloginDecision(
            proceed = true,
            backoffMs = backoff,
            level = ReloginLevel.NORMAL,
            note = trace.note,
            state = updated,
            trace = trace,
            decidedAtMs = nowMs,
        )
    }

    /**
     * 记录一次成功：失败计数全部清零，回到全新会话状态。
     *
     * 为什么不保留总败：成功代表登录链路已恢复，本段失败历史不再参与退避裁决；
     * 需要长期复盘的统计由上层另建归档，不混在退避状态里。
     */
    fun recordSuccess(): ReloginState = ReloginState.fresh()

    /** 指数增长：base × factor^(n-1)；循环内一旦超过封顶即停止放大，避免 Double 溢出。 */
    private fun exponential(
        base: Long,
        factor: Double,
        failureIndex: Int,
        maxDelayMs: Long,
    ): Long {
        if (failureIndex <= 1) return base
        var delay = base.toDouble()
        repeat(failureIndex - 1) {
            delay *= factor
            if (delay > maxDelayMs) return maxDelayMs
        }
        return delay.toLong()
    }
}
