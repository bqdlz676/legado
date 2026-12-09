package io.legado.app.core.host.readtimer

/**
 * 阅读计时批次统计：汇总一批计时结果的状态分布与总净时长。
 * 为什么统计独立成类：Host 只做单条判定，批次口径（各状态计数、净时长合计、合法占比）在此集中约束。
 * 适用条件：空列表返回零值统计，禁止除零、禁止抛异常。
 */
class ReadTimerStats {

    /** 批次汇总记录：各状态计数与净时长合计；分布表为空时兜底空 Map。 */
    data class TimerSummary(
        val total: Int,
        val running: Int,
        val paused: Int,
        val backgrounded: Int,
        val overLimit: Int,
        val invalid: Int,
        val totalNetMs: Long,
        val distribution: Map<String, Int>,
    )

    /**
     * 汇总一批计时结果。
     * 为什么净时长合计按状态口径取数：OverLimit 取截断值、Invalid 取 0，避免超限值重复放大。
     */
    fun summarize(results: List<TimerResult>): TimerSummary {
        val host = ReadTimerHost()
        var running = 0
        var paused = 0
        var backgrounded = 0
        var overLimit = 0
        var invalid = 0
        var totalNet = 0L
        results.forEach { result ->
            when (result) {
                is TimerResult.Running -> running += 1
                is TimerResult.Paused -> paused += 1
                is TimerResult.Backgrounded -> backgrounded += 1
                is TimerResult.OverLimit -> overLimit += 1
                is TimerResult.Invalid -> invalid += 1
            }
            totalNet += host.netMsOf(result)
        }
        return TimerSummary(
            total = results.size,
            running = running,
            paused = paused,
            backgrounded = backgrounded,
            overLimit = overLimit,
            invalid = invalid,
            totalNetMs = totalNet,
            distribution = results.groupingBy { it::class.simpleName ?: "?" }.eachCount(),
        )
    }

    /** 统计指定状态的条数：验收要逐个核对四类边界是否都被触发过。 */
    fun countByType(results: List<TimerResult>, match: (TimerResult) -> Boolean): Int =
        results.count(match)

    /** 合法阅读中占比：未触边界的条目比例；空列表返回 0.0。 */
    fun runningRate(results: List<TimerResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it is TimerResult.Running }.toDouble() / results.size
    }

    /** 是否出现过任一非法计时：供质检判断批次要不要回看采集。 */
    fun hasAnyInvalid(results: List<TimerResult>): Boolean =
        results.any { it is TimerResult.Invalid }

    /** 边界态条目数：除 Running 外的合计，与 runningRate 互为印证。 */
    fun boundaryCount(results: List<TimerResult>): Int =
        results.count { it !is TimerResult.Running }

    /** 总净时长：整批结果的净时长累加，空列表为 0。 */
    fun totalNetMs(results: List<TimerResult>): Long {
        val host = ReadTimerHost()
        return results.sumOf { host.netMsOf(it) }
    }
}
