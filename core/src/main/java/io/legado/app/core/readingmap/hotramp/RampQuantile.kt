package io.legado.app.core.readingmap.hotramp

/**
 * 分位阈值内核：从非零强度样本算分位点，供色阶分档。
 *
 * 〔口径〕
 * 1. 只取 >0 的有限值；≤0、NaN、±Inf 不进分位池（零值走透明，不参与阈值）；
 * 2. 分位点用线性插值（统计库常用口径）：排序后按位序在相邻两点间插值；
 * 3. 分位参数须 ∈ (0,1)；输出阈值去重并升序；空池 / 单值池返回空表
 *    （上层全落首档实色，阈值件不替上层配色）；
 * 4. 纯函数：同一份样本两次求值逐值一致；不读时钟、不随机。
 */
object RampQuantile {

    /**
     * 计算分位阈值。
     *
     * @param values 强度样本
     * @param quantiles 分位系数，如 0.25 / 0.5 / 0.75；须 ∈ (0,1)
     * @return 升序去重后的阈值表；空池返回空表
     */
    fun thresholds(values: List<Double>, quantiles: List<Double>): List<Double> {
        val pool = values.filter { it.isFinite() && it > 0.0 }.sorted()
        if (pool.isEmpty()) return emptyList()
        val out = ArrayList<Double>()
        for (q in quantiles) {
            require(q > 0.0 && q < 1.0) { "分位系数须 ∈ (0,1)，实际 $q" }
            out += quantile(pool, q)
        }
        return out.sorted().distinct()
    }

    /** 单分位线性插值；pool 已升序非空。 */
    private fun quantile(pool: List<Double>, q: Double): Double {
        if (pool.size == 1) return pool[0]
        val pos = q * (pool.size - 1)
        val lo = pos.toInt()
        val hi = (lo + 1).coerceAtMost(pool.size - 1)
        if (lo == hi) return pool[lo]
        val frac = pos - lo
        return pool[lo] + (pool[hi] - pool[lo]) * frac
    }
}
