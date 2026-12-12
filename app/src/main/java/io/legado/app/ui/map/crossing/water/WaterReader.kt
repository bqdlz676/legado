package io.legado.app.ui.map.crossing.water

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.help.data.DataAssets

/**
 * 水系资产读取器（纯 JVM，Gson；不引 Compose / Android 视图）。
 *
 * 读取入口全走 [DataAssets.readText]（数据包优先、内置回落、缺件返 null）；任一环节异常归一为
 * 降级口径——缺片图层留空并记进 [WaterSnapshot.missing]，单条要素非法跳过并记 warning，不崩、
 * 不造半残几何、不补 0,0 默认点。
 *
 * 几何口径：JSON 坐标序逐字沿用资产原文 [经度, 纬度]（WGS-84）；纬度钳 [-90,90]、经度钳
 * (-180,180]，非有限 / 越界点整条丢弃。湖多边形外环在前、孔洞环在后，MultiPolygon 展开多外环。
 */
internal object WaterReader {

    // ─────────────────────────── 资产路径 ───────────────────────────

    private const val RIVERS_JS: String = "map/rivers.js"
    private const val RIVERS_Z36: String = "map/water/rivers_z3-6.json"
    private const val RIVERS_Z7: String = "map/water/rivers_z7+.json"
    private const val LAKES_POLY: String = "map/water/lakes_poly.json"
    private const val LAKE_POLY_TSV: String = "map/water/lake_polygon.tsv"
    private const val COASTLINE: String = "map/water/coastline_cn.json"
    private const val HUANGHE_HAN: String = "map/water/huanghe/han.geojson"
    private const val HUANGHE_TANG: String = "map/water/huanghe/tang.geojson"
    private const val HUANGHE_QING: String = "map/water/huanghe/qing.geojson"
    private const val YUNMENG_HAN: String = "map/water/paleo_lakes/yunmeng_han.geojson"
    private const val YUNMENG_TANG: String = "map/water/paleo_lakes/yunmeng_tang.geojson"
    private const val DEFECTS: String = "map/water/_defects.tsv"
    private const val UNRESOLVED: String = "map/water/water_unresolved.tsv"
    private const val SHUIJING: String = "map/water/shuijingzhu.tsv"

    /** 大陆外围框（度）：缺陷册「越出大陆外围框 [73,3.5,135.5,54.9]」同口径；岸线顶点越框丢弃。 */
    private val CN_WINDOW: DoubleArray = doubleArrayOf(73.0, 3.5, 135.5, 54.9)

