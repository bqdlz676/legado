package io.legado.app.core.host.importqueue

/**
 * 导入队列统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * - 事件总数 = Host 收到的每一条事件；
 * - 拒数 = 标识不存在、非运行任务收口等被拒收事件；
 * - 非法数 = 空标识 / 空路径等非法入参；
 * - 去重数 = 入队时命中同路径重复、未新增任务的次数；
 * - 抢占数 = 已有运行任务被置回排队的次数。
 * 本包无跳过 / 钳制支路，对应语义不设字段。
 */
data class ImportQueueStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val duplicateCount: Int = 0,
    val preemptedCount: Int = 0,
) {

    /** 累计计数回拷；只读快照之外的唯一变更入口。 */
    fun copy(
        eventTotal: Int = this.eventTotal,
        rejectedCount: Int = this.rejectedCount,
        invalidCount: Int = this.invalidCount,
        duplicateCount: Int = this.duplicateCount,
        preemptedCount: Int = this.preemptedCount,
    ): ImportQueueStats = ImportQueueStats(
        eventTotal = eventTotal,
        rejectedCount = rejectedCount,
        invalidCount = invalidCount,
        duplicateCount = duplicateCount,
        preemptedCount = preemptedCount,
    )

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "duplicateCount" to duplicateCount,
        "preemptedCount" to preemptedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: ImportQueueStats = ImportQueueStats()
    }
}
