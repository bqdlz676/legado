package io.legado.app.core.host.sandboxturn

/**
 * 沙盘回合统计快照（只读累计，不参与状态判定）。
 *
 * 口径（本包子集）：
 * - eventTotal：Host 收到的每一条事件；
 * - rejectedCount：被拒绝的结算 / 回退次数；
 * - clampedCount：强度越界被钳制到 [0,100] 的次数；
 * - evictedCount：快照栈超限逐出最旧快照的次数；
 * - resolvedCount：校验通过并真正落账的结算次数。
 *
 * 包 B / 包 C 各自取自己的统计子集，键名稳定，供后续接线观测打点。
 */
data class SandboxTurnStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val clampedCount: Int = 0,
    val evictedCount: Int = 0,
    val resolvedCount: Int = 0,
) {

    /** 只读快照：键名稳定，不随实现漂移。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "clampedCount" to clampedCount,
        "evictedCount" to evictedCount,
        "resolvedCount" to resolvedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SandboxTurnStats = SandboxTurnStats()
    }
}