    /** 读取入口：装配整包水系快照；异常不外抛，降级态留痕。 */
    fun load(eraYear: Int?): WaterSnapshot {
        val warnings = ArrayList<String>()
        val missing = ArrayList<String>()
        val unresolvedIds = unresolvedRegistry(missing)
        val defects = defectRegistry(missing, warnings)

        // 一、rivers.js：世界水系 + 历史河道（分期带 from/to）。
        val jsLines = mutableListOf<WaterLine>()
        readText(RIVERS_JS)?.let { text ->
            parseRiversJs(text, eraYear, unresolvedIds, jsLines, warnings)
        } ?: missing += RIVERS_JS

        // 二、分级河网：z3-6 粗档 + z7+ 细档；无分期锚点，古今皆绘。
        val modernRivers = mutableListOf<WaterLine>()
        readFeatureList(RIVERS_Z36, missing, warnings) { feat ->
            buildRiverLine(feat, unresolvedIds)
        }?.let { modernRivers += it }
        readFeatureList(RIVERS_Z7, missing, warnings) { feat ->
            buildRiverLine(feat, unresolvedIds)
        }?.let { modernRivers += it }

        // 三、湖面多边形：json 几何 + lake_polygon.tsv 中线引用 / 置信度合并。
        val lakePolyRefs = lakePolyRefs(missing)
        val lakePolys = mutableListOf<WaterPoly>()
        readFeatureList(LAKES_POLY, missing, warnings) { feat ->
            buildLakePoly(feat, unresolvedIds, lakePolyRefs)
        }?.let { lakePolys += it }

        // 四、岸线：按大陆外围框剔越框顶点；缺陷册登记段按降级口径留痕。
        val coastlines = mutableListOf<WaterLine>()
        readFeatureList(COASTLINE, missing, warnings) { feat ->
            buildCoastline(feat, defects)
        }?.let { coastlines += it }

        // 五、历史河道（黄河汉 / 唐 / 清）与古湖泽（云梦泽汉 / 唐）：按年份命中分期。
        val ancientRivers = mutableListOf<WaterLine>()
        listOf(HUANGHE_HAN, HUANGHE_TANG, HUANGHE_QING).forEach { path ->
            readAncientRiver(path, eraYear, unresolvedIds, missing, warnings)?.let { ancientRivers += it }
        }
        val ancientLakes = mutableListOf<WaterPoly>()
        listOf(YUNMENG_HAN, YUNMENG_TANG).forEach { path ->
            readAncientLake(path, eraYear, unresolvedIds, missing, warnings)?.let { ancientLakes += it }
        }

        // 六、《水经注》词条：按名回挂到已加载水系记录；挂不上留 null，不假点。
        val entries = parseShuijing(missing, warnings, jsLines + modernRivers)

        val degraded = warnings.isNotEmpty() ||
            jsLines.any { it.degraded } || lakePolys.any { it.degraded } ||
            coastlines.any { it.degraded } || ancientRivers.any { it.degraded } ||
            ancientLakes.any { it.degraded }

        return WaterSnapshot(
            rivers = jsLines.filter { it.kind == WaterKind.RIVER } + modernRivers,
            lakePolys = lakePolys,
            coastlines = coastlines,
            ancientRivers = jsLines.filter { it.kind == WaterKind.ANCIENT_RIVER } + ancientRivers,
            ancientLakes = ancientLakes,
            entries = entries,
            eraYear = eraYear,
            eraLabel = null,
            eraGanzhi = null,
            warnings = warnings,
            missing = missing,
            degraded = degraded,
        )
    }

    // ─────────────────────────── 解析分支 ───────────────────────────

