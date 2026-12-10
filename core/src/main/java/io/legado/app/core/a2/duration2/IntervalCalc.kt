package io.legado.app.core.a2.duration2

/**
 * 时长与区间算术内核：交 / 并 / 差、就近档位取整、跨零点钟点差。
 *
 * 纯函数、不可变入参出参；区间一律半开 [start, end)，与排版层切片口径对齐。
 * 本层不读系统时钟、不联网、不做 IO；时间口径（分钟 / 秒）由上层带入。
 */
object IntervalCalc {

    private fun invalidInput(a: HalfOpenSpan, b: HalfOpenSpan): Boolean =
        a.mark == Mark2.INVALID || b.mark == Mark2.INVALID

    /**
     * 区间交集：[max(starts), min(ends))；无重叠返零长区间并标 [Mark2.INVALID]。
     */
    fun intersect(a: HalfOpenSpan, b: HalfOpenSpan): HalfOpenSpan {
        if (invalidInput(a, b)) return HalfOpenSpan(0, 0, Mark2.INVALID)
        val lower = maxOf(a.start, b.start)
        val upper = minOf(a.end, b.end)
        if (lower >= upper) return HalfOpenSpan(lower, lower, Mark2.INVALID)
        val mark = worstMark(a.mark, b.mark)
        return HalfOpenSpan(lower, upper, mark)
    }

    /**
     * 区间并集：两段重叠或端点相接时合并为一段；相离返 null（不强行拼成一段）。
     */
    fun union(a: HalfOpenSpan, b: HalfOpenSpan): HalfOpenSpan? {
        if (invalidInput(a, b)) return null
        val connected = b.start <= a.end && a.start <= b.end
        if (!connected) return null
        val mark = worstMark(a.mark, b.mark)
        return HalfOpenSpan(minOf(a.start, b.start), maxOf(a.end, b.end), mark)
    }

    /**
     * 区间差集：a 扣去 b 后剩余的段，至多两段；无重叠时原样返回 a。
     */
    fun difference(a: HalfOpenSpan, b: HalfOpenSpan): List<HalfOpenSpan> {
        if (invalidInput(a, b)) return emptyList()
        if (b.end <= a.start || b.start >= a.end) return listOf(a)
        val result = ArrayList<HalfOpenSpan>(2)
        if (a.start < b.start) result.add(HalfOpenSpan(a.start, b.start, a.mark))
        if (b.end < a.end) result.add(HalfOpenSpan(b.end, a.end, a.mark))
        return result
    }

    /**
     * 时长就近档位取整（四舍五入，半值向上）；负时长判 [Mark2.INVALID] 归零。
     */
    fun roundToTier(minutes: Long, tier: RoundTier): RoundResult {
        if (minutes < 0L) return RoundResult(0L, Mark2.INVALID)
        val step = tier.minutes
        val rounded = ((minutes + step / 2L) / step) * step
        return RoundResult(rounded, Mark2.PLAIN)
    }

    /**
     * 一日内两钟点间隔：t2 早于 t1 视为跨夜，间隔按 t2 + 1440 - t1 计。
     *
     * @param t1 起点分钟数（0..1439），越界夹回并标 [Mark2.CLAMPED]
     * @param t2 终点分钟数（0..1439），越界夹回并标 [Mark2.CLAMPED]
     */
    fun wallGap(t1: Int, t2: Int): WallClockGap {
        var mark = Mark2.PLAIN
        val safe1 = if (t1 in 0..1439) t1 else {
            mark = Mark2.CLAMPED
            t1.coerceIn(0, 1439)
        }
        val safe2 = if (t2 in 0..1439) t2 else {
            mark = Mark2.CLAMPED
            t2.coerceIn(0, 1439)
        }
        val crosses = safe2 < safe1
        val minutes = if (crosses) safe2 + 1440 - safe1 else safe2 - safe1
        return WallClockGap(minutes = minutes.toLong(), crossesMidnight = crosses, mark = mark)
    }

    /** 两段标记合并：非法 > 推定 > 钳制 > 正常。 */
    private fun worstMark(left: Mark2, right: Mark2): Mark2 {
        val rank = mapOf(Mark2.PLAIN to 0, Mark2.ASSUMED to 1, Mark2.CLAMPED to 2, Mark2.INVALID to 3)
        return if ((rank[left] ?: 0) >= (rank[right] ?: 0)) left else right
    }
}
