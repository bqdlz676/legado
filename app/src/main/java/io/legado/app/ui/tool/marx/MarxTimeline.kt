package io.legado.app.ui.tool.marx

/**
 * D18 · 生平时间轴 + 著作年表（清单 D18 ①：底部金线 1818—1883 篆章节点；
 * 本年内容 = 当年年龄 + 事件 + 同期世界史；点著作半屏 Sheet；右上角「恩」切恩格斯轴）。
 *
 * 本件只做装载 / 分流 / 分组纯逻辑：时间轴组件复用既有 Timeline（路线 §5.2），
 * 不在模块内另造竖线 / 节点渲染。
 *
 * 年份口径待裁登记：清单①记 1818—1883，清单③与原文记 1818—1895；本层不写死
 * 展示跨度，仅用历史年份窗口 [YEAR_FLOOR, YEAR_CEIL] 挡脏数据，两端文案由视图层按裁决落。
 */
object MarxTimeline {

    /** 历史年份合理窗口：超出即视为脏数据挡下，不交给渲染层。 */
    const val YEAR_FLOOR = 1700
    const val YEAR_CEIL = 1900

    /** 一份装载结果：事件流、著作流、被合规 / 合法性闸门挡下的条目计数。 */
    data class Bundle(
        val events: List<MarxEvent>,
        val works: List<MarxWork>,
        val rejected: Int,
    )

    /** 从 assets 条目表（已解析为 Map）批量装载；缺来源 / 缺年份 / 越界年份一律挡下计数。 */
    fun parseEntries(rawEntries: List<Any?>): Bundle {
        val events = mutableListOf<MarxEvent>()
        val works = mutableListOf<MarxWork>()
        var rejected = 0
        rawEntries.forEach { rawEntry ->
            val entry = rawEntry as? Map<String, Any?> ?: run { rejected++; return@forEach }
            val year = MarxMaps.int(entry, "year")
            if (year == null || year !in YEAR_FLOOR..YEAR_CEIL) { rejected++; return@forEach }

            MarxMaps.list(entry, "events").forEach { raw ->
                val ev = MarxEvent.fromMap(entry, raw as? Map<String, Any?> ?: return@forEach)
                if (ev != null) events.add(ev) else rejected++
            }
            MarxMaps.list(entry, "works").forEach { raw ->
                val w = MarxWork.fromMap(entry, raw as? Map<String, Any?> ?: return@forEach)
                if (w != null) works.add(w) else rejected++
            }
        }
        return Bundle(events, works, rejected)
    }

    /** 右上角「恩」切换：按人物分流时间轴；不传则保留双人物全量。 */
    fun eventsByPerson(events: List<MarxEvent>, person: MarxPerson): List<MarxEvent> =
        events.filter { it.person == person }

    fun worksByPerson(works: List<MarxWork>, person: MarxPerson): List<MarxWork> =
        works.filter { it.person == person }

    /** 时间轴上出现过的年份并集，升序；底部金线篆章节点与选中年都取这份清单。 */
    fun yearsOf(events: List<MarxEvent>, works: List<MarxWork>): List<Int> =
        (events.map { it.year } + works.map { it.year }).distinct().sorted()

    /** 按年份升序分组：视图层左右滑切年时取对应年份的本年内容。 */
    fun groupEventsByYear(events: List<MarxEvent>): Map<Int, List<MarxEvent>> =
        events.groupBy { it.year }.toSortedMap()

    fun groupWorksByYear(works: List<MarxWork>): Map<Int, List<MarxWork>> =
        works.groupBy { it.year }.toSortedMap()
}
