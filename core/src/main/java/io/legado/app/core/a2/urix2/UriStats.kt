package io.legado.app.core.a2.urix2

/**
 * URL 层计数只读快照：解析总量、assumed / clamped / invalid / unsupported 支路、
 * 平均路径段数。与既有统计快照同口径：不可变一帧，对账不读到半更新的数字。
 *
 * @param parses 解析总次数。
 * @param assumedScheme 缺 scheme 被补 http 的次数。
 * @param clampedPort 端口越界被钳制的次数。
 * @param invalid 判无效的次数。
 * @param unsupported 非 http(s) 未归一的次数。
 * @param averageSegments 平均路径段数；零次解析时为 0.0，不除零。
 */
data class UriStats(
    val parses: Long,
    val assumedScheme: Long,
    val clampedPort: Long,
    val invalid: Long,
    val unsupported: Long,
    val averageSegments: Double,
) {

    companion object {
        /** 空基线：六项归零，避免下游对 null 快照拆字段。 */
        val Empty: UriStats = UriStats(0, 0, 0, 0, 0, 0.0)
    }
}

/** 可变累加器：解析与归一决策点就地递增，取 [snapshot] 冻结一帧上报；本层不做决策。 */
class UriStatsRecorder {

    private var parses = 0L
    private var assumedScheme = 0L
    private var clampedPort = 0L
    private var invalid = 0L
    private var unsupported = 0L
    private var segmentTotal = 0L

    /**
     * 登记一次解析结果。
     * @param flag 解析留痕分支。
     * @param segments 本次路径段数；无效输入传 0。
     */
    fun recordParse(flag: UriFlag, segments: Int) {
        parses++
        when (flag) {
            UriFlag.ASSUMED_SCHEME -> assumedScheme++
            UriFlag.CLAMPED_PORT -> clampedPort++
            UriFlag.INVALID -> invalid++
            UriFlag.NORMAL -> Unit
        }
        if (flag != UriFlag.INVALID && segments > 0) segmentTotal += segments
    }

    /** 登记一次非 http(s) 的归一跳过；不计入解析支路。 */
    fun recordUnsupported() { unsupported++ }

    /** 取当前计数只读快照；平均段数 = 累计段数 / 解析次数，分母为零回落 0.0。 */
    fun snapshot(): UriStats {
        val average = if (parses == 0L) 0.0 else segmentTotal.toDouble() / parses
        return UriStats(parses, assumedScheme, clampedPort, invalid, unsupported, average)
    }
}
