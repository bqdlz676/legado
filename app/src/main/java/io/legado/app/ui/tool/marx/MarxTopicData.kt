package io.legado.app.ui.tool.marx

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.core.timeline.topic.TimelineEntryPoint

/**
 * D18 马克思研究工具 · 主题数据快照（app 适配层）。
 *
 * 数据口径：资产 `assets/topics/marx/` schema v2（timeline 扁平记录 / concepts / routes 段线）；
 * 时间轴条目与行迹段归一复用 core 纯内核 [TimelineEntryPoint]，本层不另造平行模型。
 * 概念视图只承载展示所需字段；原文 / 出处 / 许可逐字段回源资产，缺考留 null，不补写、不脑补。
 * 章节目录取自 timeline.json 中 `kind = 章节` 的选读件记录；缺地点条目不丢、不补假地名，
 * 回落封闭兜底文案 [PLACE_UNKNOWN]。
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
 * 章节目录展示条目（timeline.json 中 `kind = 章节` 的选读件章节）。
 *
 * @param id 章节锚点（回源 entries.id）
 * @param ordinal 源序序号（1 起，按资产源序稳定排列，不按年 / 卷次重排）
 * @param title 章节名（回源 entries.title）
 * @param work 所属部分 / 卷次（回源 entries.work；缺考 null）
 * @param year 公历年（回源 entries.year；缺考 null）
 * @param place 地点原文（回源 entries.city）；缺考回落 [PLACE_UNKNOWN]，不补假地名
 */
data class MarxChapterView(
    val id: String,
    val ordinal: Int,
    val title: String,
    val work: String?,
    val year: Int?,
    val place: String,
)

/**
 * 卷分组展示条目：同一 work 卷名下的选读章节（资产源序稳定，不按年 / 卷次重排）。
 *
 * 口径备注：schema v2 章记录未挂子条目数组；卷内章节即该著作的选读条目，
 * 卷头「章数」与章节目录半屏「条目数」均由本清单派生，不另造条目表。
 *
 * @param work 原始卷名（回源 entries.work；缺考 null）
 * @param workLabel 可展示卷名：work 空白时回落 [WORK_UNKNOWN]，不补假卷名
 * @param chapters 同卷章节序列（保持资产源序）
 */
data class MarxChapterGroup(
    val work: String?,
    val workLabel: String,
    val chapters: List<MarxChapterView>,
) {
    /** 卷内章数（＝卷内选读条目数）；由章节清单派生。 */
    val chapterCount: Int get() = chapters.size
}

/**
 * 主题数据快照：core 内核门面 + 概念视图表 + 人物生卒表 + 章节目录表。
 *
 * @param entryPoint core 归一后的时间轴 / 行迹门面；条目检索 / 段序列只读本件
 * @param concepts 概念地图展示条目
 * @param persons 人物生卒区间表（marx / engels）
 * @param chapters 章节目录展示条目（源序稳定；缺地点走兜底文案）
 */
data class MarxTopicData(
    val entryPoint: TimelineEntryPoint,
    val concepts: List<MarxConceptView>,
    val persons: Map<String, PersonSpan>,
    val chapters: List<MarxChapterView>,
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
                chapters = parseChapters(timelineText),
            )
        }

        /** 读资产文本；缺失 / 异常返 null，调用侧按空表降级。 */
        private fun readAsset(context: Context, relative: String): String? = runCatching {
            context.assets.open(relative).bufferedReader().use { it.readText() }
        }.getOrNull()
    }
}

// ─────────────────────────── 纯函数（JVM 单测直调） ───────────────────────────

/** 地点缺考封闭兜底文案：city 空白时落此串，不补假地名、不编造出处。 */
const val PLACE_UNKNOWN = "地点未载"

/** 卷次缺考封闭兜底文案：work 为 null / 空白时回填，不补假卷名。 */
internal const val WORK_UNKNOWN = "卷次未载"

/** 章节目录半屏：卷内条目清单为空时的封闭占位文案，不造假条目、不留空白态。 */
internal const val CHAPTER_ENTRIES_PENDING = "本章条目待核"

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

