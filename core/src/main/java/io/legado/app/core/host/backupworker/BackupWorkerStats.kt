package io.legado.app.core.host.backupworker

/**
 * 备份分片工作统计快照（只读累计，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 不存在 / 已完成 id、暂停态丢弃、非运行态接单；
 * 非法数 = 分片 bytes 为负被按 0 收的次数；钳制数 = doneBytes 超出 totalBytes 被钳的次数；
 * 完成数 = 全部完成自动进 DONE 的次数；成功数 = 被接受并改了状态的事件。
 * 本包无逐出 / 覆盖 / 兜底子集，对应键位恒为 0，保留字段位以对齐契约。
 */
data class BackupWorkerStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val finishedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "finishedCount" to finishedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: BackupWorkerStats = BackupWorkerStats()
    }
}
