package io.legado.app.core.host.silkblank

/**
 * 空态统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 参数含负值未入判；幅宽空态数 / 密度空态数 / 幅长非法数 = 各空态命中次数；
 * 成功数 = 被接受并完成判定的事件；最近事件时间 = 最后一条被处置事件的 nowMs 入参。
 */
data class SilkBlankStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val zeroWidthCount: Int = 0,
    val zeroDensityCount: Int = 0,
    val illegalLengthCount: Int = 0,
    val successCount: Int = 0,
    val lastEventMs: Long = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "eventTotal" to eventTotal.toLong(),
        "rejectedCount" to rejectedCount.toLong(),
        "invalidCount" to invalidCount.toLong(),
        "zeroWidthCount" to zeroWidthCount.toLong(),
        "zeroDensityCount" to zeroDensityCount.toLong(),
        "illegalLengthCount" to illegalLengthCount.toLong(),
        "successCount" to successCount.toLong(),
        "lastEventMs" to lastEventMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SilkBlankStats = SilkBlankStats()
    }
}
