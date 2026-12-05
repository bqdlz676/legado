package io.legado.app.ui.tool.party

/**
 * D19 · 百年双线时间轴（清单 D19 ①：底部金线 1921—2021，上行暖金 CPC 事件，
 * 下行铜色国际共运；左右滑切年，点事件半屏 Sheet 显示背景 + 来源标注）。
 *
 * 本件只做装载 / 分流 / 分组；Timeline 组件复用既有件（路线 §5.2）。双线分段切点原文未给，
 * 列待裁；本层按条目自带 `line` 位分流，缺省归 CPC。
 */
object PartyTimeline {

    const val YEAR_FLOOR = 1921
    const val YEAR_CEIL = 2021

    data class Bundle(
        val events: List<PartyEvent>,
        val rejected: Int,
    )

    fun parse(rawEvents: List<Any?>): Bundle {
        val events = mutableListOf<PartyEvent>()
        var rejected = 0
        rawEvents.forEach { raw ->
            val ev = PartyEvent.fromMap(raw as? Map<String, Any?> ?: return@forEach)
            if (ev == null) { rejected++; return@forEach }
            if (ev.year !in YEAR_FLOOR..YEAR_CEIL) { rejected++; return@forEach }
            events.add(ev)
        }
        return Bundle(events, rejected)
    }

    /** 按年份升序分组，供左右滑切年取本年条目。 */
    fun byYear(events: List<PartyEvent>): Map<Int, List<PartyEvent>> =
        events.groupBy { it.year }.toSortedMap()

    /** 单线分流：上行 CPC / 下行国际共运。 */
    fun byLine(events: List<PartyEvent>, line: EventLine): List<PartyEvent> =
        events.filter { it.line == line }
}
