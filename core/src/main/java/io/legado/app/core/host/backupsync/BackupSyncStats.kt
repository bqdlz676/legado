package io.legado.app.core.host.backupsync

/**
 * 备份同步统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 冲突态下被拦的 Upload / Download、非法条目与未决冲突解析；
 * - 跳过数 = 两侧修订号相等且 hash 相同、无需动作的条目（判据①）；
 * - 钳制数 = 搬运字节为负或超 [BYTES_CAP] 被截断的次数（判据③）；
 * - 解决数 = ResolveConflict 成功移出 conflicts 的条目（判据⑤）；
 * - 无待办数 = 一次 Scan 后既无待办也无冲突，直接落 DONE（判据④）；
 * - 成功数 = 被接受并改了状态的事件。
 * 本包无合并 / 补桶支路，对应字段位不设。
 */
data class BackupSyncStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val skippedCount: Int = 0,
    val clampedCount: Int = 0,
    val resolvedCount: Int = 0,
    val noopCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "skippedCount" to skippedCount,
        "clampedCount" to clampedCount,
        "resolvedCount" to resolvedCount,
        "noopCount" to noopCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无搬运」。 */
        val Empty: BackupSyncStats = BackupSyncStats()
    }
}
