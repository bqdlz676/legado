package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 百年双线时间轴验收：出处闸门、年份窗口、上下行分流、按年分组。
 * 规格：D19 ①；合规：出处缺失条目不入库（路线 §7.3）。
 */
class PartyTimelineTest {

    private fun event(
        year: Int,
        title: String,
        source: String? = "S1",
        line: String? = null,
        summary: String = "背景摘要",
    ): Map<String, Any?> = mapOf(
        "id" to "ev-$year",
        "year" to year,
        "title" to title,
        "summary" to summary,
        "source" to source,
        "line" to line,
    )

    @Test
    fun `装载事件并按年份升序分组`() {
        val bundle = PartyTimeline.parse(
            listOf(
                event(1949, "开国大典"),
                event(1921, "中共一大召开"),
            )
        )
        assertEquals(2, bundle.events.size)
        assertEquals(0, bundle.rejected)
        assertEquals(listOf(1921, 1949), PartyTimeline.byYear(bundle.events).keys.toList())
    }

    @Test
    fun `出处缺失事件被闸门挡下并计数`() {
        val bundle = PartyTimeline.parse(
            listOf(
                event(1935, "无来源事件", source = null),
                event(1935, "有来源事件"),
            )
        )
        assertEquals(1, bundle.events.size)
        assertEquals(1, bundle.rejected)
    }

    @Test
    fun `年份窗口外条目挡下`() {
        val bundle = PartyTimeline.parse(
            listOf(
                event(1900, "窗口前"),
                event(2030, "窗口后"),
            )
        )
        assertTrue(bundle.events.isEmpty())
        assertEquals(2, bundle.rejected)
    }

    @Test
    fun `上行 CPC 下行国际共运分流`() {
        val bundle = PartyTimeline.parse(
            listOf(
                event(1921, "CPC 事件"),
                event(1949, "国际共运事件", line = "international"),
            )
        )
        assertEquals(1, PartyTimeline.byLine(bundle.events, EventLine.CPC).size)
        assertEquals(1, PartyTimeline.byLine(bundle.events, EventLine.INTERNATIONAL).size)
    }
}
