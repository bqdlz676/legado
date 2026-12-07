package io.legado.app.core.host.speckarea

/**
 * 斑纹面积统计快照（只读累计，不参与状态判定）。
 *
 * 口径：事件总数 = Host 收到的每一条事件；过密数 = 覆盖率逾千分之九百的度量次数；
 * 非法数 = 负时刻 / 负斑径 / 斑数越界 / 画布越界次数；钳制数 = 落入降级面孔的度量次数；
 * 顺延数、占位数本包恒为 0，保留字段位以对齐四包统计契约；
 * 完成数 = 装配出均衡面积面孔的次数；空径数 = 斑径为零的度量次数。
 */
data class SpeckareaStats(
    val eventTotal: Int = 0,
    val rejectedCount: Int = 0,
    val invalidCount: Int = 0,
    val clampedCount: Int = 0,
    val deferredCount: Int = 0,
    val placeholderCount: Int = 0,
    val finishedCount: Int = 0,
    val emptyRadiusCount: Int = 0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "eventTotal" to eventTotal,
        "rejectedCount" to rejectedCount,
        "invalidCount" to invalidCount,
        "clampedCount" to clampedCount,
        "deferredCount" to deferredCount,
        "placeholderCount" to placeholderCount,
        "finishedCount" to finishedCount,
        "emptyRadiusCount" to emptyRadiusCount,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: SpeckareaStats = SpeckareaStats()
    }
}
