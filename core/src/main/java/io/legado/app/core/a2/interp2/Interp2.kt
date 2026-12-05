package io.legado.app.core.a2.interp2

import kotlin.math.pow

/**
 * 插值与拟合纯计算内核：分段线性、三次 Hermite、一元一次最小二乘。
 *
 * 纯计算：无 IO、无线程、无可变全局；入参只读，回执为不可变 data class。
 * 插值口径：分段线性按相邻段直线求值；三次 Hermite 斜率取有限差分（端点单侧、内点中心差分），
 * 基函数 h00/h10/h01/h11 为标准 Hermite 插值基。越界查询钳回最近端点并标 [Mark2.CLAMPED]；
 * 拟合线落在样本横坐标区间之外的求值属外延推定，标 [Mark2.ASSUMED]。
 */
object Interp2 {

    /**
     * 入参合法性收口：空 / 长度不齐 / 横坐标非严格递增判 INVALID；单点判 ASSUMED；其余 PLAIN。
     */
    private fun validate(xs: List<Double>, ys: List<Double>): Mark2 {
        if (xs.isEmpty() || ys.isEmpty()) return Mark2.INVALID
        if (xs.size != ys.size) return Mark2.INVALID
        for (i in 1 until xs.size) {
            if (xs[i] <= xs[i - 1]) return Mark2.INVALID
        }
        return if (xs.size == 1) Mark2.ASSUMED else Mark2.PLAIN
    }

    /** 分段线性插值；越界钳端点，单点持平兜底。 */
    fun linear(xs: List<Double>, ys: List<Double>, x: Double): InterpSample2 {
        when (validate(xs, ys)) {
            Mark2.INVALID -> return InterpSample2(Double.NaN, Mark2.INVALID)
            Mark2.ASSUMED -> return InterpSample2(ys[0], Mark2.ASSUMED)
            else -> Unit
        }
        if (x <= xs[0]) return InterpSample2(ys[0], Mark2.CLAMPED)
        if (x >= xs[xs.lastIndex]) return InterpSample2(ys[xs.lastIndex], Mark2.CLAMPED)
        for (i in 0 until xs.lastIndex) {
            if (x <= xs[i + 1]) {
                val h = xs[i + 1] - xs[i]
                val t = (x - xs[i]) / h
                val y = ys[i] + t * (ys[i + 1] - ys[i])
                return InterpSample2(y, Mark2.PLAIN)
            }
        }
        return InterpSample2(ys[xs.lastIndex], Mark2.CLAMPED)
    }

    /**
     * 三次 Hermite 插值；样本恰为两点时退化为线性并标 ASSUMED。
     * 斜率：内点中心差分 (y_{i+1}−y_{i-1})/(x_{i+1}−x_{i-1})，端点取单侧向前 / 向后差分。
     */
    fun cubicHermite(xs: List<Double>, ys: List<Double>, x: Double): InterpSample2 {
        when (validate(xs, ys)) {
            Mark2.INVALID -> return InterpSample2(Double.NaN, Mark2.INVALID)
            Mark2.ASSUMED -> return InterpSample2(ys[0], Mark2.ASSUMED)
            else -> Unit
        }
        if (xs.size == 2) return linear(xs, ys, x).copy(mark = Mark2.ASSUMED)
        if (x <= xs[0]) return InterpSample2(ys[0], Mark2.CLAMPED)
        if (x >= xs[xs.lastIndex]) return InterpSample2(ys[xs.lastIndex], Mark2.CLAMPED)

        val m = slopes(xs, ys)
        for (i in 0 until xs.lastIndex) {
            if (x <= xs[i + 1]) {
                val h = xs[i + 1] - xs[i]
                val t = (x - xs[i]) / h
                val t2 = t.pow(2)
                val t3 = t2 * t
                val h00 = 2.0 * t3 - 3.0 * t2 + 1.0
                val h10 = t3 - 2.0 * t2 + t
                val h01 = -2.0 * t3 + 3.0 * t2
                val h11 = t3 - t2
                val y = h00 * ys[i] + h10 * h * m[i] + h01 * ys[i + 1] + h11 * h * m[i + 1]
                return InterpSample2(y, Mark2.PLAIN)
            }
        }
        return InterpSample2(ys[xs.lastIndex], Mark2.CLAMPED)
    }

