// GreedyPlanner：按目标字数贪心装卷；逐章累加，超过目标即封卷另起一卷，targetChars<=0 兜底为单卷。
package io.legado.app.core.volumeplan.plan

import io.legado.app.core.volumeplan.measure.ChapterMetric

object GreedyPlanner {

    // targetChars<=0 兜底单卷：非法目标字数不参与装卷，整书一卷，避免零容量把每章拆成空卷。
    fun plan(metrics: List<ChapterMetric>, targetChars: Int): List<VolumeRange> {
        if (metrics.isEmpty()) return emptyList()
        // 非法目标字数不参与装卷：整书兜底一卷，避免零容量把每章拆成空卷。
        if (targetChars <= 0) {
            var total = 0
            for (m in metrics) total += m.chars
            return listOf(VolumeRange(0, metrics.size - 1, total))
        }
        val target = targetChars
        val n = metrics.size
        // 前缀和：区间字数 O(1) 汇总，封卷时直接取差值。
        val prefix = IntArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + metrics[i].chars
        val ranges = ArrayList<VolumeRange>()
        var start = 0
        var load = 0
        for (i in 0 until n) {
            val c = metrics[i].chars
            // 当前卷已有内容且再加本章会超目标，则封卷；首章无论字数多少都先入卷，保证不丢章。
            if (load > 0 && load + c > target) {
                ranges.add(VolumeRange(start, i - 1, prefix[i] - prefix[start]))
                start = i
                load = c
            } else {
                load += c
            }
        }
        if (start < n) ranges.add(VolumeRange(start, n - 1, prefix[n] - prefix[start]))
        return ranges
    }
}
