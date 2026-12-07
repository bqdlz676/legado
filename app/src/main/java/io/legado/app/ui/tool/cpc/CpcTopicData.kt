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
 * chishui_phases 四渡赤水 / long_march 长征节点）；时间轴条目与长征段归一复用 core
 * 纯内核 [TimelineEntryPoint]，本层不另造平行模型。根据地与赤水阶段只承载展示所需字段；
 * 原文 / 出处 / 置信度逐字段回源资产，缺考留 null，不补写、不脑补。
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
 * 主题数据快照：core 内核门面 + 根据地表 + 赤水阶段表。
 *
 * @param entryPoint core 归一后的时间轴 / 行迹门面；条目检索 / 段序列只读本件
 * @param areas 根据地展示条目
 * @param phases 赤水阶段展示条目
 */
data class CpcTopicData(
    val entryPoint: TimelineEntryPoint,
    val areas: List<CpcAreaView>,
    val phases: List<CpcPhaseView>,
) {
    /** 按 id 取年表条目；未命中返 null。 */
    fun eventById(id: String?): TimelineEntry? =
        entryPoint.window().all().firstOrNull { it.id == id }

    /** 按 id 取根据地；未命中返 null。 */
    fun areaById(id: String?): CpcAreaView? = areas.firstOrNull { it.id == id }

    /** 按 id 取赤水阶段；未命中返 null。 */
    fun phaseById(id: String?): CpcPhaseView? = phases.firstOrNull { it.id == id }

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
            return CpcTopicData(
                entryPoint = entryPoint,
                areas = parseAreas(areasText),
                phases = parsePhases(phasesText),
            )
        }

        /** 读资产文本；缺失 / 异常返 null，调用侧按空表降级。 */
        private fun readAsset(context: Context, relative: String): String? = runCatching {
            context.assets.open(relative).bufferedReader().use { it.readText() }
        }.getOrNull()
    }
}

// ─────────────────────────── 纯函数（JVM 单测直调） ───────────────────────────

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
