package io.legado.app.ui.tool.party

/**
 * D19 · 专题装配门面：把双线时间轴 / 根据地 / 长征 / 会议 / 人物网 / 四渡赤水场景
 * 汇合成一份不可变快照。
 *
 * 依赖待接：assets JSON → [Map] 读取、四 Tab Compose 宿主、D14 Canvas 数据入口、
 * D17 中国地图党史图层通道、U12 推演内核接线，均归后续视图接线单；本门面只吃已解析 Map，
 * 纯 JVM 可单测，不反向持有 Context / 生命周期（路线 §3.1 依赖方向约束）。
 */
object PartyTopicService {

    data class TopicData(
        val timeline: PartyTimeline.Bundle,
        val areas: BaseAreaLayer.Bundle,
        val march: MarchRoute.Bundle,
        val conferences: ConferenceBoard.Bundle,
        val relations: PartyRelationGraph.Result,
        val scenario: ChishuiGuard.ChishuiScenario?,
        val scenarioGuard: ChishuiGuard.GuardResult?,
    ) {
        val timelineEmpty: Boolean get() = timeline.events.isEmpty()
        val areasEmpty: Boolean get() = areas.areas.isEmpty()
        val marchEmpty: Boolean get() = march.segments.isEmpty()
        val conferencesEmpty: Boolean get() = conferences.conferences.isEmpty()
        val relationsEmpty: Boolean get() = relations.graph.nodes.isEmpty()
    }

    fun load(
        eventsRaw: List<Any?>,
        areasRaw: List<Any?>,
        marchRaw: List<Any?>,
        conferenceRaw: List<Any?>,
        relationPersonRaw: List<Any?>,
        relationEdgeRaw: List<Any?>,
        scenarioRaw: Map<String, Any?>,
    ): TopicData {
        val timeline = PartyTimeline.parse(eventsRaw)
        val areas = BaseAreaLayer.parse(areasRaw)
        val march = MarchRoute.parse(marchRaw)
        val conferences = ConferenceBoard.parse(conferenceRaw)

        val persons = relationPersonRaw.mapNotNull { raw ->
            val map = raw as? Map<String, Any?> ?: return@mapNotNull null
            val id = PartyMaps.str(map, "id") ?: return@mapNotNull null
            val name = PartyMaps.str(map, "name") ?: return@mapNotNull null
            PartyRelationPerson(
                id = id,
                name = name,
                core = PartyMaps.str(map, "core")?.lowercase() == "true",
                note = PartyMaps.str(map, "note"),
            )
        }
        val edges = relationEdgeRaw.mapNotNull { raw ->
            val map = raw as? Map<String, Any?> ?: return@mapNotNull null
            val source = PartyMaps.str(map, "source") ?: return@mapNotNull null
            val target = PartyMaps.str(map, "target") ?: return@mapNotNull null
            PartyRelationEdge(
                source = source,
                target = target,
                relation = PartyMaps.str(map, "relation").orEmpty(),
                sourceRef = PartyMaps.str(map, "sourceRef"),
            )
        }
        val relations = PartyRelationGraph.build(persons, edges)

        val scenario = ChishuiGuard.parse(scenarioRaw)
        val scenarioGuard = scenario?.let { ChishuiGuard.validate(it) }

        return TopicData(timeline, areas, march, conferences, relations, scenario, scenarioGuard)
    }
}
