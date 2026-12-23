package io.legado.app.core.host.statsheet.agg

/**
 * 快照守恒与单调性校验：给折叠结果上三道独立闸，供存储落库前 / 视图渲染前把关。
 *
 * 三道闸互不从属：
 * - [sumsConserved] 总量守恒：各桶增量之和必须等于参考总量，防漏桶 / 重复折叠；
 * - [monotonicNotDecreasing] 单桶非负：按窗序每个桶的三项度量都不得为负，防回读错算成负增量；
 * - [noResetAcrossWindows] 跨窗不重置：累计量沿窗序不得被一笔负增量拖回零以下，防跨窗口径串账。
 *
 * 空表一律通过：空快照既无漏桶也无回落，校验不应把空态判红。
 * 纯度：纯内存数值比对，不读钟、不碰 IO。
 */
object AggregateCheck {

    /**
     * 总量守恒：快照各桶增量之和等于参考 [total]；空表且参考为零时通过。
     */
    fun sumsConserved(snapshot: List<DeltaBucket>, total: ReadingDelta): Boolean {
        val sum = snapshot.fold(ReadingDelta.zero()) { acc, bucket -> acc + bucket.delta }
        return sum.chars == total.chars &&
            sum.durationMs == total.durationMs &&
            sum.pageTurns == total.pageTurns
    }

    /**
     * 单桶非负：每个桶的字数 / 时长 / 翻页都 ≥ 0；空表通过。
     */
    fun monotonicNotDecreasing(snapshot: List<DeltaBucket>): Boolean = snapshot.all {
        it.delta.chars >= 0 && it.delta.durationMs >= 0L && it.delta.pageTurns >= 0
    }

    /**
     * 跨窗不重置：累计量沿窗序累加后不得低于零；出现负增量把累计拖穿即判不通过；空表通过。
     */
    fun noResetAcrossWindows(snapshot: List<DeltaBucket>): Boolean {
        var cumChars = 0
        var cumDurationMs = 0L
        var cumTurns = 0
        for (bucket in snapshot) {
            cumChars += bucket.delta.chars
            cumDurationMs += bucket.delta.durationMs
            cumTurns += bucket.delta.pageTurns
            if (cumChars < 0 || cumDurationMs < 0L || cumTurns < 0) return false
        }
        return true
    }
}
