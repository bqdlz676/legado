package io.legado.app.core.topics.catalog

/**
 * 单专题对账统计：节点规模 / 有时间节点 / 有坐标点 / 未解条数。
 *
 * 为什么统计独立成件：目录层、时间线层、路线层各自只出归一快照，对账口径收口在一处，
 * 避免上层各算各的导致「节点数」「坐标点数」口径漂移。统计只读快照，不回读资产件。
 */
data class TopicStats(
    /** 时间线节点总数（含缺年份节点，不丢）。 */
    val nodeCount: Int,
    /** 其中有年份的节点数。 */
    val timedNodeCount: Int,
    /** 有坐标的点数：时间线带坐标节点 + 路线带坐标站点。 */
    val geocodedPointCount: Int,
    /** 清单登记未解条数；清单缺考记 0。 */
    val unresolvedCount: Int,
)

object TopicStatsResolver {

    /**
     * 由清单与两类快照汇总；入参空表按 0 计，不抛穿透。
     */
    fun compute(
        manifest: TopicManifest?,
        timeline: List<TimelineNode>,
        routes: List<RouteStation>,
    ): TopicStats {
        val timed = timeline.count { !it.noYear }
        val geoTimeline = timeline.count { it.lon != null && it.lat != null }
        val geoRoutes = routes.count { it.lon != null && it.lat != null }
        return TopicStats(
            nodeCount = timeline.size,
            timedNodeCount = timed,
            geocodedPointCount = geoTimeline + geoRoutes,
            unresolvedCount = manifest?.unresolvedCount ?: 0,
        )
    }
}
