package io.legado.app.ui.tool.cpc

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.core.timeline.topic.TimelineEntry
import io.legado.app.core.timeline.topic.TimelineEntryPoint

/**
 * D19 党史研究工具 · 主题数据快照（app 适配层）。
 *
 * 数据口径：资产 `assets/topics/cpc/`（events 大事年表 / base_areas 根据地 /
 * chishui_phases 四渡赤水 / long_march 长征节点与 17 段箭头）；时间轴条目与长征段归一
 * 复用 core 纯内核 [TimelineEntryPoint]，本层不另造平行模型。根据地与赤水阶段只承载
 * 展示所需字段；原文 / 出处 / 置信度逐字段回源资产，缺考留 null，不补写、不脑补。
 */

/**
 * 根据地展示条目。
 *
 * @param id 根据地锚点（回源 areas.id）
 * @param name 根据地中文名（回源 areas.name）
 * @param year 建立年份（回源 areas.year；缺考 null）
 * @param tier 层级序号（回源 areas.tier；缺考 null）
 * @param note 圈定口径说明（回源 areas.note；缺考 null）
 * @param source 出处锚点；缺考 null
 * @param confidence 置信度文案；缺考 null
 * @param type 范围类型文案；缺考 null
 */
data class CpcAreaView(
    val id: String,
    val name: String,
    val year: Int?,
    val tier: Int?,
    val note: String?,
    val source: String?,
    val confidence: String?,
    val type: String?,
)

/**
 * 赤水阶段参战部队槽位。
 *
 * @param id 部队锚点（回源 armies.id）
 * @param name 部队番号（回源 armies.name）
 * @param side 阵营口径（回源 armies.side；缺考 null）
 * @param objective 本阶段任务（回源 armies.objective；缺考 null）
 */
data class CpcArmySlot(
    val id: String,
    val name: String,
    val side: String?,
    val objective: String?,
)

/**
 * 赤水阶段展示条目。
 *
 * @param id 阶段锚点（按 phases 序生成 `chishui-N`）
 * @param name 阶段名（回源 phases.name）
 * @param dateRange 起讫日期串（回源 from/to 年月日；缺考 null）
 * @param crossings 渡口清单（回源 phases.crossings）
 * @param armies 参战部队序列（回源 phases.armies）
 * @param objective 阶段战役目标（回源 phases.objective；缺考 null）
 * @param intent 决策意图（回源 phases.intent；缺考 null）
 * @param result 阶段结果（回源 phases.result；缺考 null）
 * @param disclaimer 推演口径声明（回源 phases.disclaimer；缺考 null）
 */
data class CpcPhaseView(
    val id: String,
    val name: String,
    val dateRange: String?,
    val crossings: List<String>,
    val armies: List<CpcArmySlot>,
    val objective: String?,
    val intent: String?,
    val result: String?,
    val disclaimer: String?,
)

/**
 * 长征节点展示条目（快照平表；段内挂接见 [CpcMarchSegmentView]）。
 *
 * @param id 节点锚点（回源 nodes.id）
 * @param date 日期（回源 nodes.date；缺考 null）
 * @param place 地点（回源 nodes.place；缺考 null）
 * @param event 节点摘要（回源 nodes.event；缺考 null）
 * @param troopsText 兵力文案：明载回源原文；缺考（null / 空白）封闭兜底 [UNKNOWN_TROOPS_TEXT]，不估算
 * @param branch 部队口径（回源 nodes.branch；缺考 null）
 * @param source 出处锚点；缺考 null
 * @param confidence 置信度文案；缺考 null
 */
data class CpcMarchNodeView(
    val id: String,
    val date: String?,
    val place: String?,
    val event: String?,
    val troopsText: String,
    val branch: String?,
    val source: String?,
    val confidence: String?,
)

/**
 * 长征分段展示条目（回源 segments[] 箭头壳）。
 *
 * 数据备注：segments 与 nodes 为平行数组，资产未声明节点—segIndex 绑定；本层仅按端点
 * 地名锚点挂接起讫节点，不按时序推定段内归属；未挂接到段的节点全量保留在快照平表
 * [CpcTopicData.marchNodes]，不丢弃。段内时序切片待数据侧补 node→segIndex 关联字段后再接。
 *
 * @param id 段锚点（`long-march-${segIndex}`）
 * @param segIndex 段序（回源 segments.segIndex；缺考按数组序 1..N）
 * @param name 段名（回源 segments.name）
 * @param year 年份（回源 segments.year；缺考 null）
 * @param fromPlace 起点地名（回源 segments.fromPlace；缺考 null）
 * @param toPlace 终点地名（回源 segments.toPlace；缺考 null）
 * @param nodes 端点锚点命中的节点（起讫去重；可能为空，锚点地名未命中节点时）
 * @param source 出处锚点；缺考 null
 * @param confidence 置信度文案；缺考 null
 */
