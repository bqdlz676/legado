package io.legado.app.core.host.embroideryform

/**
 * 绣地形制统计快照（只读累计，不参与状态判定）。
 *
 * 口径：eventTotal = Host 收到的每一条事件；readyCount = 核算正常次数；
 * emptyCount = 绣地零值或针距零值次数；invalidCount = 入参非法/非数次数；
 * groundZeroCount = 边长为零次数；spacingZeroCount = 针距为零次数；
 * threadInvalidCount = 线粗非正次数；nanCount = 含 NaN/无穷次数。
 * 面积、针数、线长三个合计只累加 ready 结论，避免空态把合计拉成虚数。
 */
data class EmbroideryformStats(
    val eventTotal: Int = 0,
    val readyCount: Int = 0,
    val emptyCount: Int = 0,
    val invalidCount: Int = 0,
    val groundZeroCount: Int = 0,
    val spacingZeroCount: Int = 0,
    val threadInvalidCount: Int = 0,
    val nanCount: Int = 0,
    val totalAreaMm2: Double = 0.0,
    val totalStitchCount: Long = 0L,
    val totalThreadLengthMm: Double = 0.0,
) {

    /** 只读快照：键名稳定，供后续接线观测打点；Double 合计转字符串入表，避免观测侧类型误判。 */
    fun snapshot(): Map<String, Any> = mapOf(
        "eventTotal" to eventTotal,
        "readyCount" to readyCount,
        "emptyCount" to emptyCount,
        "invalidCount" to invalidCount,
        "groundZeroCount" to groundZeroCount,
        "spacingZeroCount" to spacingZeroCount,
        "threadInvalidCount" to threadInvalidCount,
        "nanCount" to nanCount,
        "totalAreaMm2" to totalAreaMm2,
        "totalStitchCount" to totalStitchCount,
        "totalThreadLengthMm" to totalThreadLengthMm,
    )

    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但无收口」。 */
        val Empty: EmbroideryformStats = EmbroideryformStats()
    }
}
