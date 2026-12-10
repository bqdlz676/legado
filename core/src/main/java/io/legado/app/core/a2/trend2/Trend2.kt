package io.legado.app.core.a2.trend2

import kotlin.math.sqrt

/**
 * 朴素趋势外推内核：滑动均值、最小二乘斜率、置信带宽度、样本不足兜底。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * 拟合用 x = 0..n−1 的等距序号；置信带按均值点处 1.96 × 残差标准差给半宽，
 * 不随外推距离加宽（朴素口径，预测区间加宽归上层专业预测件）。
 */
object Trend2 {

    /** 非法窗口兜底档位：窗口 ≤0 时取常用三点滑动。 */
    private const val FALLBACK_WINDOW: Int = 3

    /** 正态近似 95% 置信系数。 */
    private const val Z_95: Double = 1.96

    /**
     * 滑动均值：窗口内等权平均，输出长度 n − window + 1。
     * 空序列 INVALID；窗口 ≤0 兜底取 3 标 INVALID；窗口大于序列长度夹回 n 标 CLAMPED。
     */
    fun movingAverage(series: List<Double>, window: Int): TrendWindow2 {
        if (series.isEmpty()) {
            return TrendWindow2(window = window, series = emptyList(), mark = Mark2.INVALID)
        }
        val invalid = window <= 0
        var effWindow = if (invalid) FALLBACK_WINDOW else window
        var clamped = false
        if (effWindow > series.size) {
            effWindow = series.size
            clamped = true
        }
        val out = ArrayList<Double>(series.size - effWindow + 1)
        for (i in 0..series.size - effWindow) {
            var sum = 0.0
            for (j in i until i + effWindow) sum += series[j]
            out += sum / effWindow
        }
        val mark = when {
            invalid -> Mark2.INVALID
            clamped -> Mark2.CLAMPED
            else -> Mark2.PLAIN
        }
        return TrendWindow2(window = effWindow, series = out, mark = mark)
    }

    /** 最小二乘拟合，不外推；回执含斜率 / 截距 / 均值 / 拟合优度 / 置信半宽。 */
    fun leastSquares(series: List<Double>): Trend2Result = fit(series, forecastSteps = 0)

    /**
     * 按拟合线向外推 [steps] 步；steps ≤0 判 INVALID，forecast 为空。
     * 样本不足分支与 [leastSquares] 共用同一兜底口径。
     */
    fun forecast(series: List<Double>, steps: Int): Trend2Result {
        if (steps <= 0) {
            return fit(series, forecastSteps = 0).copy(mark = Mark2.INVALID)
        }
        return fit(series, forecastSteps = steps)
    }

    /** 拟合主分支：x 取等距序号，斜率 = Sxy / Sxx，截距 = ȳ − slope·x̄。 */
    private fun fit(series: List<Double>, forecastSteps: Int): Trend2Result {
        val n = series.size
        if (n == 0) {
            return Trend2Result(
                sampleCount = 0,
                slope = 0.0,
                intercept = 0.0,
                mean = 0.0,
                rSquared = 1.0,
                confidenceHalfWidth = 0.0,
                forecast = emptyList(),
                mark = Mark2.INVALID,
            )
        }
        val meanY = series.sum() / n
        if (n == 1) {
            return Trend2Result(
                sampleCount = 1,
                slope = 0.0,
                intercept = series[0],
                mean = meanY,
                rSquared = 1.0,
                confidenceHalfWidth = 0.0,
                forecast = List(forecastSteps) { series[0] },
                mark = Mark2.ASSUMED,
            )
        }
        val meanX = (n - 1) / 2.0
        var sxy = 0.0
        var sxx = 0.0
        for (i in 0 until n) {
            val dx = i - meanX
            sxx += dx * dx
            sxy += dx * (series[i] - meanY)
        }
        val slope = if (sxx == 0.0) 0.0 else sxy / sxx
        val intercept = meanY - slope * meanX
        var ssres = 0.0
        var sstot = 0.0
        for (i in 0 until n) {
            val fitted = intercept + slope * i
            ssres += (series[i] - fitted) * (series[i] - fitted)
            sstot += (series[i] - meanY) * (series[i] - meanY)
        }
        val rSquared = if (sstot == 0.0) 1.0 else 1.0 - ssres / sstot
        val residualStd = if (n > 2) sqrt(ssres / (n - 2)) else 0.0
        val forecast = if (forecastSteps > 0) {
            List(forecastSteps) { intercept + slope * (n + it) }
        } else {
            emptyList()
        }
        return Trend2Result(
            sampleCount = n,
            slope = slope,
            intercept = intercept,
            mean = meanY,
            rSquared = rSquared,
            confidenceHalfWidth = Z_95 * residualStd,
            forecast = forecast,
            mark = Mark2.PLAIN,
        )
    }
}