data class CpcMarchSegmentView(
    val id: String,
    val segIndex: Int,
    val name: String,
    val year: Int?,
    val fromPlace: String?,
    val toPlace: String?,
    val nodes: List<CpcMarchNodeView>,
    val source: String?,
    val confidence: String?,
) {
    /** 本段节点数；由挂接节点清单派生。 */
    val nodeCount: Int get() = nodes.size

    /** 本段节点摘要清单（剔除空白 event）；供时间轴卡片列示。 */
    val nodeSummaries: List<String>
        get() = nodes.mapNotNull { it.event?.takeIf { s -> s.isNotBlank() } }
}

/**
 * 主题数据快照：core 内核门面 + 根据地表 + 赤水阶段表 + 长征分段 / 节点平表。
 *
 * @param entryPoint core 归一后的时间轴 / 行迹门面；条目检索 / 段序列只读本件
 * @param areas 根据地展示条目
 * @param phases 赤水阶段展示条目
 * @param marchSegments 长征 17 段箭头展示条目
 * @param marchNodes 长征节点平表（全量节点，含未挂接到段者；兵力缺考走兜底文案）
 */
data class CpcTopicData(
    val entryPoint: TimelineEntryPoint,
    val areas: List<CpcAreaView>,
    val phases: List<CpcPhaseView>,
    val marchSegments: List<CpcMarchSegmentView>,
    val marchNodes: List<CpcMarchNodeView>,
) {
    /** 按 id 取年表条目；未命中返 null。 */
    fun eventById(id: String?): TimelineEntry? =
        entryPoint.window().all().firstOrNull { it.id == id }

    /** 按 id 取根据地；未命中返 null。 */
    fun areaById(id: String?): CpcAreaView? = areas.firstOrNull { it.id == id }

    /** 按 id 取赤水阶段；未命中返 null。 */
    fun phaseById(id: String?): CpcPhaseView? = phases.firstOrNull { it.id == id }

    /** 按 id 取长征分段；未命中返 null。 */
    fun segmentById(id: String?): CpcMarchSegmentView? =
        marchSegments.firstOrNull { it.id == id }

    companion object {
        /**
         * 从 assets 装配主题快照；任一资产缺失按空表降级，不抛异常穿透。
         * 只读四份资产：events.json / base_areas.json / chishui_phases.json /
         * long_march.json。
         */
        fun load(context: Context): CpcTopicData {
            val eventsText = readAsset(context, "topics/cpc/events.json")
            val areasText = readAsset(context, "topics/cpc/base_areas.json")
            val phasesText = readAsset(context, "topics/cpc/chishui_phases.json")
            val marchText = readAsset(context, "topics/cpc/long_march.json")
            val entryPoint = TimelineEntryPoint.fromTexts(
                marxTimeline = null,
                cpcEvents = eventsText,
                marxRoutes = null,
                marchNodes = marchText,
                personEvents = null,
            )
            val marchNodes = parseMarchNodes(marchText)
            val marchSegments = parseMarchSegments(marchText, marchNodes)
            return CpcTopicData(
                entryPoint = entryPoint,
                areas = parseAreas(areasText),
                phases = parsePhases(phasesText),
                marchSegments = marchSegments,
                marchNodes = marchNodes,
            )
        }

        /** 读资产文本；缺失 / 异常返 null，调用侧按空表降级。 */
        private fun readAsset(context: Context, relative: String): String? = runCatching {
            context.assets.open(relative).bufferedReader().use { it.readText() }
        }.getOrNull()
    }
}

// ─────────────────────────── 纯函数（JVM 单测直调） ───────────────────────────

/** 兵力缺考封闭兜底文案：troops 为 null / 空白时回填，禁止据此估算兵力数字。 */
internal const val UNKNOWN_TROOPS_TEXT = "兵力未知"

/** 段内节点清单为空时的封闭占位文案：端点锚点未命中不造假节点、不留空白态。 */
internal const val SEGMENT_NODES_PENDING = "该段节点待核"

/**
 * 节点展示名回落口径：优先地点，回落事件摘要，再回落节点 id；任一层空白都不补假名。
 * 纯函数：节点平表上直调，JVM 单测可断言。
 */
