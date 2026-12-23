package io.legado.app.core.a2.observer2

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 观测量采样点：注入时刻戳 + 读数；时刻戳只供排序与回源，不读系统时钟。
 *
 * 为什么时刻由调用方注入：观测内核要在纯 JVM 下确定性复算，自有时钟会让同输入
 * 两次结论不同，也无法在单测里回放历史窗口。
 */
data class ReadingSample(val tick: Long, val value: Double)

/** 趋势方向：窗口首尾差分与阈值比较得出；样本不足时不给方向。 */
enum class SampleTrend {
    /** 首尾差分超过上升阈值。 */
    RISING,

    /** 首尾差分低于下降阈值。 */
    FALLING,

    /** 差分落在死区内，方向视为持平。 */
    FLAT,

    /** 窗口不足或输入非法，不允许下趋势结论。 */
    UNKNOWN,
}

/** 异常分桶：按相对基线的偏离幅度归四档；窗口不足落 [AnomalyBucket.NORMAL]。 */
enum class AnomalyBucket {
    /** 偏离在温和阈值内。 */
    NORMAL,

    /** 偏离达到轻度预警档。 */
    MILD,

    /** 偏离达到偏高预警档。 */
    HIGH,

    /** 偏离越过临界阈值，需要上层介入复核。 */
    CRITICAL,
}

/**
 * 采样裁决回执（三态契约 + 正常态）。
 *
 * 为什么用 sealed 收口：观测结果只有「正常分析 / 样本不足兜底 / 越界夹回 / 输入非法」
 * 四类出口，sealed 让上层穷举分支；非法输入走显式失败态并带兜底值，不抛异常穿出去、
 * 也不用 null 兜底。
 */
sealed class ObserveOutcome {

    /** 本次实际使用的兜底基线值：任何出口都带可读基线，便于回源对账。 */
    abstract val baselineUsed: Double

    /** 趋势结论；不足或非法时恒为 [SampleTrend.UNKNOWN]。 */
    abstract val trend: SampleTrend

    /** 异常分桶；不足或非法时恒为 [AnomalyBucket.NORMAL]。 */
    abstract val bucket: AnomalyBucket

    /** 正常出口：窗口充足且输入合法，给出均值、最新读数与样本数。 */
    data class Analyzed(
        override val baselineUsed: Double,
        override val trend: SampleTrend,
        override val bucket: AnomalyBucket,
        val mean: Double,
        val latest: Double,
        val sampleCount: Int,
    ) : ObserveOutcome()

    /** 兜底出口：样本不足，用基线值兜底，趋势与分桶不给激进结论。 */
    data class Assumed(
        override val baselineUsed: Double,
        override val trend: SampleTrend = SampleTrend.UNKNOWN,
        override val bucket: AnomalyBucket = AnomalyBucket.NORMAL,
        /** 距离满窗还差多少条样本。 */
        val missing: Int,
    ) : ObserveOutcome()

    /** 夹取回出口：读数越界被夹回合法区间后继续分析，记录被夹条数。 */
    data class Clamped(
        override val baselineUsed: Double,
        override val trend: SampleTrend,
        override val bucket: AnomalyBucket,
        val clampedCount: Int,
        val mean: Double,
    ) : ObserveOutcome()

    /** 失败出口：输入非法，显式带原因与兜底基线，不抛异常、不回 NaN。 */
    data class Invalid(
        override val baselineUsed: Double,
        override val trend: SampleTrend = SampleTrend.UNKNOWN,
        override val bucket: AnomalyBucket = AnomalyBucket.NORMAL,
        val reason: String,
    ) : ObserveOutcome()
}

/**
 * 观测者内核：维护采样窗口，算差分趋势与异常分桶；配置失效回落默认档位并留痕。
 *
 * 为什么配置失效也要给兜底：窗口或边界配置错误时，观测不能整体停摆；回落默认档位
 * 保证下游拿到可解释的兜底值，同时把失效计入统计供上层发现配置问题。
 */