/** 解析概念表；文本缺失 / 坏 JSON / 坏行跳过，不抛异常穿透（纯 JVM Gson，单测可用）。 */
internal fun parseConcepts(text: String?): List<MarxConceptView> {
    if (text.isNullOrBlank()) return emptyList()
    val root = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyList()
    if (!root.isJsonObject) return emptyList()
    val arr = runCatching { root.asJsonObject.getAsJsonArray("concepts") }.getOrNull()
        ?: return emptyList()
    val out = ArrayList<MarxConceptView>(arr.size())
    for (i in 0 until arr.size()) {
        val el = arr[i] ?: continue
        if (!el.isJsonObject) continue
        val obj = el.asJsonObject
        val id = obj.strOrNull("id") ?: continue
        out += MarxConceptView(
            id = id,
            label = obj.strOrNull("label") ?: id,
            work = obj.strOrNull("work") ?: obj.strOrNull("first_work"),
            firstYear = obj.intOrNull("firstYear") ?: obj.intOrNull("first_year"),
            quote = obj.strOrNull("quote") ?: obj.strOrNull("excerpt"),
            prev = obj.jsonStringList("prev"),
            next = obj.jsonStringList("next"),
            source = obj.strOrNull("source"),
            license = obj.strOrNull("license"),
            confidence = obj.strOrNull("confidence"),
        )
    }
    return out
}

/**
 * 解析章节目录表；文本缺失 / 坏 JSON / 坏行跳过，不抛异常穿透（纯 JVM Gson，单测可用）。
 * 仅收 `kind = 章节` 的记录；序号按资产源序 1 起递增，不重排。缺 city 的记录保留，
 * 地点回落 [PLACE_UNKNOWN]，不做假补。
 */
internal fun parseChapters(text: String?): List<MarxChapterView> {
    if (text.isNullOrBlank()) return emptyList()
    val root = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyList()
    if (!root.isJsonObject) return emptyList()
    val arr = runCatching { root.asJsonObject.getAsJsonArray("entries") }.getOrNull()
        ?: return emptyList()
    val out = ArrayList<MarxChapterView>()
    for (i in 0 until arr.size()) {
        val el = arr[i] ?: continue
        if (!el.isJsonObject) continue
        val obj = el.asJsonObject
        if (obj.strOrNull("kind") != "章节") continue
        val id = obj.strOrNull("id") ?: continue
        val title = obj.strOrNull("title") ?: continue
        out += MarxChapterView(
            id = id,
            ordinal = out.size + 1,
            title = title,
            work = obj.strOrNull("work"),
            year = obj.intOrNull("year"),
            place = obj.strOrNull("city") ?: PLACE_UNKNOWN,
        )
    }
    return out
}

/**
 * 按 work 卷名对章节目录分组：保持章节资产源序；null / 空白 work 归入同一兜底卷
 * ([WORK_UNKNOWN])，不按卷次重排、不丢章节。空表返空表，不造空卷头。
 */
internal fun groupChaptersByWork(chapters: List<MarxChapterView>): List<MarxChapterGroup> {
    if (chapters.isEmpty()) return emptyList()
    val buckets = LinkedHashMap<String, MutableList<MarxChapterView>>()
    val fallback = ArrayList<MarxChapterView>()
    chapters.forEach { chapter ->
        val work = chapter.work?.takeIf { it.isNotBlank() }
        if (work == null) fallback += chapter else buckets.getOrPut(work) { ArrayList() } += chapter
    }
    val out = ArrayList<MarxChapterGroup>(buckets.size + if (fallback.isEmpty()) 0 else 1)
    buckets.forEach { (work, list) ->
        out += MarxChapterGroup(work = work, workLabel = work, chapters = list)
    }
    if (fallback.isNotEmpty()) {
        out += MarxChapterGroup(work = null, workLabel = WORK_UNKNOWN, chapters = fallback)
    }
    return out
}

/** 取章节所属卷分组；按章节 id 命中，未命中返 null（调用侧按空表降级占位）。 */
internal fun groupOfChapter(
    chapter: MarxChapterView,
    groups: List<MarxChapterGroup>,
): MarxChapterGroup? = groups.firstOrNull { group -> group.chapters.any { it.id == chapter.id } }

/** 解析生卒区间表；缺考 / 0 落 null，坏 JSON 返空 map。 */
internal fun parsePersons(text: String?): Map<String, PersonSpan> {
    if (text.isNullOrBlank()) return emptyMap()
    val root = runCatching { JsonParser.parseString(text) }.getOrNull() ?: return emptyMap()
    if (!root.isJsonObject) return emptyMap()
    val persons = runCatching { root.asJsonObject.getAsJsonObject("persons") }.getOrNull()
        ?: return emptyMap()
    val out = LinkedHashMap<String, PersonSpan>()
    persons.entrySet().forEach { entry ->
        val p = entry.value.takeIf { it != null && it.isJsonObject }?.asJsonObject
        out[entry.key] = PersonSpan(
            birthYear = p?.intOrNull("birthYear"),
            deathYear = p?.intOrNull("deathYear"),
        )
    }
    return out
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
