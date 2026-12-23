package io.legado.app.core.host.tocfloat

/**
 * 目录浮层统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计；
 * 适用条件：后续壳层接线观测打点只消费 [snapshot]，不参与 Ready / Degraded 判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = Jump 越界或空态下跳转被挡回；
 * 去重数 = 重复 index 保留先到者；填充数 = 空白标题兜底条数；
 * 裁剪数 = 超 200 条被裁掉的条目数；成功数 = 被接受并改了状态的事件。
 */
data class TocfloatStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val dedupedCount: Int = 0,
    val filledCount: Int = 0,
    val trimmedCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "dedupedCount" to dedupedCount,
        "filledCount" to filledCount,
        "trimmedCount" to trimmedCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: TocfloatStats = TocfloatStats()
    }
}
