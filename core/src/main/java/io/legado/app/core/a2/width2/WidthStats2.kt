package io.legado.app.core.a2.width2

/**
 * 字宽画像只读快照。
 *
 * 为什么按体例分项计数：上层要对账「宽体 / 窄体 / 表情 / 组合符各几处，
 * 推定 / 钳制 / 非法各几处」，混在一个字符总数里无法定位兜底环节。
 *
 * @param rounds 入算轮次
 * @param codepointCount 码点总数（代理对计 1）
 * @param surrogatePairCount 代理对总数
 * @param combiningCount 组合附加符总数
 * @param emojiCount 表情 / 区域指示符总数
 * @param wideCount 东亚宽体总数
 * @param assumedCount 推定态条目数
 * @param clampedCount 钳制态条目数
 * @param invalidCount 非法态条目数
 */
data class WidthStats2(
    val rounds: Int,
    val codepointCount: Int,
    val surrogatePairCount: Int,
    val combiningCount: Int,
    val emojiCount: Int,
    val wideCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: WidthStats2 = WidthStats2(0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            codepointCount: Int,
            surrogatePairCount: Int,
            combiningCount: Int,
            emojiCount: Int,
            wideCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): WidthStats2 = WidthStats2(
            rounds = rounds,
            codepointCount = codepointCount,
            surrogatePairCount = surrogatePairCount,
            combiningCount = combiningCount,
            emojiCount = emojiCount,
            wideCount = wideCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：各次宽度回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class WidthStats2Recorder {

    private var rounds = 0
    private var codepointCount = 0
    private var surrogatePairCount = 0
    private var combiningCount = 0
    private var emojiCount = 0
    private var wideCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一次整串 / 截断回执。 */
    fun recordRun(run: WidthRun2) {
        rounds++
        codepointCount += run.codepointCount
        surrogatePairCount += run.surrogatePairCount
        combiningCount += run.combiningCount
        emojiCount += run.emojiCount
        wideCount += CharWidth2.codepoints(run.text).count {
            CharWidth2.widthOf(it).kind == WidthKind2.WIDE
        }
        when (run.mark) {
            WidthMark2.ASSUMED -> assumedCount++
            WidthMark2.CLAMPED -> clampedCount++
            WidthMark2.INVALID -> invalidCount++
            WidthMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): WidthStats2 = WidthStats2.snapshot(
        rounds = rounds,
        codepointCount = codepointCount,
        surrogatePairCount = surrogatePairCount,
        combiningCount = combiningCount,
        emojiCount = emojiCount,
        wideCount = wideCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
