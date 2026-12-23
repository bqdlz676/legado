package io.legado.app.core.timeline.compress

import kotlin.math.max
import kotlin.math.min

/**
 * 密度聚簇器（纯计算对象，纯 JVM）。
 *
 * 为什么归 core：把像素间距低于门槛的相邻点聚合为簇，是给定坐标表与门槛后的纯规则；
 * 不做绘制、不接视图。聚簇按 x 升序单趟扫描：相邻两点间距 ≤ [gapPx] 归入同簇，> 门槛
 * 另起新簇（一维链聚簇，确定性可复算）。
 *
 * 〔簇内取舍口径〕
 * - 簇首、簇尾强制保留；万众目事件（[CompressPoint.headline]）强制保留；其余成员被压掉。
 * - 权重仅在未来做簇内二级取舍时使用；本阶段不按权重再丢首尾 / 头标，避免高权重覆盖
 *   锚点；负向权重不影响本阶段保留决策。
 * - 簇清单按首点 x 升序；同 x 并列按 id 字典序，保证同输入逐字一致。
 */
object Clusterizer {

    /**
     * 主入口：点表 + 像素间距门槛 → 封闭压缩结果。
     *
     * 校验顺序：空表 → [CompressResult.Empty]；门槛负数 / 空 id / 重复 id →
     * [CompressResult.Invalid]；通过后聚簇、取舍、出报表。
     *
     * @param points 点表；入参不被修改
     * @param gapPx 间距门槛（像素）；相邻间距 ≤ 此值即同簇；0 表示仅同坐标才合并
     */
    fun cluster(points: List<CompressPoint>, gapPx: Double): CompressResult {
        if (points.isEmpty()) {
            return CompressResult.Empty("入参点表为空，出空簇结果而非崩溃")
        }
        if (gapPx < 0.0) {
            return CompressResult.Invalid(
                reason = "间距门槛 $gapPx 为负数，门槛须 ≥ 0",
                badIds = emptyList(),
            )
        }

        val badIds = collectBadIds(points)
        if (badIds.isNotEmpty()) {
            return CompressResult.Invalid(
                reason = "存在空 id 或重复 id，无法确定性回查，未进入聚簇",
                badIds = badIds,
            )
        }

        val ordered = points.sortedWith(compareBy({ it.x }, { it.id }))
        val rawClusters = mutableListOf<MutableList<CompressPoint>>()
        var current = mutableListOf<CompressPoint>()
        for (point in ordered) {
            if (current.isEmpty()) {
                current.add(point)
                continue
            }
            val last = current.last()
            val gap = point.x - last.x
            if (gap <= gapPx) {
                current.add(point)
            } else {
                rawClusters.add(current)
                current = mutableListOf(point)
            }
        }
        if (current.isNotEmpty()) rawClusters.add(current)

        val clusters = rawClusters.map { members -> buildCluster(members) }
        val report = buildReport(points.size, clusters)
        return CompressResult.Success(clusters = clusters, report = report)
    }

    /**
     * 构建单簇：首 / 尾 / 万众目强制保留，去重后按 x 升序。
     *
     * 为什么首末单独留字段：上层画簇范围线只需要两端点；保留清单是描点集合，两份语义不混。
     */
    private fun buildCluster(members: List<CompressPoint>): TimelineCluster {
        val first = members.first()
        val last = members.last()
        val headlines = members.filter { it.headline }
        val kept = mutableListOf<CompressPoint>()
        kept.add(first)
        if (last.id != first.id) kept.add(last)
        for (head in headlines) {
            if (kept.none { it.id == head.id }) kept.add(head)
        }
        val keptOrdered = kept.sortedWith(compareBy({ it.x }, { it.id }))
        return TimelineCluster(
            firstId = first.id,
            lastId = last.id,
            keptIds = keptOrdered.map { it.id },
            headlineIds = headlines.map { it.id },
            memberCount = members.size,
        )
    }

    /** 汇总报表：保留数跨簇求和；压缩率在空表口径外已由入口拦截，此处不除零。 */
    private fun buildReport(inputCount: Int, clusters: List<TimelineCluster>): CompressionReport {
        val keptCount = clusters.sumOf { it.keptIds.size }
        val droppedCount = max(0, inputCount - keptCount)
        val ratio = if (inputCount == 0) 0.0 else droppedCount.toDouble() / inputCount
        return CompressionReport(
            inputCount = inputCount,
            keptCount = keptCount,
            droppedCount = droppedCount,
            clusterCount = clusters.size,
            ratio = min(1.0, max(0.0, ratio)),
        )
    }

    /** 收集坏 id：空串与重复串，去重字典序升序。 */
    private fun collectBadIds(points: List<CompressPoint>): List<String> {
        val seen = mutableMapOf<String, Int>()
        val bad = mutableSetOf<String>()
        for (point in points) {
            if (point.id.isBlank()) {
                bad.add("<空id>")
                continue
            }
            val count = seen[point.id] ?: 0
            seen[point.id] = count + 1
            if (count == 1) bad.add(point.id)
        }
        return bad.sorted()
    }
}
