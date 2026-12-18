package io.legado.app.ui.map.sandbox

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.InputStream

/**
 * 地点几何（可选）：只服务水体 / 林地这类「有形状但不是体块」的实体。
 *
 * 为什么单独成类型而不是塞 tags：tags 是字符串数组，把坐标拼成 "12.3,45.6" 会变成不可校验的
 * 字符串数学，读取器也无法保证数值合法。kind 只允许 polygon / polyline，其余按 null 处理。
 */
data class LiteratureGeometry(
    val kind: String,
    val points: List<Pair<Double, Double>>,
) {
    companion object {
        const val KIND_POLYGON: String = "polygon"
        const val KIND_POLYLINE: String = "polyline"
        val ALLOWED: Set<String> = setOf(KIND_POLYGON, KIND_POLYLINE)
    }
}

/**
 * 单处地点（纯 JVM）。
 *
 * 坐标为**局部平面**（x/y，非经纬度）：名著场景是虚构空间，若硬塞真实经纬度会把
 * 「大观园」钉到真实省份上（B 候选 29/46 行已指出该语义误导），故本模型不出现 lat/lng 字段。
 * elevation 是基准抬升（世界单位），用于让山门/台基比平地略高，不替代 heightAt 采样。
 */
data class LiteraturePlace(
    val id: String,
    val name: String,
    val type: String,
    val x: Double,
    val y: Double,
    val elevation: Double,
    val parentId: String?,
    val patchRef: String?,
    val sourceChapter: Int?,
    val sourceQuote: String?,
    val tags: List<String>,
    val geometry: LiteratureGeometry? = null,
)

/** 单个人物。role 取 protagonist / supporting / other，决定标签密度降级时的隐藏次序。 */
data class LiteraturePerson(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val role: String,
    val homePlaceId: String?,
    val disambiguationKey: String?,
    val sourceChapter: Int?,
    val sourceQuote: String?,
    val tags: List<String>,
)

/** 单个事件。year 允许为 null（原著多无纪年），yearNote 用回目文字兜底。 */
data class LiteratureEvent(
    val id: String,
    val name: String,
    val year: Int?,
    val yearNote: String?,
    val placeIds: List<String>,
    val personIds: List<String>,
    val order: Int,
    val sourceChapter: Int?,
    val sourceQuote: String?,
)

/** 一次装载的体检报告：丢弃/悬空/未知类别的计数要做进界面与自检表，不能静默吞数据。 */
data class LiteratureLoadReport(
    val bookKey: String,
    val placeCount: Int,
    val personCount: Int,
    val eventCount: Int,
    val dropped: Int,
    val danglingRefs: Int,
    val unknownTypes: Int,
    val synthetic: Boolean,
)

/** 一部书的沙盘场景。report 挂在场景上，便于「数据不完整」提示取数。 */
data class LiteratureScene(
    val bookKey: String,
    val bookTitle: String,
    val places: List<LiteraturePlace>,
    val persons: List<LiteraturePerson>,
    val events: List<LiteratureEvent>,
    val report: LiteratureLoadReport,
) {
    /** 场景是否可用：一条地点都没有就交给调用方走空态（不抛、不空白）。 */
    val usable: Boolean get() = places.isNotEmpty()
}

/**
 * 名著沙盘骨架读取器（纯 JVM，gson 解析，零 Android 依赖）。
 *
 * 为什么独立于既有 SeedSandbox：SeedSandbox 是春秋样板的**硬编码兜底**，名著是**数据驱动的
 * 多场景**；两者职责不同，但输出同一套渲染入口（places/persons/events → SandboxScene）。
 *
 * 兜底约定（写死，勿改）：
 * 1. 顶层缺 schemaVersion/bookKey/places → 返回 null，调用方回落 SeedSandbox；
 * 2. 单条缺必填 → 丢弃该条并计入 report.dropped，其余照常加载；
 * 3. 引用悬空（parentId/homePlaceId/placeIds/personIds 指向不存在 id）→ 保留条目、置空引用、计 danglingRefs；
 * 4. type 不在白名单 → 落 "other" 并计 unknownTypes（tag 契约仍可显示，不丢点）；
 * 5. 空文件 / 解析异常 → 返回 null（同 1），绝不抛给 UI。
 */
object SandboxSkeleton {

