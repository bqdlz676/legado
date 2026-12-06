package io.legado.app.core.timeline.compress

import kotlin.math.max
import kotlin.math.min

/**
 * 簇数预算裁剪器（纯计算对象，纯 JVM）。
 *
 * 为什么独立成件：首段聚簇只看间距门槛，可能产出过多簇；上层还有总簇数上限（画布容纳量）。
 * 本件在既成簇清单上做二级合并：超预算时反复合并间距最近的相邻簇，直到簇数落在上限内。
 * 两段职责分开，便于单测分别验证「间距聚簇」与「预算收敛」。
 *
 * 〔合并口径〕
 * - 只合并相邻簇（按首点 x 升序后的左右邻居），不跨簇跳跃；最近邻以右簇首点与左簇尾点的
 *   像素间距度量，并列取最靠左的一对。
 * - 合并后首末继承左首 / 右尾；保留清单与万众目清单取并集去重；成员数相加。
 * - 上限 ≤ 0 判非法；空簇表出空态，不崩溃。
 */
object ClusterBudget {

    /**
     * 主入口：既成簇清单 + 总簇数上限 → 裁剪后的封闭结果。
     *
     * @param clusters 首段聚簇产物，按首点 x 升序
     * @param maxClusters 总簇数上限；须 ≥ 1
     * @param points 原始点表，仅用于回查端点 x 计算相邻间距，不被修改
     */
    fun enforce(
        clusters: List<TimelineCluster>,
        maxClusters: Int,
        points: List<CompressPoint>,
    ): CompressResult {
        if (clusters.isEmpty()) {
            return CompressResult.Empty("入参簇清单为空，出空簇结果而非崩溃")
        }
        if (maxClusters <= 0) {
            return CompressResult.Invalid(
                reason = "总簇数上限 $maxClusters 非法，须 ≥ 1",
                badIds = emptyList(),
            )
        }

        val xBy = points.associate { it.id to it.x }
        var working = clusters.toMutableList()
        while (working.size > maxClusters) {
            val pair = nearestAdjacentPair(working, xBy)
            val merged = merge(working[pair], working[pair + 1])
            working = (working.subList(0, pair) + merged + working.subList(pair + 2, working.size))
                .toMutableList()
        }

        val report = CompressionReport(
            inputCount = points.size,
            keptCount = working.sumOf { it.keptIds.size },
            droppedCount = max(0, points.size - working.sumOf { it.keptIds.size }),
            clusterCount = working.size,
            ratio = if (points.isEmpty()) 0.0 else {
                val dropped = max(0, points.size - working.sumOf { it.keptIds.size })
                min(1.0, max(0.0, dropped.toDouble() / points.size))
            },
        )
        return CompressResult.Success(clusters = working.toList(), report = report)
    }

    /**
     * 找间距最近的相邻簇对下标；并列取最左对。
     *
     * 回查不到端点 x 时按 0.0 兜底：簇清单与点表不同源属于调用方装配错误，纯计算层不抛
     * 异常，用 0 间距保证合并仍可继续推进。
     */
    private fun nearestAdjacentPair(
        clusters: List<TimelineCluster>,
        xBy: Map<String, Double>,
    ): Int {
        var best = 0
        var bestGap = Double.POSITIVE_INFINITY
        for (i in 0 until clusters.size - 1) {
            val leftEnd = xBy[clusters[i].lastId] ?: 0.0
            val rightStart = xBy[clusters[i + 1].firstId] ?: 0.0
            val gap = rightStart - leftEnd
            if (gap < bestGap) {
                best = i
                bestGap = gap
            }
        }
        return best
    }

    /** 合并左右相邻簇：首末继承、清单并集去重、成员数相加。 */
    private fun merge(left: TimelineCluster, right: TimelineCluster): TimelineCluster {
        val kept = mutableListOf<String>()
        for (id in left.keptIds) if (kept.none { it == id }) kept.add(id)
        for (id in right.keptIds) if (kept.none { it == id }) kept.add(id)
        val headlines = mutableListOf<String>()
        for (id in left.headlineIds) if (headlines.none { it == id }) headlines.add(id)
        for (id in right.headlineIds) if (headlines.none { it == id }) headlines.add(id)
        return TimelineCluster(
            firstId = left.firstId,
            lastId = right.lastId,
            keptIds = kept.toList(),
            headlineIds = headlines.toList(),
            memberCount = left.memberCount + right.memberCount,
        )
    }
}