class SampleTracker(
    private val windowSize: Int,
    private val lowBound: Double,
    private val highBound: Double,
    private val baseline: Double,
) {

    /** 配置是否失效：窗口非正、边界非有限、下界高于上界或基线非法。 */
    val invalid: Boolean = windowSize <= 0 ||
        !lowBound.isFinite() ||
        !highBound.isFinite() ||
        lowBound > highBound ||
        !baseline.isFinite()

    private val effWindow: Int = if (invalid) DEFAULT_WINDOW else windowSize
    private val effLow: Double = if (invalid) DEFAULT_LOW else lowBound
    private val effHigh: Double = if (invalid) DEFAULT_HIGH else highBound
    private val effBaseline: Double = if (invalid) DEFAULT_BASELINE else baseline

    private var windows: Long = 0L
    private var trendRising: Long = 0L
    private var trendFalling: Long = 0L
    private var trendFlat: Long = 0L
    private var totalDeviation: Double = 0.0

    /**
     * 对一窗样本做裁决：先验畸形、再看充足性、再夹越界，最后出趋势与分桶。
     *
     * 为什么先验畸形再看充足性：一条 NaN 读数会污染均值与差分，必须在兜底之前拦下，
     * 不能让坏样本混进趋势计算。
     */
    fun analyze(samples: List<ReadingSample>): ObserveOutcome {
        if (invalid) {
            return ObserveOutcome.Invalid(
                baselineUsed = effBaseline,
                reason = "tracker config invalid: window=$windowSize bounds=[$lowBound,$highBound] baseline=$baseline",
            )
        }

        if (samples.isEmpty()) {
            return ObserveOutcome.Assumed(baselineUsed = effBaseline, missing = effWindow)
        }

        for (sample in samples) {
            if (sample.tick < 0L || !sample.value.isFinite()) {
                return ObserveOutcome.Invalid(
                    baselineUsed = effBaseline,
                    reason = "malformed sample: tick=${sample.tick} value=${sample.value}",
                )
            }
        }

        if (samples.size < effWindow) {
            return ObserveOutcome.Assumed(
                baselineUsed = effBaseline,
                missing = effWindow - samples.size,
            )
        }

        val ordered = samples.sortedBy { it.tick }
        var clampedCount = 0
        var sum = 0.0
        val clampedValues = ArrayList<Double>(ordered.size)
        for (sample in ordered) {
            val clamped = clampToBound(sample.value)
            if (clamped != sample.value) clampedCount++
            clampedValues.add(clamped)
            sum += clamped
        }

        val mean = sum / clampedValues.size
        val latest = clampedValues.last()
        val first = clampedValues.first()
        val band = effHigh - effLow
        val deadZone = DEAD_ZONE_RATIO * band
        val trend = when {
            latest - first > deadZone -> SampleTrend.RISING
            first - latest > deadZone -> SampleTrend.FALLING
            else -> SampleTrend.FLAT
        }

        val deviation = abs(latest - effBaseline) / band
        val bucket = bucketFor(deviation)
        windows++
        totalDeviation += deviation
        when (trend) {
            SampleTrend.RISING -> trendRising++
            SampleTrend.FALLING -> trendFalling++
            SampleTrend.FLAT -> trendFlat++
            SampleTrend.UNKNOWN -> Unit
        }

        return if (clampedCount > 0) {
            ObserveOutcome.Clamped(
                baselineUsed = effBaseline,
                trend = trend,
                bucket = bucket,
                clampedCount = clampedCount,
                mean = mean,
            )
        } else {
            ObserveOutcome.Analyzed(
                baselineUsed = effBaseline,
                trend = trend,
                bucket = bucket,
                mean = mean,
                latest = latest,
                sampleCount = clampedValues.size,
            )
        }
    }

    /** 取观测侧计数只读快照；兜底/夹回/非法计数归门面侧，此处归零不串账。 */
    fun snapshot(): ObserverStats = ObserverStats(
        windows = windows,
        assumed = 0L,
        clamped = 0L,
        invalid = 0L,
        totalDeviation = totalDeviation,
    )

    /** 把读数夹到合法区间；边界外的值按就近边界落，不保留越界幅度。 */
    private fun clampToBound(value: Double): Double = min(effHigh, max(effLow, value))

    /** 偏离幅度分桶：轻度 10%、偏高 25%、临界 50%，阈值随区间宽度归一。 */
    private fun bucketFor(deviation: Double): AnomalyBucket = when {
        deviation >= CRITICAL_RATIO -> AnomalyBucket.CRITICAL
        deviation >= HIGH_RATIO -> AnomalyBucket.HIGH
        deviation >= MILD_RATIO -> AnomalyBucket.MILD
        else -> AnomalyBucket.NORMAL
    }

    companion object {
        /** 配置失效回落默认窗口：4 条样本，足够算首尾差分。 */
        const val DEFAULT_WINDOW: Int = 4

        /** 配置失效回落默认下界。 */
        const val DEFAULT_LOW: Double = 0.0

        /** 配置失效回落默认上界。 */
        const val DEFAULT_HIGH: Double = 100.0

        /** 配置失效回落默认基线。 */
        const val DEFAULT_BASELINE: Double = 50.0

        /** 趋势死区占区间宽度比例：差分小于该值视为持平，滤掉采样噪声。 */
        const val DEAD_ZONE_RATIO: Double = 0.05

        /** 轻度分桶阈值：偏离 10%。 */
        const val MILD_RATIO: Double = 0.10

        /** 偏高分桶阈值：偏离 25%。 */
        const val HIGH_RATIO: Double = 0.25

        /** 临界分桶阈值：偏离 50%。 */
        const val CRITICAL_RATIO: Double = 0.50
    }
}
