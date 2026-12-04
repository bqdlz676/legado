package io.legado.app.core.timeline.topic

/**
 * 专题时间轴装载器：把马克思 schema v2 扁平记录与党史 events 归一成统一 [TimelineEntry]。
 *
 * 职责边界：本件只做「原始 JSON 记录 → 归一快照」的解析与缺考留痕；按年检索 / 就近
 * 归 [TimelineWindow]，行迹折线归 [RouteLine]，人物出场归 [PersonPresence]。本件不
 * 读盘、不联网、不取时钟随机；文本由构造缝注入，测试内联样本与生产数据包走同一口径。
 *
 * 口径回源：
 * - `assets/topics/marx/timeline.json`：`persons` / `entries` 扁平记录，`kind` 取
 *   event / work / 章节 / world；年月 / 坐标取不到置 null。
 * - `assets/topics/cpc/events.json`：`events` 数组，`kind` 为会议 / 政策制度等自由
 *   文案，归一为 [TimelineKind.EVENT]。
 *
 * 〔缺考口径〕字段缺失一律 null，不填默认值；id 或 title 解析不出的行进坏行清单，
 * 不进条目表。坏行计数按专题分键带出，供接线层对账。
 */
class TopicTimelineLoader private constructor(
    /** 归一后的全部条目，顺序为先马克思后党史；同年排序由窗口层负责。 */
    val entries: List<TimelineEntry>,
    /** 坏行计数：键为专题名，值为解析丢弃的记录条数。 */
    val skipped: Map<String, Int>,
) {

    companion object {

        /**
         * 文本装配入口：两份资产文本分别注入；任一缺失按空表降级，不抛异常。
         *
         * @param marxTimeline 马克思 timeline.json 文本；null / 空白 → 马克思侧空表
         * @param cpcEvents 党史 events.json 文本；null / 空白 → 党史侧空表
         */
        fun fromTexts(marxTimeline: String?, cpcEvents: String?): TopicTimelineLoader {
            val marxEntries = mutableListOf<TimelineEntry>()
            var marxSkipped = 0
            parseRecordArray(JsonMini.parse(marxTimeline), "entries") { record ->
                val entry = record.toMarxEntry()
                if (entry == null) marxSkipped++ else marxEntries += entry
            }
            val cpcEntries = mutableListOf<TimelineEntry>()
            var cpcSkipped = 0
            parseRecordArray(JsonMini.parse(cpcEvents), "events") { record ->
                val entry = record.toCpcEntry()
                if (entry == null) cpcSkipped++ else cpcEntries += entry
            }
            return TopicTimelineLoader(
                entries = marxEntries + cpcEntries,
                skipped = mapOf("marx" to marxSkipped, "cpc" to cpcSkipped),
            )
        }

        /** 取根节点下指定键的记录数组；键缺失 / 非数组返空表。 */
        private fun parseRecordArray(root: Any?, key: String, onRecord: (Map<String, Any?>) -> Unit) {
            JsonMini.arr(JsonMini.obj(root)[key]).forEach { record ->
                JsonMini.obj(record).let(onRecord)
            }
        }

        /** 马克思记录 → 归一逐条；id / title 缺考返 null 计坏行。 */
        private fun Map<String, Any?>.toMarxEntry(): TimelineEntry? {
            val id = JsonMini.str(this["id"])
            val title = JsonMini.str(this["title"])
            if (id == null || title == null || title.isEmpty()) return null
            return TimelineEntry(
                id = id,
                topic = "marx",
                year = JsonMini.num(this["year"]).asYear(),
                month = JsonMini.num(this["month"]).asMonthDay(),
                day = null, // 马克思 schema v2 无日字段；留 null 不补
                title = title,
                detail = JsonMini.str(this["detail"]),
                kind = mapKind(JsonMini.str(this["kind"])),
                place = JsonMini.str(this["city"]),
                lon = JsonMini.num(this["lon"]),
                lat = JsonMini.num(this["lat"]),
                source = JsonMini.str(this["source"]),
                confidence = JsonMini.str(this["confidence"]),
            )
        }

        /** 党史记录 → 归一逐条；id / title 缺考返 null 计坏行。 */
        private fun Map<String, Any?>.toCpcEntry(): TimelineEntry? {
            val id = JsonMini.str(this["id"])
            val title = JsonMini.str(this["title"])
            if (id == null || title == null || title.isEmpty()) return null
            // 党史记录同时带 lng / lon 两键；优先 lon，缺考回落 lng，再缺考为 null。
            val lon = JsonMini.num(this["lon"]) ?: JsonMini.num(this["lng"])
            return TimelineEntry(
                id = id,
                topic = "cpc",
                year = JsonMini.num(this["year"]).asYear(),
                month = JsonMini.num(this["month"]).asMonthDay(),
                day = JsonMini.num(this["day"]).asMonthDay(),
                title = title,
                detail = JsonMini.str(this["detail"]) ?: JsonMini.str(this["summary"]),
                kind = TimelineKind.EVENT,
                place = JsonMini.str(this["place"]),
                lon = lon,
                lat = JsonMini.num(this["lat"]),
                source = JsonMini.str(this["source"]),
                confidence = JsonMini.str(this["confidence"]),
            )
        }

        /** 原始 kind 文案 → 归一枚举；未登记文案落 [TimelineKind.OTHER]，不在调用侧猜。 */
        internal fun mapKind(raw: String?): TimelineKind = when (raw) {
            "event" -> TimelineKind.EVENT
            "work" -> TimelineKind.WORK
            "章节" -> TimelineKind.CHAPTER
            "world" -> TimelineKind.WORLD
            else -> TimelineKind.OTHER
        }

        /** 年份收口：非数值返 null；年不做越界校验，越界展示归上层。 */
        private fun Double?.asYear(): Int? = this?.toInt()

        /** 月 / 日收口：非数值返 null；是否落在合法日历日归日期层复核。 */
        private fun Double?.asMonthDay(): Int? = this?.toInt()
    }
}
