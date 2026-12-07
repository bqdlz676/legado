package io.legado.app.core.host.cometform

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * 轨迹分析宿主。
 * 职责：校验采样 → 最小二乘拟合 → 峰值与可见时长统计；所有非法入参转为错误码，绝不抛异常。
 * 为什么不依赖平台类型：本包只做纯数学，输入输出均为 JVM 数据类，便于单测逐值断言。
 */
class CometFormHost {

    /** 入口动作：分析一批观测采样，返回确定的 Ready 状态。 */
    fun analyze(samples: List<CometObservation>, visibilityFloor: Double): CometFormState {
        if (samples.isEmpty()) {
            return CometFormState.Ready(
                samples = emptyList(),
                fit = null,
                peakBrightness = 0.0,
                peakTime = 0.0,
                visibleDuration = 0.0,
                errorCode = CometFormErrors.EMPTY,
                message = messageOf(CometFormErrors.EMPTY)
            )
        }

        // 先查非有限值：NaN/Infinity 会污染求和与比较，必须在任何计算前拦下。
        val nonFinite = samples.any { !isFinite(it.t) || !isFinite(it.azimuthDeg) || !isFinite(it.altitudeDeg) || !isFinite(it.brightness) }
        if (nonFinite) {
            return fallbackWithPeak(samples, CometFormErrors.NON_FINITE, visibilityFloor)
        }

        // 角度值域写死：方位角 0–360，高度角 -90–90；越界即拒绝，不做环绕修正。
        val angleBad = samples.any { it.azimuthDeg < 0.0 || it.azimuthDeg > 360.0 || it.altitudeDeg < -90.0 || it.altitudeDeg > 90.0 }
        if (angleBad) {
            return fallbackWithPeak(samples, CometFormErrors.ANGLE_OUT_OF_RANGE, visibilityFloor)
        }

        // 时刻必须非降序；下降视为时间线错乱，拟合无意义。等值时刻允许进入下一条判据。
        for (i in 1 until samples.size) {
            if (samples[i].t < samples[i - 1].t) {
                return fallbackWithPeak(samples, CometFormErrors.NON_MONOTONIC_TIME, visibilityFloor)
            }
        }

        if (samples.size == 1) {
            val only = samples.first()
            return CometFormState.Ready(
                samples = samples,
                fit = null,
                peakBrightness = only.brightness,
                peakTime = only.t,
                visibleDuration = 0.0,
                errorCode = CometFormErrors.SINGLE_POINT,
                message = messageOf(CometFormErrors.SINGLE_POINT)
            )
        }

        val fit = fitTrajectory(samples)
        val peak = pickPeak(samples)
        val visible = visibleDuration(samples, visibilityFloor)
        return CometFormState.Ready(
            samples = samples,
            fit = fit,
            peakBrightness = peak.first,
            peakTime = peak.second,
            visibleDuration = visible,
            errorCode = CometFormErrors.OK,
            message = messageOf(CometFormErrors.OK)
        )
    }

    /** 最小二乘拟合：分别对 t→方位角、t→高度角回归直线 y = k·t + b。 */
    private fun fitTrajectory(samples: List<CometObservation>): CometTrajectoryFit? {
        val times = samples.map { it.t }
        val denom = times.sumOf { it.pow(2) } * samples.size - times.sum().pow(2)
        // 分母近零说明时刻全部重合，无法区分横轴方差，拟合记 null 而不是给一个发散斜率。
        if (denom.isNaN() || denom.isInfinite() || abs(denom) < 1.0e-12) {
            return null
        }
        val az = linearFit(times, samples.map { it.azimuthDeg })
        val alt = linearFit(times, samples.map { it.altitudeDeg })
        val rms = residualRms(samples, az.first, az.second, alt.first, alt.second)
        return CometTrajectoryFit(
            slopeAzimuth = az.first,
            interceptAzimuth = az.second,
            slopeAltitude = alt.first,
            interceptAltitude = alt.second,
            sampleCount = samples.size,
            rmsResidual = rms
        )
    }

    /** 单轴直线回归；分母近零时退化为水平直线，截距取均值。 */
    private fun linearFit(xs: List<Double>, ys: List<Double>): Pair<Double, Double> {
        val n = xs.size
        val sx = xs.sum()
        val sy = ys.sum()
        val sxx = xs.sumOf { it.pow(2) }
        val sxy = xs.zip(ys).sumOf { it.first * it.second }
        val denom = n * sxx - sx.pow(2)
        if (denom.isNaN() || denom.isInfinite() || abs(denom) < 1.0e-12) {
            return Pair(0.0, sy / n)
        }
        val k = (n * sxy - sx * sy) / denom
        val b = (sy - k * sx) / n
        return Pair(k, b)
    }

    /** 双轴残差均方根：平方残差先在两轴求和，再对样本数取均值后开方，量纲与角度一致。 */
    private fun residualRms(
        samples: List<CometObservation>,
        azK: Double,
        azB: Double,
        altK: Double,
        altB: Double
    ): Double {
        val sum = samples.sumOf { obs ->
            val azErr = azK * obs.t + azB - obs.azimuthDeg
            val altErr = altK * obs.t + altB - obs.altitudeDeg
            azErr.pow(2) + altErr.pow(2)
        }
        return sqrt(sum / samples.size)
    }

    /** 取亮度峰值；等值时保留最早时刻，保证结果幂等可复现。 */
    private fun pickPeak(samples: List<CometObservation>): Pair<Double, Double> {
        var best = samples.first()
        for (obs in samples) {
            if (obs.brightness > best.brightness) {
                best = obs
            }
        }
        return Pair(best.brightness, best.t)
    }

    /** 可见时长：取亮度不低于下限的首末采样时刻之差；不足两点记零。 */
    private fun visibleDuration(samples: List<CometObservation>, floor: Double): Double {
        val visible = samples.filter { it.brightness >= floor }
        if (visible.size < 2) {
            return 0.0
        }
        return visible.last().t - visible.first().t
    }

    /** 非法分支兜底：仍返回确定对象，峰值在可用样本内尽量给出，时长与拟合置零。 */
    private fun fallbackWithPeak(samples: List<CometObservation>, code: Int, floor: Double): CometFormState.Ready {
        val finiteSafe = samples.filter { isFinite(it.t) && isFinite(it.brightness) }
        val peak = if (finiteSafe.isEmpty()) Pair(0.0, 0.0) else pickPeak(finiteSafe)
        val duration = if (code == CometFormErrors.EMPTY) 0.0 else visibleDuration(samples, floor)
        return CometFormState.Ready(
            samples = samples,
            fit = null,
            peakBrightness = peak.first,
            peakTime = peak.second,
            visibleDuration = duration,
            errorCode = code,
            message = messageOf(code)
        )
    }

    private fun isFinite(x: Double): Boolean = !x.isNaN() && !x.isInfinite()

    private fun messageOf(code: Int): String = when (code) {
        CometFormErrors.OK -> "拟合完成"
        CometFormErrors.EMPTY -> "采样为空"
        CometFormErrors.SINGLE_POINT -> "单点不足以成轨"
        CometFormErrors.NON_MONOTONIC_TIME -> "时刻非降序"
        CometFormErrors.NON_FINITE -> "存在 NaN 或无穷值"
        CometFormErrors.ANGLE_OUT_OF_RANGE -> "角度越界"
        else -> "未知错误"
    }
}
