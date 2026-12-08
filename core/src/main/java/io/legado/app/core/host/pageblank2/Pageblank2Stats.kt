package io.legado.app.core.host.pageblank2

/**
 * 翻页空态累计统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = 宿主收到的每一次空态检视；readyCount = 常规可翻次数；
 * degradedCount = 窄页宽降级次数；emptyWidthZero / emptyProgress / emptyMutedNoSource
 * 分别对应三类空态；failedCount = 尺寸非法次数；lastMs = 最近一次检视的入参时刻（不读系统钟）。
 */
data class Pageblank2Stats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val degradedCount: Int = 0,
    val emptyWidthZero: Int = 0,
    val emptyProgress: Int = 0,
    val emptyMutedNoSource: Int = 0,
    val failedCount: Int = 0,
    val lastMs: Long = 0L,
) {

    /** 空态总次数：三类空态之和。 */
    fun emptyTotal(): Int = emptyWidthZero + emptyProgress + emptyMutedNoSource

    /** 只读快照：键名稳定，供后续接线观测打点。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "degradedCount" to degradedCount,
        "emptyWidthZero" to emptyWidthZero,
        "emptyProgress" to emptyProgress,
        "emptyMutedNoSource" to emptyMutedNoSource,
        "emptyTotal" to emptyTotal(),
        "failedCount" to failedCount,
        "lastMs" to lastMs,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: Pageblank2Stats = Pageblank2Stats()
    }
}
