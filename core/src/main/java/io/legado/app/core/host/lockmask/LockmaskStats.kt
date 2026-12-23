package io.legado.app.core.host.lockmask

/**
 * 擦除计划统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 重复序号 / 擦完再推进；
 * 非法数 = 字节数非正；成功数 = 被接受并改了状态；推进数 = 实际擦除格数；
 * 密文块数 / 明文块数 = 最近一次计划内的类别合计。
 */
data class LockmaskStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val advanceCount: Int = 0,
    val ciphertextCount: Int = 0,
    val plaintextCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
        "advanceCount" to advanceCount,
        "ciphertextCount" to ciphertextCount,
        "plaintextCount" to plaintextCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: LockmaskStats = LockmaskStats()
    }
}
