package io.legado.app.core.host.plinthweight

/**
 * 础·承重权重主机：两套口径加权，输出排序后的 TopK 与权重贡献分解。
 *
 * 纯 JVM；nowMs 由调用方注入，主机不持有可变时钟。
 * 校验口径：非法入参返回 Failed 并附首个违规下标，绝不抛异常、绝不返回 null。
 */
class PlinthWeightHost {

    private companion object {
        /** TopK 下限：小于 1 没有排序意义。 */
        const val MIN_TOP_K = 1
    }

    /**
     * 由构件列表加权排序。
     *
     * @param samples 待加权构件；空列表记空态。
     * @param scheme 权重口径：按跨度或按荷载。
     * @param topK 请求返回的前 K 条；小于 1 记失败，超过构件数时截断并降级提示。
     * @param nowMs 调用方时间戳，原样透传。
     */
    fun rank(
        samples: List<WeightSample>,
        scheme: WeightScheme,
        topK: Int,
        nowMs: Long,
    ): WeightState {
        if (samples.isEmpty()) {
            return WeightState.Empty(
                reason = "sample_list_empty",
                suggestion = "待加权构件为空：请先列入各柱础构件，再算承重排序。",
                nowMs = nowMs,
            )
        }
        if (topK < MIN_TOP_K) {
            return WeightState.Failed("top_k_invalid", -1, nowMs)
        }

        // 逐条校验：跨度拦 NaN 与负数，荷载拦 NaN 与负数，定位首个违规构件。
        for ((i, s) in samples.withIndex()) {
            if (!s.span.isFinite()) return WeightState.Failed("span_nan", i, nowMs)
            if (s.span < 0) return WeightState.Failed("span_negative", i, nowMs)
            if (!s.load.isFinite()) return WeightState.Failed("load_nan", i, nowMs)
            if (s.load < 0) return WeightState.Failed("load_negative", i, nowMs)
        }

        val weights = samples.map { weightOf(it, scheme) }
        val total = weights.sum()
        if (total <= 0.0) {
            // 全零权重时占比无定义：条目保留，share 全记 0，不除出无穷值。
            val entries = samples.indices.map { WeightEntry(rank = it + 1, weight = 0.0, share = 0.0) }
            val model = WeightModel(scheme, 0.0, entries, entries, nowMs)
            return WeightState.Degraded(model, "all_weights_zero")
        }

        // 排序：权重降序；权重并列时保留原始下标升序，保证结果确定可复算。
        val order = samples.indices.sortedWith(
            compareByDescending<Int> { weights[it] }.thenBy { it },
        )
        val entries = order.mapIndexed { rank, index ->
            WeightEntry(
                rank = rank + 1,
                weight = weights[index],
                share = weights[index] / total,
            )
        }
        val clampedK = minOf(topK, entries.size)
        val topKList = entries.take(clampedK)
        val model = WeightModel(
            scheme = scheme,
            totalWeight = total,
            entries = entries,
            topK = topKList,
            nowMs = nowMs,
        )
        return if (topK > entries.size) {
            WeightState.Degraded(model, "k_clamped")
        } else {
            WeightState.Ready(model)
        }
    }

    /** 口径换算：按跨度取跨度值，按荷载取荷载值；两套口径互不折算，避免量纲混用。 */
    private fun weightOf(sample: WeightSample, scheme: WeightScheme): Double = when (scheme) {
        WeightScheme.BY_SPAN -> sample.span
        WeightScheme.BY_LOAD -> sample.load
    }
}
