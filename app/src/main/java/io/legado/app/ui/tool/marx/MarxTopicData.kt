package io.legado.app.ui.tool.marx

import android.content.Context
import io.legado.app.core.timeline.topic.TimelineEntryPoint
import org.json.JSONArray
import org.json.JSONObject

/**
 * D18 马克思研究工具 · 主题数据快照（app 适配层）。
 *
 * 数据口径：资产 `assets/topics/marx/` schema v2（timeline 扁平记录 / concepts / routes 段线）；
 * 时间轴条目与行迹段归一复用 core 纯内核 [TimelineEntryPoint]，本层不另造平行模型。
 * 概念视图只承载展示所需字段；原文 / 出处 / 许可逐字段回源资产，缺考留 null，不补写、不脑补。
 */

/** 人物生卒区间；出生 / 终年缺考为 null。 */
data class PersonSpan(val birthYear: Int?, val deathYear: Int?)

/**
 * 概念地图展示条目。
 *
 * @param id 概念锚点（回源 concepts.id；链关系 prev/next 同口径）
 * @param label 概念中文名（回源 concepts.label）
 * @param work 首提出处著作名（回源 concepts.work / first_work）
 * @param firstYear 首提年份（回源 concepts.firstYear / first_year）
 * @param quote 原著 / 译本篇摘录（回源 concepts.quote 或 excerpt；缺考 null）
 * @param prev 前驱概念 id 链
 * @param next 后继概念 id 链
 * @param source 出处锚点；缺考 null
 * @param license 许可类型口径；缺考 null
 * @param confidence 置信度文案；缺考 null
 */
data class MarxConceptView(
    val id: String,
    val label: String,
    val work: String?,
    val firstYear: Int?,
    val quote: String?,
    val prev: List<String>,
    val next: List<String>,
    val source: String?,
    val license: String?,
    val confidence: String?,
)

/**
 * 主题数据快照：core 内核门面 + 概念视图表 + 人物生卒表。
 *
 * @param entryPoint core 归一后的时间轴 / 行迹门面；条目检索 / 段序列只读本件
 * @param concepts 概念地图展示条目
 * @param persons 人物生卒区间表（marx / engels）
 */
data class MarxTopicData(
    val entryPoint: TimelineEntryPoint,
    val concepts: List<MarxConceptView>,
    val persons: Map<String, PersonSpan>,
) {
    /** 按 id 取概念；未命中返 null。 */
    fun conceptById(id: String?): MarxConceptView? = concepts.firstOrNull { it.id == id }

    companion object {
        /**
         * 从 assets 装配主题快照；任一资产缺失按空表降级，不抛异常穿透。
         * 只读三份 schema v2 JSON：timeline.json / concepts.json / routes.json。
         */
        fun load(context: Context): MarxTopicData {
            val timelineText = readAsset(context, "topics/marx/timeline.json")
            val conceptsText = readAsset(context, "topics/marx/concepts.json")
            val routesText = readAsset(context, "topics/marx/routes.json")
            val entryPoint = TimelineEntryPoint.fromTexts(
                marxTimeline = timelineText,
                cpcEvents = null,
                marxRoutes = routesText,
                marchNodes = null,
                personEvents = null,
            )
            return MarxTopicData(
                entryPoint = entryPoint,
                concepts = parseConcepts(conceptsText),
                persons = parsePersons(timelineText),
            )
        }

        /** 读资产文本；缺失 / 异常返 null，调用侧按空表降级。 */
        private fun readAsset(context: Context, relative: String): String? = runCatching {
            context.assets.open(relative).bufferedReader().use { it.readText() }
        }.getOrNull()
    }
}

// ─────────────────────────── 纯函数（JVM 单测直调） ───────────────────────────

/**
 * 条目 id 前缀归人物：`marx-` → marx；`engels-` → engels；`world-` → world（同期世界史）。
 * core 归一模型不保留 person 槽位，按 id 前缀回推是 schema v2 冻结口径
 * （条目 id 形如 `marx-1818-ev0` / `engels-1820-ev0` / `world-1818-…`）。
 */
fun personOfEntryId(id: String): String = when {
    id.startsWith("engels-") -> "engels"
    id.startsWith("world-") -> "world"
    else -> "marx"
}

/** 当年年龄 = 公历年 - 生年；任一端缺考返 null，不补零岁。 */
fun ageOf(year: Int?, birthYear: Int?): Int? =
    if (year != null && birthYear != null) year - birthYear else null

/** 概念 id → 中文标签；索引未命中回退原 id，不补编概念名。 */
fun labelOf(conceptId: String, concepts: List<MarxConceptView>): String =
    concepts.firstOrNull { it.id == conceptId }?.label ?: conceptId

/** 解析概念表；文本缺失 / 坏行跳过，不抛异常。 */
internal fun parseConcepts(text: String?): List<MarxConceptView> {
    if (text.isNullOrBlank()) return emptyList()
    val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyList()
    val arr = root.optJSONArray("concepts") ?: return emptyList()
    val out = ArrayList<MarxConceptView>(arr.length())
    for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id").ifBlank { continue }
        out += MarxConceptView(
            id = id,
            label = obj.optString("label").ifBlank { id },
            work = obj.optString("work").ifBlank { obj.optString("first_work").ifBlank { null } },
            firstYear = obj.optInt("firstYear").takeIf { it != 0 }
                ?: obj.optInt("first_year").takeIf { it != 0 },
            quote = obj.optString("quote").ifBlank { obj.optString("excerpt").ifBlank { null } },
            prev = obj.optJSONArray("prev").toStringList(),
            next = obj.optJSONArray("next").toStringList(),
            source = obj.optString("source").ifBlank { null },
            license = obj.optString("license").ifBlank { null },
            confidence = obj.optString("confidence").ifBlank { null },
        )
    }
    return out
}

/** 解析生卒区间表；缺考字段落 null。 */
internal fun parsePersons(text: String?): Map<String, PersonSpan> {
    if (text.isNullOrBlank()) return emptyMap()
    val root = runCatching { JSONObject(text) }.getOrNull() ?: return emptyMap()
    val persons = root.optJSONObject("persons") ?: return emptyMap()
    val out = LinkedHashMap<String, PersonSpan>()
    persons.keys().forEach { key ->
        val p = persons.optJSONObject(key)
        out[key] = PersonSpan(
            birthYear = p?.optInt("birthYear")?.takeIf { it != 0 },
            deathYear = p?.optInt("deathYear")?.takeIf { it != 0 },
        )
    }
    return out
}

/** JSON 数组 → 字符串清单；空白项剔除。 */
private fun JSONArray?.toStringList(): List<String> {
    this ?: return emptyList()
    val out = ArrayList<String>(length())
    for (i in 0 until length()) {
        optString(i).takeIf { it.isNotBlank() }?.let(out::add)
    }
    return out
}
