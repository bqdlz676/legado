package io.legado.app.core.host.silktexture

/**
 * 绢帛纹理统计只读快照（累计计数，不参与状态判定）。
 *
 * 口径（对齐三包统计契约，按本包取子集）：
 * 事件总数 = Host 收到的每一条事件；拒数 = 空态 / Failed 下被挡回的动作；
 * 非法数 = DPI ≤0 按 2 档兜底；钳制数 = 颗粒 / 不透明度越界被钳回；
 * 归一数 = 织纹角度越界被取模归一；平铺数 = 成功计算无缝块数的次数；
 * 可复现数 = 种子变更后 tileCount 保持不变的次数；成功数 = 被接受并改了状态的事件。
 */
data class SilkTextureStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val normalizedCount: Int = 0,
    val tiledCount: Int = 0,
    val reproducibleCount: Int = 0,
    val successCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "normalizedCount" to normalizedCount,
        "tiledCount" to tiledCount,
        "reproducibleCount" to reproducibleCount,
        "successCount" to successCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SilkTextureStats = SilkTextureStats()
    }
}
