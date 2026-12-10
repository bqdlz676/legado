package io.legado.app.ui.tool.marx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D18 时间轴 + 著作年表装载 / 分流 / 分组纯逻辑验收。
 * 规格：`docs/问题清单.md` D18 ①；合规闸门：出处缺失条目不入库（路线 §4.4 / §7.3）。
 */
class MarxTimelineTest {

    private fun entry(
        person: String,
        year: Int,
        events: List<Map<String, Any?>> = emptyList(),
        works: List<Map<String, Any?>> = emptyList(),
        worldContext: List<String> = emptyList(),
    ): Map<String, Any?> = mapOf(
        "person" to person,
        "year" to year,
        "events" to events,
        "works" to works,
        "worldContext" to worldContext,
    )

    @Test
    fun `装载事件与著作并按年份升序分组`() {
        val bundle = MarxTimeline.parseEntries(
            listOf(
                entry(
                    person = "marx", year = 1848,
                    events = listOf(
                        mapOf("text" to "发表《共产党宣言》", "source" to "S1", "license" to "PD"),
                    ),
                    works = listOf(
                        mapOf("title" to "共产党宣言", "year" to 1848, "kind" to "著作", "source" to "S1"),
                    ),
                ),
                entry(
                    person = "engels", year = 1878,
                    events = listOf(
                        mapOf("text" to "《反杜林论》出版", "source" to "S2"),
                    ),
                ),
            )
        )

        assertEquals(2, bundle.events.size)
        assertEquals(1, bundle.works.size)
        assertEquals(0, bundle.rejected)

        val eventsByYear = MarxTimeline.groupEventsByYear(bundle.events)
        assertEquals(listOf(1848, 1878), eventsByYear.keys.toList())
        assertEquals("发表《共产党宣言》", eventsByYear.getValue(1848).single().text)
    }

    @Test
    fun `人物分流 右上角恩切换只取恩格斯轴`() {
        val bundle = MarxTimeline.parseEntries(
            listOf(
                entry("marx", 1843, events = listOf(mapOf("text" to "抵巴黎", "source" to "S1"))),
                entry("engels", 1845, events = listOf(mapOf("text" to "居布鲁塞尔", "source" to "S1"))),
            )
        )

        val engels = MarxTimeline.eventsByPerson(bundle.events, MarxPerson.ENGELS)
        assertEquals(1, engels.size)
        assertEquals(MarxPerson.ENGELS, engels.single().person)
        assertTrue(MarxTimeline.eventsByPerson(bundle.events, MarxPerson.MARX).all { it.person == MarxPerson.MARX })
    }

    @Test
    fun `出处缺失的事件与著作被闸门挡下并计数`() {
        val bundle = MarxTimeline.parseEntries(
            listOf(
                entry(
                    "marx", 1844,
                    events = listOf(
                        mapOf("text" to "无来源事件"),
                        mapOf("text" to "有来源事件", "source" to "S9"),
                    ),
                    works = listOf(
                        mapOf("title" to "无来源著作", "year" to 1844),
                    ),
                ),
            )
        )

        assertEquals(1, bundle.events.size)
        assertTrue(bundle.works.isEmpty())
        assertEquals(2, bundle.rejected)
    }

    @Test
    fun `yearsOf 取事件与著作年份并集升序去重`() {
        val bundle = MarxTimeline.parseEntries(
            listOf(
                entry(
                    "marx", 1848,
                    events = listOf(mapOf("text" to "发表宣言", "source" to "S1")),
                ),
                entry(
                    "marx", 1867,
                    works = listOf(mapOf("title" to "资本论", "year" to 1867, "source" to "S1")),
                ),
            )
        )
        assertEquals(listOf(1848, 1867), MarxTimeline.yearsOf(bundle.events, bundle.works))
    }

    @Test
    fun `著作概念摘要缺省回落 null 不补编`() {
        val withoutSummary = MarxWork.fromMap(
            mapOf("person" to "marx", "year" to 1867),
            mapOf("title" to "资本论", "year" to 1867, "source" to "S1"),
        )
        assertEquals(null, withoutSummary?.conceptSummary)

        val withSummary = MarxWork.fromMap(
            mapOf("person" to "marx", "year" to 1867),
            mapOf("title" to "资本论", "year" to 1867, "source" to "S1", "conceptSummary" to "剩余价值生产"),
        )
        assertEquals("剩余价值生产", withSummary?.conceptSummary)
    }

    @Test
    fun `越界年份条目挡下不进时间轴`() {
        val bundle = MarxTimeline.parseEntries(
            listOf(
                entry("marx", 1200, events = listOf(mapOf("text" to "中世纪", "source" to "S1"))),
                entry("engels", 2050, events = listOf(mapOf("text" to "未来", "source" to "S1"))),
            )
        )
        assertTrue(bundle.events.isEmpty())
        assertEquals(2, bundle.rejected)
    }
}