internal fun nodeDisplayName(node: CpcMarchNodeView): String =
    node.place?.takeIf { it.isNotBlank() }
        ?: node.event?.takeIf { it.isNotBlank() }
        ?: node.id

/** 解析根据地表；文本缺失 / 坏 JSON / 坏行跳过，不抛异常穿透（纯 JVM Gson，单测可用）。 */
internal fun parseAreas(text: String?): List<CpcAreaView> {
    if (text.isNullOrBlank()) return emptyList()
    val root = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyList()
    if (!root.isJsonObject) return emptyList()
    val arr = runCatching { root.asJsonObject.getAsJsonArray("areas") }.getOrNull()
        ?: return emptyList()
    val out = ArrayList<CpcAreaView>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i] ?: continue
        if (!el.isJsonObject) continue
        val obj = el.asJsonObject
        val id = obj.strOrNull("id") ?: continue
        out += CpcAreaView(
            id = id,
            name = obj.strOrNull("name") ?: id,
            year = obj.intOrNull("year"),
            tier = obj.intOrNull("tier"),
            note = obj.strOrNull("note"),
            source = obj.strOrNull("source"),
            confidence = obj.strOrNull("confidence"),
            type = obj.strOrNull("type"),
        )
    }
    return out
}

/** 解析赤水阶段表；文本缺失 / 坏 JSON / 坏行跳过，不抛异常穿透。 */
internal fun parsePhases(text: String?): List<CpcPhaseView> {
    if (text.isNullOrBlank()) return emptyList()
    val root = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyList()
    if (!root.isJsonObject) return emptyList()
    val arr = runCatching { root.asJsonObject.getAsJsonArray("phases") }.getOrNull()
        ?: return emptyList()
    val out = ArrayList<CpcPhaseView>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i] ?: continue
        if (!el.isJsonObject) continue
        val obj = el.asJsonObject
        val armies = obj.jsonObjectArray("armies").map { army ->
            CpcArmySlot(
                id = army.strOrNull("id").orEmpty(),
                name = army.strOrNull("name").orEmpty(),
                side = army.strOrNull("side"),
                objective = army.strOrNull("objective"),
            )
        }
        out += CpcPhaseView(
            id = "chishui-${i + 1}",
            name = obj.strOrNull("name") ?: "赤水阶段 ${i + 1}",
            dateRange = dateRangeOf(obj),
            crossings = obj.jsonStringList("crossings"),
            armies = armies,
            objective = obj.strOrNull("objective"),
            intent = obj.strOrNull("intent"),
            result = obj.strOrNull("result"),
            disclaimer = obj.strOrNull("disclaimer"),
        )
    }
    return out
}

/**
 * 解析长征节点平表；全量节点读入，缺考 troops 走 [UNKNOWN_TROOPS_TEXT] 兜底，
 * 不丢节点、不抛异常穿透。
 */
internal fun parseMarchNodes(text: String?): List<CpcMarchNodeView> {
    if (text.isNullOrBlank()) return emptyList()
    val root = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyList()
    if (!root.isJsonObject) return emptyList()
    val arr = runCatching { root.asJsonObject.getAsJsonArray("nodes") }.getOrNull()
        ?: return emptyList()
    val out = ArrayList<CpcMarchNodeView>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i] ?: continue
        if (!el.isJsonObject) continue
        val obj = el.asJsonObject
        val id = obj.strOrNull("id") ?: continue
        out += CpcMarchNodeView(
            id = id,
            date = obj.strOrNull("date"),
            place = obj.strOrNull("place"),
            event = obj.strOrNull("event"),
            troopsText = troopsTextOf(obj),
            branch = obj.strOrNull("branch"),
            source = obj.strOrNull("source"),
            confidence = obj.strOrNull("confidence"),
        )
    }
    return out
}

/**
 * 解析长征分段；端点地名锚点命中的节点挂到段上（起讫去重），未命中留空；
 * 未挂接节点仍由快照平表持有，文本缺失 / 坏 JSON / 坏行跳过不抛穿透。
 */
