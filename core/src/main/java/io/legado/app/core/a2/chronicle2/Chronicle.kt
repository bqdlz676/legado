package io.legado.app.core.a2.chronicle2

/**
 * 大事记条目：标识、标题、公元年（null 为未知年）、朝代、备注。
 *
 * @param year 未知年允许 null；排序与裁剪都把未知年当作独立一档，不与已知年比大小。
 */
data class ChronicleEvent(
    val id: String,
    val title: String,
    val year: Long?,
    val dynasty: String,
    val note: String,
)

/**
 * 年表归并与裁剪：同年事件归组、按年排序、按时间跨度裁剪。
 *
 * 为什么归并与排序分开口径：归并回答「哪些事发生在同一年」，排序回答「年表怎么排」，
 * 两者消费场景不同；未知年在两个口径里都不参与年份比较。
 */
object ChronicleBook {

    /** 同期归并：按公元年分组，键为年份；未知年不入组图。 */
    fun mergeByYear(events: List<ChronicleEvent>): Map<Long, List<ChronicleEvent>> {
        val grouped = LinkedHashMap<Long, MutableList<ChronicleEvent>>()
        for (event in events) {
            val year = event.year ?: continue
            grouped.getOrPut(year) { mutableListOf() } += event
        }
        return grouped
    }

    /** 排序：已知年按年升序，未知年统一排末尾；同年内保持原顺序。 */
    fun sort(events: List<ChronicleEvent>): List<ChronicleEvent> {
        val known = events.filter { it.year != null }.sortedBy { it.year!! }
        val unknown = events.filter { it.year == null }
        return known + unknown
    }

    /**
     * 跨度裁剪：保留年份落在 [fromYear, toYear] 闭区间内的事件；任一边界为 null 即不裁该侧。
     * 未知年事件不参与区间比较，一律保留（避免未知年被边界误删）。
     */
    fun clipSpan(
        events: List<ChronicleEvent>,
        fromYear: Long?,
        toYear: Long?,
    ): List<ChronicleEvent> = events.filter { event ->
        val year = event.year ?: return@filter true
        when {
            fromYear != null && year < fromYear -> false
            toYear != null && year > toYear -> false
            else -> true
        }
    }
}
