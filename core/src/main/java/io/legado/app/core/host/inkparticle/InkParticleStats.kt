package io.legado.app.core.host.inkparticle

/**
 * 墨爆粒子统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = 画质名解析失败回落 MID；丢弃数 = 超预算被丢的粒子颗数；
 * 档位切换数 = 帧率跨档次数；自动降档数 = 丢包率超阈值触发的画质降档次数；
 * 成功数 = 被接受并改了状态的事件。本包无钳制支路，对应字段不设。
 */
data class InkParticleStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val droppedCount: Int = 0,
    val tierSwitchCount: Int = 0,
    val autoDownCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "droppedCount" to droppedCount,
        "tierSwitchCount" to tierSwitchCount,
        "autoDownCount" to autoDownCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: InkParticleStats = InkParticleStats()
    }
}
