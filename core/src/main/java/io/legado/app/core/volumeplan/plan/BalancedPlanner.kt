// BalancedPlanner：连续分组、体积差最小的均衡切分；前缀和预处理 + 二分答案判定容量，O(n log n)，不使用随机。
package io.legado.app.core.volumeplan.plan

import io.legado.app.core.volumeplan.measure.ChapterMetric

object BalancedPlanner {

    // volumes<=0 兜底为 1 卷；volumes>=章数时每章独立成卷，避免产生空卷或越界区间。
    fun plan(metrics: List<ChapterMetric>, volumes: Int): List<VolumeRange> {
        if (metrics.isEmpty()) return emptyList()
        val n = metrics.size
        val k = when {
            volumes <= 0 -> 1
            volumes >= n -> n
            else -> volumes
        }
        // 每章一卷：直接按序号落区间，无需二分。
        if (k == n) {
            val out = ArrayList<VolumeRange>(n)
            for (i in 0 until n) out.add(VolumeRange(i, i, metrics[i].chars))
            return out
        }
        // 单卷兜底：整本书装入一卷。
        if (k == 1) {
            var total = 0
            for (m in metrics) total += m.chars
            return listOf(VolumeRange(0, n - 1, total))
        }
        // 前缀和：O(n) 预处理，后续区间字数 O(1) 查询。
        val prefix = IntArray(n + 1)
        for (i in 0 until n) prefix[i + 1] = prefix[i] + metrics[i].chars
        // 二分答案：容量 C 越小所需卷数越多；判定贪心分组能否在 k 卷以内装下。
        var lo = 0
        for (m in metrics) if (m.chars > lo) lo = m.chars // 下界至少装下最长章，否则该章无法入卷。
        var hi = prefix[n]
        while (lo < hi) {
            val mid = (lo + hi) / 2
            if (canSplit(prefix, n, k, mid)) hi = mid else lo = mid + 1
        }
        val capacity = lo
        // 按容量贪心落卷：连续章节依次装入当前卷，超出容量即另起一卷，保证区间连续不交叉。
        val ranges = ArrayList<VolumeRange>()
        var start = 0
        var load = 0
        for (i in 0 until n) {
            val c = metrics[i].chars
            if (load > 0 && load + c > capacity) {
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

    // 判定：在给定容量下贪心装卷，所需卷数是否不超过 k；单章字数已由下界保证不超容量。
    private fun canSplit(prefix: IntArray, n: Int, k: Int, capacity: Int): Boolean {
        var groups = 1
        var load = 0
        for (i in 0 until n) {
            val c = prefix[i + 1] - prefix[i]
            if (load + c > capacity) {
                groups++
                load = c
                if (groups > k) return false
            } else {
                load += c
            }
        }
        return true
    }
}
