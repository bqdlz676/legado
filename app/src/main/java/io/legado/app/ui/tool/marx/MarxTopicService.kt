package io.legado.app.ui.tool.marx

/**
 * D18 · 专题装配门面：把时间轴 / 概念图 / 行迹三条数据契约汇合成一份不可变快照。
 *
 * 依赖待接：assets JSON → [Map] 的读取（Gson / org.json）、三 Tab Compose 宿主、
 * D14 Canvas 数据入口、D17 世界地图行迹通道，均归后续视图接线单；本门面只吃已解析 Map，
 * 便于纯 JVM 单测，且不反向持有 Context / 生命周期（路线 §3.1 依赖方向约束）。
 */
object MarxTopicService {

    /** 一份专题快照：三个子件各自带空态判定，空数据走既有空态三变体，不编造年份篇目。 */
    data class TopicData(
        val timeline: MarxTimeline.Bundle,
        val concepts: MarxConceptGraph.Result,
        val routes: MarxRoutes.Result,
    ) {
        val timelineEmpty: Boolean get() = timeline.events.isEmpty() && timeline.works.isEmpty()
        val conceptsEmpty: Boolean get() = concepts.graph.nodes.isEmpty()
        val routesEmpty: Boolean get() = routes.lines.all { it.points.isEmpty() }
    }

    fun load(
        timelineRaw: Map<String, Any?>,
        conceptRaw: Map<String, Any?>,
        routeRaw: Map<String, Any?>,
    ): TopicData {
        val timeline = MarxTimeline.parseEntries(MarxMaps.list(timelineRaw, "entries"))

        val concepts = MarxConceptGraph.build(
            MarxMaps.list(conceptRaw, "concepts").mapNotNull {
                MarxConcept.fromMap(it as? Map<String, Any?> ?: return@mapNotNull null)
            }
        )

        val routes = MarxRoutes.build(
            MarxMaps.list(routeRaw, "routes").mapNotNull {
                MarxRoutePoint.fromMap(it as? Map<String, Any?> ?: return@mapNotNull null)
            }
        )

        return TopicData(timeline, concepts, routes)
    }
}
