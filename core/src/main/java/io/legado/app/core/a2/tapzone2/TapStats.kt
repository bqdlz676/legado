package io.legado.app.core.a2.tapzone2

/**
 * 点击区域只读统计快照。
 *
 * @param tapCount 进入判定的点击总数
 * @param leftCount 左区命中数
 * @param rightCount 右区命中数
 * @param topCount 上区命中数
 * @param bottomCount 下区命中数
 * @param centerCount 中央命中数
 * @param missCount 画布外缝隙次数
 * @param overlapCount 角部重叠归内区次数
 * @param invalidCount 规格非法次数
 */
data class TapStats(
    val tapCount: Int,
    val leftCount: Int,
    val rightCount: Int,
    val topCount: Int,
    val bottomCount: Int,
    val centerCount: Int,
    val missCount: Int,
    val overlapCount: Int,
    val invalidCount: Int,
) {

    companion object {

        /** 空集归零快照：所有计数为 0。
         *  为什么显式造一份而不是留空引用：上层展示统计时不必再判空，空集口径唯一。 */
        val Empty: TapStats = TapStats(
            tapCount = 0,
            leftCount = 0,
            rightCount = 0,
            topCount = 0,
            bottomCount = 0,
            centerCount = 0,
            missCount = 0,
            overlapCount = 0,
            invalidCount = 0,
        )

        /** 由累加器装快照。 */
        fun snapshot(
            tapCount: Int,
            leftCount: Int,
            rightCount: Int,
            topCount: Int,
            bottomCount: Int,
            centerCount: Int,
            missCount: Int,
            overlapCount: Int,
            invalidCount: Int,
        ): TapStats = TapStats(
            tapCount = tapCount,
            leftCount = leftCount,
            rightCount = rightCount,
            topCount = topCount,
            bottomCount = bottomCount,
            centerCount = centerCount,
            missCount = missCount,
            overlapCount = overlapCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 点击区域统计累加器：只增不改，与纯数据快照分开。
 *
 * 为什么 overlap 单列而不并入中央：角部归内区是消歧义口径，单列后上层能看出有多少
 * 点击原本压线，调栏宽时先看这一路占比，而不是被中央总数掩盖。
 */
class TapStatsRecorder {

    private var taps = 0
    private var lefts = 0
    private var rights = 0
    private var tops = 0
    private var bottoms = 0
    private var centers = 0
    private var misses = 0
    private var overlaps = 0
    private var invalids = 0

    /** 记一次命中判定；非法与缝隙不进分区账，重叠标记随命中留痕。 */
    fun addHit(outcome: HitOutcome) {
        taps += 1
        when (outcome) {
            is HitOutcome.Invalid -> invalids += 1
            is HitOutcome.Miss -> misses += 1
            is HitOutcome.Hit -> {
                if (outcome.overlap) overlaps += 1
                when (outcome.zone) {
                    TapZone.LEFT -> lefts += 1
                    TapZone.RIGHT -> rights += 1
                    TapZone.TOP -> tops += 1
                    TapZone.BOTTOM -> bottoms += 1
                    TapZone.CENTER -> centers += 1
                }
            }
        }
    }

    /** 复制当前计数为只读快照。 */
    fun snapshot(): TapStats = TapStats.snapshot(
        tapCount = taps,
        leftCount = lefts,
        rightCount = rights,
        topCount = tops,
        bottomCount = bottoms,
        centerCount = centers,
        missCount = misses,
        overlapCount = overlaps,
        invalidCount = invalids,
    )
}
