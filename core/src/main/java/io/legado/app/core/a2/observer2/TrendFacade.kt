package io.legado.app.core.a2.observer2

import kotlin.math.max
import kotlin.math.min

/**
 * 门控复核报告：第二支路独立数出窗口是否充足、越界条数与畸形条数。
 *
 * 为什么要单独一支复核：主裁决 [SampleTracker] 出趋势与分桶，门面侧只做准入体检；
 * 两路对账能发现主裁决被坏样本污染，也让兜底/夹回/非法三类痕迹有独立计数来源。
 */
data class GateReport(
    /** 样本条数是否达到满窗要求。 */
    val sufficient: Boolean,

    /** 落在合法区间外的读数条数。 */
    val outOfRange: Int,

    /** 时刻为负或读数非有限的畸形条数。 */
    val malformed: Int,

    /** 满窗要求条数。 */
    val expectedSize: Int,
)

/**
 * 观测门面：第二支路做窗口充足性、越界与畸形复核，累计兜底/夹回/非法痕迹。
 *
 * 为什么门面不重算趋势：趋势归内核，门面只回答「这窗样本能不能进内核」；职责切开后，
 * 任一支路改口径都不会牵动另一路的结论。
 */
class TrendFacade(
    private val windowSize: Int,
    private val lowBound: Double,
    private val highBound: Double,
) {

    /** 门面配置是否失效：窗口非正或边界非有限。 */
    val invalid: Boolean = windowSize <= 0 || !lowBound.isFinite() || !highBound.isFinite() || lowBound > highBound

    private val effWindow: Int = if (invalid) SampleTracker.DEFAULT_WINDOW else windowSize
    private val effLow: Double = if (invalid) 0.0 else lowBound
    private val effHigh: Double = if (invalid) 100.0 else highBound

    private var gated: Long = 0L
    private var assumed: Long = 0L
    private var clamped: Long = 0L
    private var invalidRuns: Long = 0L

    /**
     * 复核一窗样本：先数畸形，再数越界，最后判充足性；三类痕迹分别入账。
     *
     * 为什么畸形优先于越界：负时刻或 NaN 读数本身不可用，不能再按越界计入夹回支路。
     */
    fun gate(samples: List<ReadingSample>): GateReport {
        gated++
        var malformed = 0
        var outOfRange = 0

        for (sample in samples) {
            if (sample.tick < 0L || !sample.value.isFinite()) {
                malformed++
            } else if (sample.value < effLow || sample.value > effHigh) {
                outOfRange++
            }
        }

        val sufficient = samples.size >= effWindow
        when {
            malformed > 0 -> invalidRuns++
            !sufficient -> assumed++
            outOfRange > 0 -> clamped++
            else -> Unit
        }

        return GateReport(
            sufficient = sufficient,
            outOfRange = outOfRange,
            malformed = malformed,
            expectedSize = effWindow,
        )
    }

    /** 取门面侧计数只读快照；窗口与趋势计数归内核侧，此处归零。 */
    fun snapshot(): ObserverStats = ObserverStats(
        windows = 0L,
        assumed = assumed,
        clamped = clamped,
        invalid = invalidRuns,
        totalDeviation = 0.0,
    )

    /** 复核次数：门面被调用的总窗数，供对账两路调用是否对齐。 */
    fun gatedRuns(): Long = gated

    /** 把越界读数夹回区间，供门面侧旁路估算使用；与内核夹取口径一致。 */
    fun clampValue(value: Double): Double = min(effHigh, max(effLow, value))
}
