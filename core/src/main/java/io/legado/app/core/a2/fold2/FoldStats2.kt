package io.legado.app.core.a2.fold2

/**
 * 折叠画像只读快照。
 *
 * 为什么按工序分项计数：上层要对账「多少条目走过半角归一、小写化、连字展开，
 * 推定 / 钳制 / 非法各几处」，混在一个条目总数里无法定位兜底环节。
 *
 * @param rounds 入折轮次
 * @param charCount 参与折叠的码点总数
 * @param widthNormCount 命中全半角归一条目数
 * @param caseFoldCount 命中大小写折叠条目数
 * @param compatCount 命中兼容分解简化条目数
 * @param assumedCount 推定态条目数
 * @param clampedCount 钳制态条目数
 * @param invalidCount 非法态条目数
 */
data class FoldStats2(
    val rounds: Int,
    val charCount: Int,
    val widthNormCount: Int,
    val caseFoldCount: Int,
    val compatCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: FoldStats2 = FoldStats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            charCount: Int,
            widthNormCount: Int,
            caseFoldCount: Int,
            compatCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): FoldStats2 = FoldStats2(
            rounds = rounds,
            charCount = charCount,
            widthNormCount = widthNormCount,
            caseFoldCount = caseFoldCount,
            compatCount = compatCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：各次折叠回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class FoldStats2Recorder {

    private var rounds = 0
    private var charCount = 0
    private var widthNormCount = 0
    private var caseFoldCount = 0
    private var compatCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次折叠回执。 */
    fun recordToken(token: FoldToken2) {
        rounds++
        charCount += Folder2.codepoints(token.original).size
        if (FoldStep2.WIDTH_NORM in token.steps) widthNormCount++
        if (FoldStep2.CASE_FOLD in token.steps) caseFoldCount++
        if (FoldStep2.COMPAT_SIMPLIFY in token.steps) compatCount++
        when (token.mark) {
            FoldMark2.ASSUMED -> assumedCount++
            FoldMark2.CLAMPED -> clampedCount++
            FoldMark2.INVALID -> invalidCount++
            FoldMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): FoldStats2 = FoldStats2.snapshot(
        rounds = rounds,
        charCount = charCount,
        widthNormCount = widthNormCount,
        caseFoldCount = caseFoldCount,
        compatCount = compatCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