    /** schema 版本：与本包 assets 内四份 JSON 对齐；版本不符走 null 回落，避免旧格式半解析。 */
    const val SCHEMA_VERSION: Int = 1

    /**
     * 类型白名单：既有八类古建 + v2 新增 garden（园林）/ water（水体）+ other（未分类兜底）。
     * 为什么不在白名单就丢弃：名著里「山冈/市镇/关隘」等无法归入古建八类，丢点会留空白景；
     * 落 other 至少保住地理定位，图标走缺口补画位。
     */
    private val TYPE_WHITELIST = setOf(
        "temple", "daoist", "tower", "palace", "pavilion",
        "bridge", "tomb", "academy", "garden", "water", "other",
    )

    private val ROLES = setOf("protagonist", "supporting", "other")

    /** 从输入流装载；bookKey 用于校验文件身份，bookKey 不符按顶层不可用处理。 */
    fun load(stream: InputStream, bookKey: String): LiteratureScene? =
        runCatching { stream.use { load(it.readBytes().toString(Charsets.UTF_8), bookKey) } }
            .getOrElse { null }

    /** 从文本装载（单测与本地脚本入口）。任何异常 → null，不抛。 */
    fun load(json: String, bookKey: String): LiteratureScene? {
        return runCatching { parse(json, bookKey) }.getOrElse { null }
    }

    private fun parse(json: String, bookKey: String): LiteratureScene? {
        val root = JsonParser.parseString(json)
        if (!root.isJsonObject) return null
        val obj = root.asJsonObject

        if (optInt(obj, "schemaVersion") != SCHEMA_VERSION) return null
        val key = optString(obj, "bookKey") ?: return null
        if (key != bookKey) return null
        if (!obj.has("places") || !obj.get("places").isJsonArray) return null

        val title = optString(obj, "bookTitle") ?: bookKey
        // identity 缺失不该让整份作废：synthetic 只影响界面是否标「示意」，默认按示意处理
        val synthetic = runCatching { obj.getAsJsonObject("identity") }
            .getOrNull()?.let { optBool(it, "synthetic") } ?: true

        var dropped = 0
        var dangling = 0
        var unknown = 0

        // ── 地点 ──
        val places = ArrayList<LiteraturePlace>()
        for (el in safeArray(obj, "places")) {
            if (!el.isJsonObject) { dropped++; continue }
            val p = el.asJsonObject
            val id = optString(p, "id")
            val name = optString(p, "name")
            if (id.isNullOrBlank() || name.isNullOrBlank()) { dropped++; continue }
            val rawType = optString(p, "type") ?: "other"
            val type = if (rawType in TYPE_WHITELIST) rawType else { unknown++; "other" }
            places += LiteraturePlace(
                id = id,
                name = name,
                type = type,
                x = optDouble(p, "x") ?: 0.0,
                y = optDouble(p, "y") ?: 0.0,
                elevation = optDouble(p, "elevation") ?: 0.0,
                parentId = optString(p, "parentId"),
                patchRef = optString(p, "patchRef"),
                sourceChapter = optInt(p, "sourceChapter"),
                sourceQuote = optString(p, "sourceQuote"),
                tags = optStringList(p, "tags"),
                geometry = optGeometry(p, "geometry"),
            )
        }
        val placeIds = places.mapTo(HashSet()) { it.id }

        // 引用悬空纠正：父地点不存在时置 null，保留本点（否则整枝丢失）
        val fixedPlaces = places.map {
            if (it.parentId != null && it.parentId !in placeIds) {
                dangling++; it.copy(parentId = null)
            } else it
        }

        // ── 人物 ──
        val persons = ArrayList<LiteraturePerson>()
        for (el in safeArray(obj, "persons")) {
            if (!el.isJsonObject) { dropped++; continue }
            val p = el.asJsonObject
            val id = optString(p, "id")
            val name = optString(p, "name")
            if (id.isNullOrBlank() || name.isNullOrBlank()) { dropped++; continue }
            val rawRole = optString(p, "role") ?: "other"
            val home = optString(p, "homePlaceId")
            var homeFixed = home
            if (home != null && home !in placeIds) { dangling++; homeFixed = null }
            persons += LiteraturePerson(
                id = id,
                name = name,
                aliases = optStringList(p, "aliases"),
                role = if (rawRole in ROLES) rawRole else "other",
                homePlaceId = homeFixed,
                disambiguationKey = optString(p, "disambiguationKey"),
                sourceChapter = optInt(p, "sourceChapter"),
                sourceQuote = optString(p, "sourceQuote"),
                tags = optStringList(p, "tags"),
            )
        }
        val personIds = persons.mapTo(HashSet()) { it.id }

        // ── 事件 ──
        val events = ArrayList<LiteratureEvent>()
        for (el in safeArray(obj, "events")) {
            if (!el.isJsonObject) { dropped++; continue }
            val e = el.asJsonObject
            val id = optString(e, "id")
            val name = optString(e, "name")
            if (id.isNullOrBlank() || name.isNullOrBlank()) { dropped++; continue }
            val pids = optStringList(e, "placeIds").filter {
                if (it in placeIds) true else { dangling++; false }
            }
            val perids = optStringList(e, "personIds").filter {
                if (it in personIds) true else { dangling++; false }
            }
            events += LiteratureEvent(
                id = id,
                name = name,
                year = optInt(e, "year"),
                yearNote = optString(e, "yearNote"),
                placeIds = pids,
                personIds = perids,
                order = optInt(e, "order") ?: 0,
                sourceChapter = optInt(e, "sourceChapter"),
                sourceQuote = optString(e, "sourceQuote"),
            )
        }

        val report = LiteratureLoadReport(
            bookKey = key,
            placeCount = fixedPlaces.size,
            personCount = persons.size,
            eventCount = events.size,
            dropped = dropped,
            danglingRefs = dangling,
            unknownTypes = unknown,
            synthetic = synthetic,
        )
        return LiteratureScene(
            bookKey = key,
            bookTitle = title,
            places = fixedPlaces,
            persons = persons,
            events = events,
            report = report,
        )
    }

