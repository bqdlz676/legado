package io.legado.app.core.host.texttransform

/**
 * 文本变换统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 空栈回退等找不到可回退步骤的动作；
 * - 幂等数 = 同种类二次应用结果未变、未入栈的次数（判据②）；
 * - 未命中数 = 繁简变换遇到映射表未覆盖汉字的次数（判据⑥ Degraded 依据）。
 * 本包无改名 / 独占支路，对应字段不设。
 */
data class TextTransformStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val idempotentCount: Int = 0,
    val missedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "idempotentCount" to idempotentCount,
        "missedCount" to missedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TextTransformStats = TextTransformStats()
    }
}
