package io.legado.app.core.a2.bearing2

import kotlin.math.roundToLong

/**
 * 方位换算画像只读快照。
 *
 * 角度口径：正北 0°、顺时针为正、[0,360)；朝向按八方位（每 45°）归桶。
 *
 * @param convertCount 换算上报总次数
 * @param clampedCount 磁差越界被钳制（clamped）次数
 * @param wrappedCount 角度归一（wrapped）次数
 * @param zeroLenCount 零长向量兜底向上（zeroLen）次数
 * @param invalidCount 磁差越界判 invalid 次数
 * @param avgVariation 平均实际磁差（度，钳制后的值计入）；无记录为 0，不除零
 * @param mainHeading 出现最多的八方位序号 0..7；无记录为 null，平手取序号最小者
 */
data class BearingStats(
    val convertCount: Long,
    val clampedCount: Long,
    val wrappedCount: Long,
    val zeroLenCount: Long,
    val invalidCount: Long,
    val avgVariation: Double,
    val mainHeading: Int?,
) {

    companion object {
        /** 八方位名，按序号 0 北 … 7 西北固定排布。 */
        val HEADINGS: List<String> = listOf("北", "东北", "东", "东南", "南", "西南", "西", "西北")

        /** 空基线：计数归零、主朝向空、磁差 0。 */
        val Empty: BearingStats = BearingStats(0, 0, 0, 0, 0, 0.0, null)
    }
}

/**
 * 方位累加器：换算结果与箭头分量同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么磁差取钳后值平均：越界磁差在换算层已被兜底，画像要反映真正参与合成的
 * 那个数；若用原始越界值平均，会把录入错误的量级混进正常磁差趋势里。
 */
class BearingStatsRecorder {

    private var convertCount = 0L
    private var clampedCount = 0L
    private var wrappedCount = 0L
    private var zeroLenCount = 0L
    private var invalidCount = 0L
    private var variationSum = 0.0
    private val headingVotes = HashMap<Int, Int>()

    /** 上报一条换算结果与对应箭头：累计计数、磁差与朝向投票。 */
    fun record(rhumb: RhumbResult, arrow: ArrowVector) {
        convertCount++
        if (rhumb.clamped) clampedCount++
        if (rhumb.wrapped) wrappedCount++
        if (arrow.zeroLen) zeroLenCount++
        if (rhumb.invalid) invalidCount++
        variationSum += rhumb.appliedVariation
        val bucket = headingBucket(rhumb.trueBearing)
        headingVotes[bucket] = headingVotes.getOrDefault(bucket, 0) + 1
    }

    /** 取当前计数只读快照；平均磁差按换算次数摊，零记录返 0。 */
    fun snapshot(): BearingStats {
        val avg = if (convertCount == 0L) 0.0 else variationSum / convertCount
        return BearingStats(
            convertCount = convertCount,
            clampedCount = clampedCount,
            wrappedCount = wrappedCount,
            zeroLenCount = zeroLenCount,
            invalidCount = invalidCount,
            avgVariation = avg,
            mainHeading = dominantHeading(),
        )
    }

    /** 方位角归八方位桶：就近取 45° 的整数倍，序号 0 北 … 7 西北。 */
    private fun headingBucket(bearing: Double): Int {
        val step = 360.0 / BearingStats.HEADINGS.size
        val rounded = (bearing / step).roundToLong()
        return ((rounded % BearingStats.HEADINGS.size).toInt() + BearingStats.HEADINGS.size) % BearingStats.HEADINGS.size
    }

    /** 票数最高的朝向；平手取序号最小，保证同输入快照可复现。 */
    private fun dominantHeading(): Int? {
        if (headingVotes.isEmpty()) return null
        return headingVotes.entries
            .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }
                .thenBy { it.key })
            .first().key
    }
}
