package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 专题门面装配验收：空数据回落空态判定；样本数据各子件非空；场景闸门随装配产出。
 */
class PartyTopicServiceTest {

    @Test
    fun `空素材各子件均判空态`() {
        val empty = PartyTopicService.load(
            eventsRaw = emptyList(),
            areasRaw = emptyList(),
            marchRaw = emptyList(),
            conferenceRaw = emptyList(),
            relationPersonRaw = emptyList(),
            relationEdgeRaw = emptyList(),
            scenarioRaw = emptyMap(),
        )
        assertTrue(empty.timelineEmpty)
        assertTrue(empty.areasEmpty)
        assertTrue(empty.marchEmpty)
        assertTrue(empty.conferencesEmpty)
        assertTrue(empty.relationsEmpty)
    }

    @Test
    fun `样本素材装配后各子件非空且场景闸门通过`() {
        val scenarioRaw: Map<String, Any?> = mapOf(
            "disclaimer" to ChishuiGuard.DISCLAIMER,
            "sides" to listOf(mapOf("name" to "中央红军")),
            "phases" to (1..4).map {
                mapOf("name" to "第 $it 渡赤水", "crossings" to emptyList<String>(), "armies" to emptyList<Any>())
            },
        )
        val data = PartyTopicService.load(
            eventsRaw = listOf(
                mapOf("year" to 1921, "title" to "中共一大召开", "summary" to "背景", "source" to "S1"),
            ),
            areasRaw = listOf(
                mapOf(
                    "id" to "base-1", "name" to "陕甘宁", "year" to 1935, "source" to "S1",
                    "geometry" to mapOf(
                        "type" to "Polygon",
                        "coordinates" to listOf(
                            listOf(listOf(107.0, 36.0), listOf(106.0, 36.5), listOf(107.0, 36.0)),
                        ),
                    ),
                ),
            ),
            marchRaw = listOf(
                mapOf("segIndex" to 7, "name" to "四渡赤水", "fromPlace" to "土城", "source" to "S1"),
            ),
            conferenceRaw = listOf(
                mapOf("name" to "遵义会议", "year" to 1935, "source" to "S1"),
            ),
            relationPersonRaw = listOf(
                mapOf("id" to "mao", "name" to "毛泽东", "core" to "true"),
                mapOf("id" to "zhou", "name" to "周恩来", "core" to "true"),
            ),
            relationEdgeRaw = listOf(
                mapOf("source" to "mao", "target" to "zhou", "relation" to "长期共事", "sourceRef" to "S1"),
            ),
            scenarioRaw = scenarioRaw,
        )

        assertFalse(data.timelineEmpty)
        assertFalse(data.areasEmpty)
        assertFalse(data.marchEmpty)
        assertFalse(data.conferencesEmpty)
        assertFalse(data.relationsEmpty)
        assertEquals(1, data.relations.graph.edges.size)
        assertEquals("S1", data.relations.graph.edges.single().chapters.single())
        requireNotNull(data.scenarioGuard)
        assertTrue(data.scenarioGuard.ok)
    }
}