    /** 解析 rivers.js：剥 `window.RIVERS = ` 前缀与尾部 `;`，注释行随前缀剥离。 */
    private fun parseRiversJs(
        text: String,
        eraYear: Int?,
        unresolvedIds: Set<String>,
        out: MutableList<WaterLine>,
        warnings: MutableList<String>,
    ) {
        val body = text.substringAfter("window.RIVERS =", "")
            .trim().removeSuffix(";").trim()
        if (body.isEmpty()) {
            warnings += "rivers.js 前缀剥离后无内容，本层按缺数据兜底"
            return
        }
        val arr = runCatching { JsonParser.parseString(body).asJsonArray }.getOrNull()
            ?: run { warnings += "rivers.js JSON 非法，未解析任何河道"; return }
        arr.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val feat = el.asJsonObject
            val id = feat.safeStr("id").orEmpty()
            // huanghe_han / tang / qing 与 huanghe/{han,tang,qing}.geojson 三期重复：
            // 古河道以 geojson（vertices 表 + gapAfter 缺环标记）为准，js 示意折线不入图，避免双线。
            if (id.startsWith("huanghe_")) return@forEach
            val era = feat.safeStr("era").orEmpty()
            val from = feat.safeInt("from")
            val to = feat.safeInt("to")
            if (!inEra(eraYear, from, to)) return@forEach
            val pts = feat.getAsJsonArray("pts") ?: return@forEach
            val rings = lineRings(JsonArray().apply { add(pts) })
            if (rings.isEmpty()) {
                warnings += "rivers.js「${feat.safeStr("name") ?: id}」坐标非法，已跳过"
                return@forEach
            }
            val kind = if (era in ANCIENT_ERA_LABELS || id.startsWith("huanghe_")) {
                WaterKind.ANCIENT_RIVER
            } else {
                WaterKind.RIVER
            }
            out += WaterLine(
                kind = kind,
                id = id,
                name = feat.safeStr("name").orEmpty(),
                nameEn = feat.safeStr("nameEn").orEmpty(),
                eraLabel = era,
                fromYear = from,
                toYear = to,
                rings = rings,
                assetColor = feat.safeStr("color"),
                scalerank = feat.safeInt("scalerank"),
                strahler = feat.safeStr("strahler"),
                confidence = feat.safeStr("confidence"),
                degraded = false,
                unresolved = id in unresolvedIds,
                defectNote = null,
                source = feat.safeStr("source"),
            )
        }
    }

    /** 线要素装配：分级河网通用档；scalerank / strahler / 未解析标记逐条挂接。 */
    private fun buildRiverLine(feat: JsonObject, unresolvedIds: Set<String>): WaterLine? {
        val id = feat.safeStr("id").orEmpty()
        val geo = feat.getAsJsonObject("geometry") ?: return null
        val rings = lineRings(geo)
        if (rings.isEmpty()) return null
        val strahlerSource = feat.safeStr("strahlerSource")
        val unresolved = id in unresolvedIds || strahlerSource == "UNRESOLVED"
        return WaterLine(
            kind = WaterKind.RIVER,
            id = id,
            name = feat.safeStr("name").orEmpty(),
            nameEn = feat.safeStr("nameEn").orEmpty(),
            eraLabel = feat.safeStr("featureClass").orEmpty(),
            fromYear = null,
            toYear = null,
            rings = rings,
            assetColor = feat.safeStr("color"),
            scalerank = feat.safeInt("scalerank"),
            strahler = feat.safeStr("strahler")?.ifBlank { null },
            confidence = feat.safeStr("confidence"),
            degraded = false,
            unresolved = unresolved,
            defectNote = null,
            source = feat.safeStr("source"),
        )
    }

    /** 湖面要素装配：合并 lake_polygon.tsv 中线引用；置信度取 tsv 覆盖值。 */
    private fun buildLakePoly(
        feat: JsonObject,
        unresolvedIds: Set<String>,
        refs: Map<String, LakePolyRef>,
    ): WaterPoly? {
        val id = feat.safeStr("id").orEmpty()
        val geo = feat.getAsJsonObject("geometry") ?: return null
        val rings = polyRings(geo)
        if (rings.isEmpty()) return null
        val ref = refs[id]
        return WaterPoly(
            kind = WaterKind.LAKE,
            id = id,
            name = feat.safeStr("name").orEmpty(),
            nameEn = feat.safeStr("nameEn").orEmpty(),
            rings = rings,
            areaBand = feat.safeStr("areaBand"),
            region = feat.safeStr("region"),
            confidence = ref?.confidence ?: feat.safeStr("confidence"),
            centerlineRef = ref?.centerlineRef,
            degraded = false,
            unresolved = id in unresolvedIds,
            source = feat.safeStr("source"),
        )
    }

    /** 岸线装配：越大陆外围框的顶点丢弃；过半越框判退化段，挂缺陷说明。 */
    private fun buildCoastline(feat: JsonObject, defects: List<DefectRecord>): WaterLine? {
        val id = feat.safeStr("id").orEmpty()
        val geo = feat.getAsJsonObject("geometry") ?: return null
        val raw = lineRings(geo)
        if (raw.isEmpty()) return null
        val clipped = ArrayList<List<WaterLatLng>>()
        var outsideCount = 0
        var totalCount = 0
        raw.forEach { ring ->
            val kept = ring.filter { p ->
                totalCount++
                val inside = p.lng in CN_WINDOW[0]..CN_WINDOW[2] && p.lat in CN_WINDOW[1]..CN_WINDOW[3]
                if (!inside) outsideCount++
                inside
            }
            if (kept.size >= 2) clipped += kept
        }
        if (clipped.isEmpty()) return null
        val degraded = totalCount > 0 && outsideCount * 2 > totalCount
        val defectNote = defects.firstOrNull()?.phenomenon
        return WaterLine(
            kind = WaterKind.COASTLINE,
            id = id.ifBlank { "coast-${clipped.size}" },
            name = feat.safeStr("name").orEmpty(),
            nameEn = feat.safeStr("nameEn").orEmpty(),
            eraLabel = "海岸线",
            fromYear = null,
            toYear = null,
            rings = clipped,
            assetColor = null,
            scalerank = feat.safeInt("scalerank"),
            strahler = null,
            confidence = feat.safeStr("confidence"),
            degraded = degraded,
            unresolved = false,
            defectNote = if (degraded) defectNote else null,
            source = feat.safeStr("source"),
        )
    }

    /** 历史河道 geojson：头部分期年份 + 单要素 LineString；年份不命中则整条不画。 */
    private fun readAncientRiver(
        path: String,
        eraYear: Int?,
        unresolvedIds: Set<String>,
        missing: MutableList<String>,
        warnings: MutableList<String>,
    ): WaterLine? {
        val text = readText(path) ?: run { missing += path; return null }
        val doc = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
            ?: run { warnings += "$path GeoJSON 非法，未解析历史河道"; return null }
        val from = doc.safeInt("startYear")
        val to = doc.safeInt("endYear")
        if (!inEra(eraYear, from, to)) return null
        val feat = doc.getAsJsonArray("features")?.firstOrNull { it.isJsonObject }?.asJsonObject
            ?: run { warnings += "$path 无有效要素"; return null }
        val rings = lineRings(feat.getAsJsonObject("geometry"))
        if (rings.isEmpty()) {
            warnings += "$path 坐标非法，已跳过"
            return null
        }
        val id = feat.safeStr("id").orEmpty()
        return WaterLine(
            kind = WaterKind.ANCIENT_RIVER,
            id = id,
            name = feat.safeStr("name").orEmpty(),
            nameEn = feat.safeStr("nameEn").orEmpty(),
            eraLabel = doc.safeStr("dynasty") ?: doc.safeStr("era").orEmpty(),
            fromYear = from,
            toYear = to,
            rings = rings,
            assetColor = null,
            scalerank = null,
            strahler = null,
            confidence = feat.getAsJsonObject("properties")?.safeStr("confidence"),
            degraded = false,
            unresolved = id in unresolvedIds,
            defectNote = null,
            source = feat.safeStr("source"),
        )
    }

    /** 古湖泽 geojson：Polygon；年份不命中整条不画。 */
    private fun readAncientLake(
        path: String,
        eraYear: Int?,
        unresolvedIds: Set<String>,
        missing: MutableList<String>,
        warnings: MutableList<String>,
    ): WaterPoly? {
        val text = readText(path) ?: run { missing += path; return null }
        val doc = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
            ?: run { warnings += "$path GeoJSON 非法，未解析古湖泽"; return null }
        val from = doc.safeInt("startYear")
        val to = doc.safeInt("endYear")
        if (!inEra(eraYear, from, to)) return null
        val feat = doc.getAsJsonArray("features")?.firstOrNull { it.isJsonObject }?.asJsonObject
            ?: run { warnings += "$path 无有效要素"; return null }
        val rings = polyRings(feat.getAsJsonObject("geometry"))
        if (rings.isEmpty()) {
            warnings += "$path 坐标非法，已跳过"
            return null
        }
        val id = feat.safeStr("id").orEmpty()
        return WaterPoly(
            kind = WaterKind.ANCIENT_LAKE,
            id = id,
            name = feat.safeStr("name").orEmpty(),
            nameEn = feat.safeStr("nameEn").orEmpty(),
            rings = rings,
            areaBand = feat.safeStr("areaBand"),
            region = null,
            confidence = feat.safeStr("confidence"),
            centerlineRef = null,
            degraded = false,
            unresolved = id in unresolvedIds,
            source = feat.safeStr("source"),
        )
    }

    // ─────────────────────────── 台账 / 词条表 ───────────────────────────

    /** 未解析台账：`water-river-ne50-002` → 特征 id `ne50-002`；条目入集合供逐条挂标。 */
    private fun unresolvedRegistry(missing: MutableList<String>): Set<String> {
        val text = readText(UNRESOLVED) ?: run { missing += UNRESOLVED; return emptySet() }
        val keys = LinkedHashSet<String>()
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val cols = trimmed.split("\t")
            if (cols.isEmpty()) return@forEach
            val key = cols[0].removePrefix("water-river-").removePrefix("water-lake-")
            if (key.isNotBlank()) keys += key
        }
        return keys
    }

    /** 缺陷册：逐字登记 source_file / feature_index / phenomenon；几何降级口径见 buildCoastline。 */
    private fun defectRegistry(missing: MutableList<String>, warnings: MutableList<String>): List<DefectRecord> {
        val text = readText(DEFECTS) ?: run { missing += DEFECTS; return emptyList() }
        val records = ArrayList<DefectRecord>()
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val cols = trimmed.split("\t")
            if (cols.size < 3) return@forEach
            records += DefectRecord(
                sourceFile = cols[0],
                featureIndex = cols[1].trim().toIntOrNull(),
                phenomenon = cols[2],
            )
        }
        if (records.isNotEmpty()) warnings += "岸线已登记退化段 ${records.size} 条，按外围框几何口径降级显示"
        return records
    }

    /** lake_polygon.tsv：id → 中线引用 / 置信度；缺片返回空表，不阻塞湖面几何。 */
    private fun lakePolyRefs(missing: MutableList<String>): Map<String, LakePolyRef> {
        val text = readText(LAKE_POLY_TSV) ?: run { missing += LAKE_POLY_TSV; return emptyMap() }
        val out = LinkedHashMap<String, LakePolyRef>()
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val cols = trimmed.split("\t")
            if (cols.size < 11) return@forEach
            out[cols[0]] = LakePolyRef(
                centerlineRef = cols[10].ifBlank { null },
                confidence = cols[9].ifBlank { null },
            )
        }
        return out
    }

    /** 《水经注》词条：modernName / ancientName 归一后回挂水系记录；挂不上 matchId = null。 */
    private fun parseShuijing(
        missing: MutableList<String>,
        warnings: MutableList<String>,
        waters: List<WaterLine>,
    ): List<ShuijingEntry> {
        val text = readText(SHUIJING) ?: run { missing += SHUIJING; return emptyList() }
        val byName = LinkedHashMap<String, String>()
        waters.forEach { w ->
            w.name.takeIf { it.isNotBlank() }?.let { byName[normalize(it)] = w.id }
            w.nameEn.takeIf { it.isNotBlank() }?.let { byName[normalize(it)] = w.id }
        }
        val entries = ArrayList<ShuijingEntry>()
        var unmatched = 0
        text.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val cols = trimmed.split("\t")
            if (cols.size < 9) return@forEach
            val modern = cols[3].ifBlank { cols[2] }
            val matched = byName[normalize(modern)] ?: byName[normalize(cols[2])]
            if (matched == null) unmatched++
            entries += ShuijingEntry(
                river = cols[0],
                reach = cols[1],
                ancientName = cols[2],
                modernName = cols[3],
                note = cols[4],
                source = cols[5],
                confidence = cols[6],
                lineRef = cols[8],
                matchId = matched,
            )
        }
        if (unmatched > 0) warnings += "《水经注》$unmatched 条未回挂到可落点位的水系记录，列入未接通"
        return entries
    }

    // ─────────────────────────── 几何解码 ───────────────────────────

    /** LineString / MultiLineString → 折线表；非线几何 / 空环返回空表。 */
    private fun lineRings(geometry: JsonObject?): List<List<WaterLatLng>> {
        if (geometry == null) return emptyList()
        val type = geometry.safeStr("type").orEmpty()
        val coords = geometry.getAsJsonArray("coordinates") ?: return emptyList()
        return when (type) {
            "LineString" -> listOfNotNull(decodeRing(coords))
            "MultiLineString" -> coords.mapNotNull { ring ->
                if (!ring.isJsonArray) null else decodeRing(ring.asJsonArray)
            }
            else -> emptyList()
        }
    }

    /** Polygon / MultiPolygon → 环表；外环在前、孔洞环在后。 */
    private fun polyRings(geometry: JsonObject?): List<List<WaterLatLng>> {
        if (geometry == null) return emptyList()
        val type = geometry.safeStr("type").orEmpty()
        val coords = geometry.getAsJsonArray("coordinates") ?: return emptyList()
        return when (type) {
            "Polygon" -> listOfNotNull(decodeRing(coords))
            "MultiPolygon" -> coords.flatMap { poly ->
                if (!poly.isJsonArray) return@flatMap emptyList()
                poly.mapNotNull { ring ->
                    if (!ring.isJsonArray) null else decodeRing(ring.asJsonArray)
                }
            }
            else -> emptyList()
        }
    }

    /** 单环解码：逐点校验，非法点丢弃；有效点 <2 返回 null。 */
    private fun decodeRing(arr: JsonArray): List<WaterLatLng>? {
        val ring = ArrayList<WaterLatLng>(arr.size())
        arr.forEach { node ->
            if (!node.isJsonArray) return@forEach
            val lng = node.asJsonArray.getOrNull(0)?.safeDbl()
            val lat = node.asJsonArray.getOrNull(1)?.safeDbl()
            if (lng == null || lat == null) return@forEach
            if (!coordOk(lat, lng)) return@forEach
            ring += WaterLatLng(lat = lat, lng = lng)
        }
        return if (ring.size >= 2) ring else null
    }

    private fun coordOk(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() &&
            lat in -90.0..90.0 && lng in -180.0..180.0

    // ─────────────────────────── 通用小工具 ───────────────────────────

    private fun readText(path: String): String? =
        runCatching { DataAssets.readText(path) }.getOrNull()

    /** 分期命中：年份为空或要素无分期锚点视为古今皆绘；否则年份落在 [from, to] 内。 */
    private fun inEra(year: Int?, from: Int?, to: Int?): Boolean {
        if (year == null || from == null || to == null) return true
        return year in from..to
    }

    private fun readFeatureList<T>(
        path: String,
        missing: MutableList<String>,
        warnings: MutableList<String>,
        build: (JsonObject) -> T?,
    ): List<T>? {
        val text = readText(path) ?: run { missing += path; return null }
        val doc = runCatching { JsonParser.parseString(text).asJsonObject }.getOrNull()
            ?: run { warnings += "$path JSON 非法，本层按缺数据兜底"; return null }
        val feats = doc.getAsJsonArray("features") ?: return emptyList()
        val out = ArrayList<T>()
        feats.forEach { el ->
            if (!el.isJsonObject) return@forEach
            build(el.asJsonObject)?.let { out += it }
        }
        return out
    }

    private fun normalize(text: String): String =
        text.trim().lowercase().replace(Regex("\\s+"), "")

    private data class LakePolyRef(val centerlineRef: String?, val confidence: String?)

    private data class DefectRecord(
        val sourceFile: String,
        val featureIndex: Int?,
        val phenomenon: String,
    )

    /** 归为历史河道的年代标签（rivers.js era 列）。 */
    private val ANCIENT_ERA_LABELS = setOf("西汉", "唐", "清")
}

// ─────────────────────────── JsonElement 安全取值 ───────────────────────────

private fun JsonElement.safeStr(key: String): String? =
    runCatching { if (isJsonNull) null else asString }.getOrNull()

private fun JsonObject.safeStr(key: String): String? =
    get(key)?.let { if (it.isJsonNull) null else runCatching { it.asString }.getOrNull() }

private fun JsonObject.safeInt(key: String): Int? =
    get(key)?.let { if (it.isJsonNull) null else runCatching { it.asInt }.getOrNull() }

private fun JsonElement.safeDbl(): Double? =
    runCatching { if (isJsonNull) null else asDouble }.getOrNull()

private fun JsonArray.getOrNull(index: Int): JsonElement? =
    if (index in 0 until size()) this[index] else null
