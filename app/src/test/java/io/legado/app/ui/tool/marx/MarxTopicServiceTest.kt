package io.legado.app.ui.tool.marx

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D18 专题门面装配验收：空数据回落空态判定；样本数据三段子件非空。
 */
class MarxTopicServiceTest {

    @Test
    fun `三份空素材 三个子件均判空态`() {
        val empty = MarxTopicService.load(emptyMap(), emptyMap(), emptyMap())
        assertTrue(empty.timelineEmpty)
        assertTrue(empty.conceptsEmpty)
        assertTrue(empty.routesEmpty)
    }

    @Test
    fun `样本素材装配后三段子件非空`() {
        val timelineRaw: Map<String, Any?> = mapOf(
            "entries" to listOf(
                mapOf(
                    "person" to "marx",
                    "year" to 1867,
                    "events" to listOf(mapOf("text" to "《资本论》第一卷出版", "source" to "S1")),
                    "works" to listOf(
                        mapOf("title" to "资本论（第一卷）", "year" to 1867, "kind" to "著作", "source" to "S1"),
                    ),
                ),
            ),
        )
        val conceptRaw: Map<String, Any?> = mapOf(
            "concepts" to listOf(
                mapOf("id" to "surplus-value", "label" to "剩余价值", "work" to "资本论", "source" to "S1"),
            ),
        )
        val routeRaw: Map<String, Any?> = mapOf(
            "routes" to listOf(
                mapOf("person" to "marx", "place" to "伦敦", "lat" to 51.5, "lng" to -0.12),
            ),
        )

        val data = MarxTopicService.load(timelineRaw, conceptRaw, routeRaw)
        assertFalse(data.timelineEmpty)
        assertFalse(data.conceptsEmpty)
        assertFalse(data.routesEmpty)
    }
}
