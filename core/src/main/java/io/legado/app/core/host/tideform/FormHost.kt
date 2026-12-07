package io.legado.app.core.host.tideform

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.isFinite
import kotlin.math.sin

/**
 * 水位序列形态分析 Host。
 *
 * 职责：把一串（时刻, 水位）样本换算成周期、振幅、相位偏移三项形态量。
 * 纯函数实现：相同入参必得相同结果，不依赖外部状态，便于幂等测试。
 * 所有非法入参走错误码兜底，不抛异常；数值字段在错误路径也有确定值。
 */
object FormHost {

    /** 浮点比较容差：极差、间隔小于该值按零处理 */
    private const val EPS = 1e-9

    /** 自相关峰显著性门槛：低于该相关系数认为序列里没有稳定周期，回退到全跨度 */
    private const val MIN_PEAK_R = 0.15

    /**
     * 主入口：分析水位序列的周期、振幅与相位。
     *
     * 校验顺序是有意安排的：先查空，再查时刻合法性与单调性，再剔缺测，
     * 最后才看样本个数与离散度。这样错误码能精确定位最先出问题的环节，
     * 而不是被后面的计算异常掩盖。
     */
    fun analyze(samples: List<WaterLevelSample>): FormResult {
        if (samples.isEmpty()) {
            return FormResult.fallback(
                FormResult.ERR_EMPTY, "水位序列为空，无法估计形态", 0, 0
            )
        }

        for (sample in samples) {
            if (!sample.time.isFinite() || sample.time < 0.0) {
                return FormResult.fallback(
                    FormResult.ERR_BAD_TIME, "时刻必须为非负有限值", samples.size, 0
                )
            }
        }

        for (index in 1 until samples.size) {
            if (samples[index].time < samples[index - 1].time - EPS) {
                return FormResult.fallback(
                    FormResult.ERR_TIME_NOT_MONOTONE,
                    "时刻序列必须单调不减", samples.size, 0
                )
            }
        }

        val valid = samples.filter { levelFinite(it.level) }
        if (valid.isEmpty()) {
            return FormResult.fallback(
                FormResult.ERR_ALL_NAN, "水位全部为缺测（NaN）", samples.size, 0
            )
        }

        val stats = FormStatsCalculator.compute(samples)

        if (valid.size == 1) {
            return FormResult(
                errorCode = FormResult.ERR_SINGLETON,
                errorMessage = "只有一个有效样本，周期与振幅不可估计",
                sampleCount = samples.size,
                validCount = valid.size,
                meanLevel = stats.mean,
                amplitudeM = 0.0,
                periodSec = 0.0,
                phaseOffsetRad = 0.0,
                crestLevel = stats.max,
                troughLevel = stats.min
            )
        }

        if (stats.range <= EPS) {
            return FormResult(
                errorCode = FormResult.ERR_CONSTANT,
                errorMessage = "水位恒等，振幅为零，周期不存在",
                sampleCount = samples.size,
                validCount = valid.size,
                meanLevel = stats.mean,
                amplitudeM = 0.0,
                periodSec = 0.0,
                phaseOffsetRad = 0.0,
                crestLevel = stats.max,
                troughLevel = stats.min
            )
        }

        val periodSec = estimatePeriod(valid, stats.mean)
        val amplitude = stats.range / 2.0
        val phase = estimatePhase(valid, stats.mean, periodSec)

        return FormResult(
            errorCode = FormResult.OK,
            errorMessage = "形态分析完成",
            sampleCount = samples.size,
            validCount = valid.size,
            meanLevel = stats.mean,
            amplitudeM = amplitude,
            periodSec = periodSec,
            phaseOffsetRad = phase,
            crestLevel = stats.max,
            troughLevel = stats.min
        )
    }

    /** 直接取描述性统计，供分级、兜底等下游模块复用同一口径 */
    fun describe(samples: List<WaterLevelSample>): FormStats {
        return FormStatsCalculator.compute(samples)
    }

    /**
     * 周期估计：对去均值序列做自相关，取第一个显著局部峰对应的滞后步数。
     *
     * 为什么用自相关而不是数波峰：不等间距采样、噪声缺测都会让波峰计数不稳，
     * 自相关在离散序列上更鲁棒；滞后步数乘以平均采样间隔即得周期秒数。
     * 找不到显著峰时，把整段记录跨度当作一个周期回退，保证周期字段恒有值。
     */
    private fun estimatePeriod(valid: List<WaterLevelSample>, mean: Double): Double {
        val n = valid.size
        val firstTime = valid.first().time
        val lastTime = valid.last().time
        val span = lastTime - firstTime
        if (span <= EPS || n <= 2) {
            return span.coerceAtLeast(0.0)
        }

        val interval = span / (n - 1)
        val x = DoubleArray(n) { index -> valid[index].level - mean }
        var denom = 0.0
        x.forEach { value -> denom += value * value }
        if (denom <= EPS) {
            return span
        }

        var bestLag = -1
        for (lag in 1 until n - 1) {
            val r = autoCorr(x, denom, lag)
            val prev = autoCorr(x, denom, lag - 1)
            val next = autoCorr(x, denom, lag + 1)
            if (r >= prev && r >= next && r >= MIN_PEAK_R) {
                bestLag = lag
                break
            }
        }

        return if (bestLag > 0) {
            (bestLag * interval).coerceAtLeast(EPS)
        } else {
            span
        }
    }

    /** 单个滞后步的自相关系数；lag=0 定义为 1.0，lag 越界按 0 处理 */
    private fun autoCorr(x: DoubleArray, denom: Double, lag: Int): Double {
        if (lag == 0) {
            return 1.0
        }
        if (lag >= x.size) {
            return 0.0
        }
        var cross = 0.0
        for (i in 0 until x.size - lag) {
            cross += x[i] * x[i + lag]
        }
        return cross / denom
    }

    /**
     * 相位偏移：按模型 x(t) = A·cos(ωt + φ)，用正余弦基展开求 φ。
     *
     * 由 A·cosφ ∝ Σx·cosωt、−A·sinφ ∝ Σx·sinωt，得 φ = atan2(−Σx·sin, Σx·cos)。
     * atan2 结果天然落在 [−π, π]；周期回退到全跨度时相位仍按该频率计算，
     * 相位字段不会因周期不可靠而缺失。
     */
    private fun estimatePhase(valid: List<WaterLevelSample>, mean: Double, periodSec: Double): Double {
        if (periodSec <= EPS) {
            return 0.0
        }
        val omega = 2.0 * PI / periodSec
        var cosSum = 0.0
        var sinSum = 0.0
        valid.forEach { sample ->
            val x = sample.level - mean
            cosSum += x * cos(omega * sample.time)
            sinSum += x * sin(omega * sample.time)
        }
        return atan2(-sinSum, cosSum)
    }
}
