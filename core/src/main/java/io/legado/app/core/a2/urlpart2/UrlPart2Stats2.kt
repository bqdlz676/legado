package io.legado.app.core.a2.urlpart2

/**
 * URL 部件画像只读快照。
 *
 * 为什么按支路与三态分列：上层要看带 query、显式默认端口、路径做过编码还原的条目占比，
 * 以及推定、钳制、非法各桶数量；混在一个「解析总数」里无法分桶对账。
 *
 * @property rounds 解析轮次
 * @property parsedCount 非非法态条数
 * @property defaultPortCount 显式给出且等于协议默认端口条数
 * @property queryCount 带 query 条数
 * @property decodedCount 路径产出还原结果条数
 * @property assumedCount 推定条数
 * @property clampedCount 钳制条数
 * @property invalidCount 非法条数
 */
data class UrlPart2Stats2(
    val rounds: Int,
    val parsedCount: Int,
    val defaultPortCount: Int,
    val queryCount: Int,
    val decodedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: UrlPart2Stats2 = UrlPart2Stats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            parsedCount: Int,
            defaultPortCount: Int,
            queryCount: Int,
            decodedCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): UrlPart2Stats2 = UrlPart2Stats2(
            rounds = rounds,
            parsedCount = parsedCount,
            defaultPortCount = defaultPortCount,
            queryCount = queryCount,
            decodedCount = decodedCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：各支路就地递增，取 [snapshot] 冻结一帧上报。
 * 纯内存计数，无 IO、无线程、无可变全局。
 */
class UrlPart2Stats2Recorder {

    private var rounds = 0
    private var parsedCount = 0
    private var defaultPortCount = 0
    private var queryCount = 0
    private var decodedCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一个回执。 */
    fun record(out: UrlParts2) {
        rounds++
        if (out.mark != UrlPart2Mark2.INVALID) parsedCount++
        if (out.port != null && out.portOmitted) defaultPortCount++
        if (out.query != null) queryCount++
        if (out.decodedPath != null) decodedCount++
        when (out.mark) {
            UrlPart2Mark2.PLAIN -> Unit
            UrlPart2Mark2.ASSUMED -> assumedCount++
            UrlPart2Mark2.CLAMPED -> clampedCount++
            UrlPart2Mark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): UrlPart2Stats2 = UrlPart2Stats2.snapshot(
        rounds = rounds,
        parsedCount = parsedCount,
        defaultPortCount = defaultPortCount,
        queryCount = queryCount,
        decodedCount = decodedCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
