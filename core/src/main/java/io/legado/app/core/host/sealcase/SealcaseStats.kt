package io.legado.app.core.host.sealcase

/**
 * 印匣统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空匣开合 / Failed 挡回；
 * 非法数 = 输入含非有限浮点；兜底数 = 空白印章名回填「无名章」；
 * 钳制数 = 尺寸越界被钳回；去重数 = 同隔层序号重复被保留先到者；
 * 截断数 = 印章超 8 枚裁掉小印；成功数 = 被接受并改了状态的事件。
 */
data class SealcaseStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val filledCount: Int = 0,
    val clampedCount: Int = 0,
    val dedupedCount: Int = 0,
    val trimmedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "filledCount" to filledCount,
        "clampedCount" to clampedCount,
        "dedupedCount" to dedupedCount,
        "trimmedCount" to trimmedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SealcaseStats = SealcaseStats()
    }
}