    // ── gson 取值小工具：gson 的 get() 遇到 null 会抛，统一走 opt* 静默兜底 ──

    /**
     * 安全取数组：整表缺失（NULL / 非数组）时返回空数组而不是抛异常。
     * 为什么：单表缺失属于「这部书没录这部分」，应加载其余部分并计入 0，不该让整份作废回到 SeedSandbox。
     */
    private fun safeArray(o: JsonObject, k: String): JsonArray =
        runCatching {
            val e = o.get(k)
            if (e == null || e.isJsonNull || !e.isJsonArray) JsonArray() else e.asJsonArray
        }.getOrElse { JsonArray() }

    private fun optString(o: JsonObject, k: String): String? =
        runCatching { if (o.get(k).isJsonNull) null else o.get(k).asString }.getOrNull()

    private fun optInt(o: JsonObject, k: String): Int? =
        runCatching { if (o.get(k).isJsonNull) null else o.get(k).asInt }.getOrNull()

    private fun optDouble(o: JsonObject, k: String): Double? =
        runCatching { if (o.get(k).isJsonNull) null else o.get(k).asDouble }.getOrNull()

    private fun optBool(o: JsonObject, k: String): Boolean? =
        runCatching { if (o.get(k).isJsonNull) null else o.get(k).asBoolean }.getOrNull()

    /** 几何取值：kind 不在白名单或点数不足 2 时整体按 null（不画半个水体）。 */
    private fun optGeometry(o: JsonObject, k: String): LiteratureGeometry? =
        runCatching {
            val el = o.get(k)
            if (el == null || el.isJsonNull || !el.isJsonObject) {
                null
            } else {
                val g = el.asJsonObject
                val kind = optString(g, "kind")
                val arr = g.get("pts")
                if (kind == null || kind !in LiteratureGeometry.ALLOWED ||
                    arr == null || !arr.isJsonArray
                ) {
                    null
                } else {
                    val pts = arr.asJsonArray.mapNotNull { pair ->
                        if (!pair.isJsonArray || pair.asJsonArray.size() < 2) {
                            null
                        } else {
                            runCatching {
                                val a = pair.asJsonArray
                                a.get(0).asDouble to a.get(1).asDouble
                            }.getOrNull()
                        }
                    }
                    if (pts.size < 2) null else LiteratureGeometry(kind, pts)
                }
            }
        }.getOrNull()

    private fun optStringList(o: JsonObject, k: String): List<String> =
        runCatching {
            val el = o.get(k)
            if (el == null || el.isJsonNull || !el.isJsonArray) emptyList()
            else el.asJsonArray.mapNotNull { if (it.isJsonNull) null else it.asString }
        }.getOrElse { emptyList() }
}
