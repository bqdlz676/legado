package io.legado.app.core.topics.catalog

/**
 * 时间线节点归一快照：`timeline.json` 的 `entries` 与 `events.json` 的 `events` 同口径。
 *
 * 缺考口径：年份取不到记 [year] = null 并标 [noYear]，节点不丢、排到有序结果末尾；
 * 月 / 日 / 地点 / 坐标同理记 null，不补默认值。本件只做读取与排序，不做检索窗口、
 * 不做人物归并、不算日期跨度。
 */
data class TimelineNode(
    val id: String?,
    val title: String?,
    val year: Int?,
    val month: Int?,
    val day: Int?,
    val place: String?,
    val lon: Double?,
    val lat: Double?,
    val kind: String?,
    /** 年份缺考标记：[year] == null 时为 true。 */
    val noYear: Boolean,
)

/** 时间线装载结论：有序节点表；JSON 本体畸形带偏移与原因。 */
sealed interface TimelineResult {
    data class Ok(val nodes: List<TimelineNode>) : TimelineResult
    data class Malformed(val offset: Int, val reason: String) : TimelineResult
}

object TopicTimeline {

    /** 业务件里时间线数组的候选键，按 schema 出现口径依次回退。 */
    private val ARRAY_KEYS = listOf("entries", "events")

    /**
     * 装载一份时间线文本；null / 空白按空表降级（缺件与畸形区分留痕），JSON 畸形返
     * [TimelineResult.Malformed] 不抛。
     */
    fun load(text: String?): TimelineResult {
        if (text == null || text.isBlank()) return TimelineResult.Ok(emptyList())
        when (val outcome = TopicJson.parse(text)) {
            is JsonOutcome.Malformed ->
                return TimelineResult.Malformed(outcome.offset, outcome.reason)
            is JsonOutcome.Ok -> {
                val root = TopicJson.obj(outcome.value)
                val records = ARRAY_KEYS.firstNotNullOfOrNull { key ->
                    (root[key] as? List<Any?>)
                } ?: emptyList()
                val nodes = records.mapNotNull { record -> toNode(TopicJson.obj(record)) }
                return TimelineResult.Ok(sort(nodes))
            }
        }
    }

    /** 单条记录 → 节点；记录不是对象时跳过，不计入坏行外抛。 */
    private fun toNode(obj: Map<String, Any?>): TimelineNode {
        val year = TopicJson.num(obj["year"])?.let { if (it.isFinite()) it.toInt() else null }
        val lon = geoNum(obj["lon"]) ?: geoNum(obj["lng"])
        val lat = geoNum(obj["lat"])
        return TimelineNode(
            id = TopicJson.str(obj["id"]),
            title = TopicJson.str(obj["title"]),
            year = year,
            month = TopicJson.num(obj["month"])?.toInt(),
            day = TopicJson.num(obj["day"])?.toInt(),
            place = TopicJson.str(obj["city"]) ?: TopicJson.str(obj["place"]),
            lon = lon,
            lat = lat,
            kind = TopicJson.str(obj["kind"]),
            noYear = year == null,
        )
    }

    /** 坐标数值：非有限数记 null，避免 NaN 渗进上层几何判断。 */
    private fun geoNum(value: Any?): Double? {
        val num = TopicJson.num(value) ?: return null
        return if (num.isFinite()) num else null
    }

    /**
     * 稳定排序：有年份节点按年份升序在前；缺年份节点整体排末尾，彼此保文件原顺序。
     * 同年份不二次细分（月份 / 日归上层窗口层口径，本层不抢排序规则）。
     */
    private fun sort(nodes: List<TimelineNode>): List<TimelineNode> {
        val timed = nodes.filter { !it.noYear }
        val yearless = nodes.filter { it.noYear }
        return timed.sortedBy { it.year ?: 0 } + yearless
    }
}
