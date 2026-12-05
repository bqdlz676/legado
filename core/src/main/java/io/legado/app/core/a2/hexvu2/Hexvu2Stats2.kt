package io.legado.app.core.a2.hexvu2

/**
 * 十六进制转储画像只读快照。
 *
 * 为什么转储 / 解码分列计数：上层对账要分清是写入侧出串多还是读取侧解码多，
 * 混在一个总数里无法定位串生成与解析哪一侧失衡。
 *
 * @param rounds 累计回执条数
 * @param dumped 转储回执条数
 * @param parsed 解码回执条数
 * @param plainCount 正常条目数
 * @param assumedCount 推定条目数（奇数数码高位补零）
 * @param clampedCount 钳制条目数（分组宽度夹取）
 * @param invalidCount 非法条目数（空串 / 非法字符 / 分隔符未放行）
 */
data class Hexvu2Stats2(
    val rounds: Int,
    val dumped: Int,
    val parsed: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Hexvu2Stats2 = Hexvu2Stats2(0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            dumped: Int,
            parsed: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Hexvu2Stats2 = Hexvu2Stats2(
            rounds = rounds,
            dumped = dumped,
            parsed = parsed,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐份转储 / 解码回执就地递增，取 [snapshot] 冻结一帧上报。
 * 实例内部可变，不挂全局单例，跨回执互不串账。
 */
class Hexvu2Stats2Recorder {

    private var rounds = 0
    private var dumped = 0
    private var parsed = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份转储回执，按三态分列累计。 */
    fun recordDump(mark: HexMark2) {
        rounds++
        dumped++
        bucket(mark)
    }

    /** 上报一份解码回执，按三态分列累计。 */
    fun recordParse(mark: HexMark2) {
        rounds++
        parsed++
        bucket(mark)
    }

    private fun bucket(mark: HexMark2) {
        when (mark) {
            HexMark2.PLAIN -> plainCount++
            HexMark2.ASSUMED -> assumedCount++
            HexMark2.CLAMPED -> clampedCount++
            HexMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Hexvu2Stats2 = Hexvu2Stats2.snapshot(
        rounds = rounds,
        dumped = dumped,
        parsed = parsed,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
