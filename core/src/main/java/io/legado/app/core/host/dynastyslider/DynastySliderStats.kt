package io.legado.app.core.host.dynastyslider

/**
 * 朝代滑条统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；被拒数 / 隐式关闭数本包语义下恒为 0，
 * 保留字段位以对齐三包统计契约；钳制数 = offset 越界钳制；非法数 = 下标越界；
 * 成功数 = 被接受并改了状态的吸附 / 拖拽事件；跳过数 = DataReady 入表时被剔除的缺年份带
 * 条数（每条缺年份带入表计一次；SnapTo 命中缺年份带只标 SKIPPED，不重复计数）。
 */
data class DynastySliderStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val implicitOffCount: Int = 0,
    val clampedCount: Int = 0,
    val invalidCount: Int = 0,
    val successCount: Int = 0,
    val skippedCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "implicitOffCount" to implicitOffCount,
        "clampedCount" to clampedCount,
        "invalidCount" to invalidCount,
        "successCount" to successCount,
        "skippedCount" to skippedCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: DynastySliderStats = DynastySliderStats()
    }
}