    /** 有限差分斜率表，端点单侧、内点中心。 */
    private fun slopes(xs: List<Double>, ys: List<Double>): List<Double> {
        val n = xs.size
        val m = ArrayList<Double>(n)
        for (i in 0 until n) {
            m += when {
                i == 0 -> (ys[1] - ys[0]) / (xs[1] - xs[0])
                i == n - 1 -> (ys[n - 1] - ys[n - 2]) / (xs[n - 1] - xs[n - 2])
                else -> (ys[i + 1] - ys[i - 1]) / (xs[i + 1] - xs[i - 1])
            }
        }
        return m
    }

    /** 一元一次最小二乘拟合：斜率 Sxy/Sxx，截距 ȳ − slope·x̄，R² = 1 − SSres/SStot。 */
    fun leastSquaresLine(xs: List<Double>, ys: List<Double>): FitLine2 {
        when (validate(xs, ys)) {
            Mark2.INVALID -> return FitLine2(0.0, 0.0, 0.0, 0.0, 1.0, 0, Mark2.INVALID)
            Mark2.ASSUMED -> return FitLine2(0.0, ys[0], xs[0], ys[0], 1.0, 1, Mark2.ASSUMED)
            else -> Unit
        }
        val n = xs.size
        val meanX = xs.sum() / n
        val meanY = ys.sum() / n
        var sxy = 0.0
        var sxx = 0.0
        for (i in 0 until n) {
            val dx = xs[i] - meanX
            sxx += dx * dx
            sxy += dx * (ys[i] - meanY)
        }
        val slope = if (sxx == 0.0) 0.0 else sxy / sxx
        val intercept = meanY - slope * meanX
        var ssres = 0.0
        var sstot = 0.0
        for (i in 0 until n) {
            val fitted = intercept + slope * xs[i]
            ssres += (ys[i] - fitted) * (ys[i] - fitted)
            sstot += (ys[i] - meanY) * (ys[i] - meanY)
        }
        val rSquared = if (sstot == 0.0) 1.0 else 1.0 - ssres / sstot
        return FitLine2(slope, intercept, meanX, meanY, rSquared, n, Mark2.PLAIN)
    }

    /** 拟合线直接求值：y = intercept + slope·x。 */
    fun fitValue(fit: FitLine2, x: Double): Double = fit.intercept + fit.slope * x

    /**
     * 拟合线在样本横坐标区间 [xLo, xHi] 内求值；区间外属外延推定标 ASSUMED。
     * 拟合回执本身非法时占位 NaN 并标 INVALID。
     */
    fun fitAt(fit: FitLine2, x: Double, xLo: Double, xHi: Double): InterpSample2 {
        if (fit.mark == Mark2.INVALID) return InterpSample2(Double.NaN, Mark2.INVALID)
        val inside = x >= xLo && x <= xHi
        return InterpSample2(fitValue(fit, x), if (inside) Mark2.PLAIN else Mark2.ASSUMED)
    }

    /** 批量分段线性插值，回执逐点对齐 targets；汇总态按非法 > 钳制 > PLAIN 收口。 */
    fun linearSeries(xs: List<Double>, ys: List<Double>, targets: List<Double>): InterpSeries2 {
        if (validate(xs, ys) == Mark2.INVALID) {
            return InterpSeries2(emptyList(), emptyList(), Mark2.INVALID)
        }
        val values = ArrayList<Double>(targets.size)
        val marks = ArrayList<Mark2>(targets.size)
        var agg: Mark2 = Mark2.PLAIN
        for (t in targets) {
            val s = linear(xs, ys, t)
            values += s.value
            marks += s.mark
            agg = foldMark(agg, s.mark)
        }
        return InterpSeries2(values, marks, agg)
    }

    /** 汇总态收口：任一非法为 INVALID；否则任一钳制为 CLAMPED；否则任一推定 ASSUMED；全 PLAIN。 */
    private fun foldMark(a: Mark2, b: Mark2): Mark2 = when {
        a == Mark2.INVALID || b == Mark2.INVALID -> Mark2.INVALID
        a == Mark2.CLAMPED || b == Mark2.CLAMPED -> Mark2.CLAMPED
        a == Mark2.ASSUMED || b == Mark2.ASSUMED -> Mark2.ASSUMED
        else -> Mark2.PLAIN
    }
}