internal fun parseMarchSegments(
    text: String?,
    nodes: List<CpcMarchNodeView>,
): List<CpcMarchSegmentView> {
    if (text.isNullOrBlank()) return emptyList()
    val root = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyList()
    if (!root.isJsonObject) return emptyList()
    val arr = runCatching { root.asJsonObject.getAsJsonArray("segments") }.getOrNull()
        ?: return emptyList()
    val out = ArrayList<CpcMarchSegmentView>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i] ?: continue
        if (!el.isJsonObject) continue
        val obj = el.asJsonObject
        val fromPlace = obj.strOrNull("fromPlace")
        val toPlace = obj.strOrNull("toPlace")
        val attached = LinkedHashMap<String, CpcMarchNodeView>()
        nodes.firstOrNull { anchorMatches(it.place, fromPlace) }?.let { attached[it.id] = it }
        nodes.firstOrNull { anchorMatches(it.place, toPlace) }?.let { attached[it.id] = it }
        val segIndex = obj.intOrNull("segIndex") ?: (i + 1)
        out += CpcMarchSegmentView(
            id = "long-march-$segIndex",
            segIndex = segIndex,
            name = obj.strOrNull("name") ?: "长征段 $segIndex",
            year = obj.intOrNull("year"),
            fromPlace = fromPlace,
            toPlace = toPlace,
            nodes = attached.values.toList(),
            source = obj.strOrNull("source"),
            confidence = obj.strOrNull("confidence"),
        )
    }
    return out
}

/** 兵力文案：明载原始字符串；缺考（null / 空白 / 非 primitive）回落兜底文案。 */
private fun troopsTextOf(obj: JsonObject): String {
    val el = obj.get("troops") ?: return UNKNOWN_TROOPS_TEXT
    if (!el.isJsonPrimitive) return UNKNOWN_TROOPS_TEXT
    return el.asString.takeIf { it.isNotBlank() } ?: UNKNOWN_TROOPS_TEXT
}

/** 端点地名是否命中节点地名：括号 / 空白归一后双向包含匹配。 */
private fun anchorMatches(nodePlace: String?, endpoint: String?): Boolean {
    if (nodePlace == null || endpoint == null) return false
    val a = normalizePlace(nodePlace)
    val b = normalizePlace(endpoint)
    return a.isNotEmpty() && b.isNotEmpty() && (a.contains(b) || b.contains(a))
}

/** 地名归一：全角括号转半角，剔除空白，供锚点包含匹配。 */
private fun normalizePlace(s: String): String =
    s.replace("（", "(").replace("）", ")").replace(Regex("\\s+"), "")

/** 阶段起讫日期串：起日缺失返 null；起讫同日只落一个日期，否则 `起 – 止`。 */
internal fun dateRangeOf(obj: JsonObject): String? {
    val from = dateText(obj, "fromYear", "fromMonth", "fromDay") ?: return null
    val to = dateText(obj, "toYear", "toMonth", "toDay") ?: return from
    return if (from == to) from else "$from – $to"
}

/** 年月日三键拼 `YYYY-MM-DD`；年缺失返 null，月 / 日缺考不补零段。 */
private fun dateText(obj: JsonObject, yKey: String, mKey: String, dKey: String): String? {
    val year = obj.intOrNull(yKey) ?: return null
    val month = obj.intOrNull(mKey)
    val day = obj.intOrNull(dKey)
    return buildString {
        append(year)
        month?.let { append("-").append(it.toString().padStart(2, '0')) }
        day?.let { append("-").append(it.toString().padStart(2, '0')) }
    }
}

/** 取字符串原始字段；非 primitive / 空白 / 缺失回落 null。 */
private fun JsonObject.strOrNull(key: String): String? {
    val el = get(key) ?: return null
    if (!el.isJsonPrimitive) return null
    return el.asString.takeIf { it.isNotBlank() }
}

/** 取整型字段；非数字 / 0 / 缺失回落 null。 */
private fun JsonObject.intOrNull(key: String): Int? {
    val el = get(key) ?: return null
    if (!el.isJsonPrimitive) return null
    return el.asString.toIntOrNull()?.takeIf { it != 0 }
}

/** 数组字段 → 字符串清单；非数组 / 空白项剔除。 */
private fun JsonObject.jsonStringList(key: String): List<String> {
    val arr = runCatching { getAsJsonArray(key) }.getOrNull() ?: return emptyList()
    val out = ArrayList<String>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i]
        if (el != null && el.isJsonPrimitive) {
            el.asString.takeIf { it.isNotBlank() }?.let(out::add)
        }
    }
    return out
}

/** 数组字段 → 对象清单；非数组 / 非对象项剔除。 */
private fun JsonObject.jsonObjectArray(key: String): List<JsonObject> {
    val arr = runCatching { getAsJsonArray(key) }.getOrNull() ?: return emptyList()
    val out = ArrayList<JsonObject>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i]
        if (el != null && el.isJsonObject) out += el.asJsonObject
    }
    return out
}
