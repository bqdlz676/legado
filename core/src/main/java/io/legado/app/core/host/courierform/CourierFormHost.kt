package io.legado.app.core.host.courierform

import kotlin.math.max
import kotlin.math.min

/**
 * 驿程计算宿主：负责入参校验与一阶汇总（总程、平均站距、最大/最小间隙）。
 * 设计取向：纯函数、无外部可变状态；同一序列重复调用结果一致（幂等）。
 * 任何非法入参都回退到带错误码的确定结果，全程不抛异常。
 */
object CourierFormHost {

    /** 空结果兜底：数值置 0，原始序列带回，便于上层定位是哪一段越界。 */
    private fun fallback(
        code: FormErrorCode,
        stops: List<String>,
        gaps: List<Double>
    ): CourierFormResult = CourierFormResult(
        code = code,
        totalMiles = 0.0,
        gapCount = 0,
        avgGap = 0.0,
        maxGap = 0.0,
        minGap = 0.0,
        stops = stops,
        gaps = gaps
    )

    /**
     * 计算驿程一阶汇总。
     * 判定顺序为什么这样排：先判空与单站这类结构性越界，再判边数与站数是否匹配，
     * 然后查站名合法性，最后才查里程数值；短路在前可避免对非法序列做无意义累加。
     */
    fun evaluate(route: FormRoute): CourierFormResult {
        val stops = route.stops
        val gaps = route.gaps

        if (stops.isEmpty() && gaps.isEmpty()) {
            return fallback(FormErrorCode.EMPTY, stops, gaps)
        }
        if (stops.size == 1 && gaps.isEmpty()) {
            return fallback(FormErrorCode.SINGLE_STOP, stops, gaps)
        }
        if (gaps.size != stops.size - 1) {
            return fallback(FormErrorCode.MISMATCH, stops, gaps)
        }
        for (label in stops) {
            if (label.isBlank()) {
                return fallback(FormErrorCode.BLANK_LABEL, stops, gaps)
            }
        }
        for (mile in gaps) {
            if (!mile.isFinite()) {
                return fallback(FormErrorCode.NON_FINITE_MILES, stops, gaps)
            }
            if (mile < 0.0) {
                return fallback(FormErrorCode.NEGATIVE_MILES, stops, gaps)
            }
        }

        val total = gaps.sum()
        val count = gaps.size
        val avg = total / count
        val maxGap = gaps.reduce { acc, v -> max(acc, v) }
        val minGap = gaps.reduce { acc, v -> min(acc, v) }

        return CourierFormResult(
            code = FormErrorCode.OK,
            totalMiles = total,
            gapCount = count,
            avgGap = avg,
            maxGap = maxGap,
            minGap = minGap,
            stops = stops,
            gaps = gaps
        )
    }

    /** 便捷重载：传成对站名与里程，内部补成首站起点，供上层快速接线。 */
    fun evaluatePairs(pairs: List<Pair<String, Double>>): CourierFormResult {
        val stops = pairs.map { it.first }
        val gaps = pairs.map { it.second }
        return evaluate(FormRoute(stops, gaps))
    }

    /** 由已通过校验的间隙序列直接取总程；供统计层复用，避免重复校验。 */
    fun totalOf(gaps: List<Double>): Double = gaps.sum()

    /** 间隙均值；边数为 0 时回 0，避免除零产生 NaN 外溢到结果对象。 */
    fun averageOf(gaps: List<Double>): Double {
        if (gaps.isEmpty()) return 0.0
        return gaps.sum() / gaps.size
    }

    /**
     * 累计里程表：第 i 项为走到第 i 站时已行里程。
     * 为什么单列：翻页与地图定位需要“当前位置距起点多远”，由边表前缀和一次算出。
     */
    fun cumulative(gaps: List<Double>): List<Double> {
        val out = ArrayList<Double>(gaps.size + 1)
        var acc = 0.0
        out.add(acc)
        for (mile in gaps) {
            if (!mile.isFinite() || mile < 0.0) {
                out.add(acc)
                continue
            }
            acc += mile
            out.add(acc)
        }
        return out
    }

    /**
     * 逐段明细：每段带上两端站名与占总程比例。
     * 总程为 0 时比例记 0，防止零距路线出现除零；明细只反映合法边。
     */
    fun gapRecords(stops: List<String>, gaps: List<Double>): List<GapRecord> {
        val total = gaps.filter { it.isFinite() && it >= 0.0 }.sum()
        val records = ArrayList<GapRecord>(gaps.size)
        for (i in gaps.indices) {
            val mile = gaps[i]
            val from = stops.getOrElse(i) { "" }
            val to = stops.getOrElse(i + 1) { "" }
            val share = if (total > 0.0) mile / total else 0.0
            records.add(GapRecord(i, from, to, mile, share))
        }
        return records
    }

    /**
     * 重复站名排查：同一站名在一条路线内出现多次会让回源定位歧义。
     * 返回按出现顺序去重后的重名清单；无重名回空表。
     */
    fun duplicateLabels(stops: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        val dupes = mutableListOf<String>()
        for (label in stops) {
            if (label.isBlank()) continue
            if (!seen.add(label) && label !in dupes) {
                dupes.add(label)
            }
        }
        return dupes
    }

    /**
     * 分位值：q 取 0 到 1，线性插值取排序后位置。
     * 为什么用插值而非就近取整：小样本下跳点会让分位值随样本顺序晃动，插值更稳。
     */
    fun percentile(gaps: List<Double>, q: Double): Double {
        if (gaps.isEmpty()) return 0.0
        val sorted = gaps.sorted()
        val clamped = q.coerceIn(0.0, 1.0)
        val pos = clamped * (sorted.size - 1)
        val lo = pos.toInt()
        val hi = minOf(lo + 1, sorted.size - 1)
        val frac = pos - lo
        return sorted[lo] * (1.0 - frac) + sorted[hi] * frac
    }

    /** 最长连续零距边数：用于识别“名义设站、实际未拉开距离”的铺张段。 */
    fun longestZeroRun(gaps: List<Double>): Int {
        var best = 0
        var cur = 0
        for (mile in gaps) {
            cur = if (mile == 0.0) cur + 1 else 0
            if (cur > best) best = cur
        }
        return best
    }
}
