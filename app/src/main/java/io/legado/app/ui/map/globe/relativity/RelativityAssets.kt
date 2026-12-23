package io.legado.app.ui.map.globe.relativity

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import io.legado.app.help.data.DataAssets

/**
 * 专题资产读取口：生产走 [DataAssets]（数据包优先 / 内置回落，缺失返 null）；
 * 单测可注入假实现，不碰 Android AssetManager。
 */
fun interface RelativityAssetReader {
    fun readText(relativePath: String): String?
}

/** 生产读取实现：相对 assets/ 根，无前缀 `assets/`。 */
private val productionReader = RelativityAssetReader { DataAssets.readText(it) }

/**
 * 相对论专题数据集装配器（纯标准库 + gson，不引 Android 类型）。
 *
 * 〔装配口径〕五件 JSON 按主键 id 归并：satellites 为主表，globe_anchor / ground_track 左连接；
 * derivation 四段与 observer_runtime 隔离口径平铺到数据集。任一文件缺失 / 解析失败，
 * 对应子表回落空表或零值，整体不抛穿透——展示层永远拿到非空 [RelativityDataset]。
 */
object RelativityAssets {

    /** 资产目录（DataAssets 相对 assets/ 根）。 */
    private const val DIR = "topics/relativity"

    /** 装配专题数据集；reader 缺省走生产链。 */
    fun load(reader: RelativityAssetReader = productionReader): RelativityDataset {
        val satellites = parseSatellites(reader)
        val stages = parseStages(reader)
        val separation = parseSeparation(reader)
        val groundModeProjection = parseGroundModeProjection(reader)
        return RelativityDataset(
            satellites = satellites,
            stages = stages,
            separation = separation,
            groundModeProjection = groundModeProjection,
        )
    }

    // ─────────────────────────── 卫星主表 + 锚点 / 轨迹左连接 ───────────────────────────

    private fun parseSatellites(reader: RelativityAssetReader): List<RelativitySatellite> {
        val root = reader.json("$DIR/satellites.json") ?: return emptyList()
        val anchors = readAnchorMap(reader)
        val tracks = readTrackMap(reader)
        val arr = root.arr("satellites") ?: return emptyList()
        return arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val o = el.asJsonObject
            val id = o.str("id") ?: return@mapNotNull null
            val orbit = o.obj("orbit")
            val clock = o.obj("clock")
            val anchor = anchors[id] ?: defaultAnchor()
            val track = tracks[id]
            RelativitySatellite(
                id = id,
                name = o.str("name") ?: id,
                nameEn = o.str("nameEn").orEmpty(),
                orbit = RelativityOrbit(
                    altitudeKm = orbit?.dbl("altitudeKm") ?: 0.0,
                    speedKms = orbit?.dbl("speedKms") ?: 0.0,
                    periodMin = orbit?.dbl("periodMin") ?: 0.0,
                    e = orbit?.dbl("e") ?: 0.0,
                    iDeg = orbit?.dbl("i") ?: 0.0,
                    epochISO = orbit?.str("epochISO"),
                ),
                clock = RelativityClock(
                    refSrUsPerDay = clock?.dbl("refSrUsPerDay") ?: 0.0,
                    refGrUsPerDay = clock?.dbl("refGrUsPerDay") ?: 0.0,
                    refNetUsPerDay = clock?.dbl("refNetUsPerDay") ?: 0.0,
                    refEccTermUsPerDay = clock?.dbl("refEccTermUsPerDay") ?: 0.0,
                ),
                confidence = o.str("confidence"),
                lifecycle = o.str("lifecycle"),
                source = o.str("source"),
                anchor = anchor,
                subsats = track?.first ?: emptyList(),
                footprintRadiusKm = track?.second,
                footprintCentralAngleRad = track?.third,
            )
        }
    }

    /** globe_anchor.json → id 锚点表；缺件回落默认锚。 */
    private fun readAnchorMap(reader: RelativityAssetReader): Map<String, RelativityAnchor> {
        val root = reader.json("$DIR/globe_anchor.json") ?: return emptyMap()
        val arr = root.arr("satellites") ?: return emptyMap()
        val out = LinkedHashMap<String, RelativityAnchor>()
        arr.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val o = el.asJsonObject
            val id = o.str("id") ?: return@forEach
            val highlight = o.obj("highlight")
            val pushIn = o.obj("cameraPushIn")
            out[id] = RelativityAnchor(
                orbitRadiusInEarthRadii = o.dbl("orbitRadiusInEarthRadii"),
                minTapRadiusPx = o.get("minTapRadiusPx")?.asInt ?: 44,
                highlightColor = highlight?.str("color"),
                cameraPushInFactor = pushIn?.dbl("distanceFactor") ?: 0.5,
            )
        }
        return out
    }

    /** ground_track.json → id 轨迹表（轨迹点 + 可见圈半径 / 中心角）。 */
    private fun readTrackMap(
        reader: RelativityAssetReader,
    ): Map<String, Triple<List<RelativityTrackPoint>, Double?, Double?>> {
        val root = reader.json("$DIR/ground_track.json") ?: return emptyMap()
        val arr = root.arr("satellites") ?: return emptyMap()
        val out = LinkedHashMap<String, Triple<List<RelativityTrackPoint>, Double?, Double?>>()
        arr.forEach { el ->
            if (!el.isJsonObject) return@forEach
            val o = el.asJsonObject
            val id = o.str("id") ?: return@forEach
            val points = o.arr("subsats")?.mapNotNull { pt ->
                if (!pt.isJsonObject) return@mapNotNull null
                val p = pt.asJsonObject
                RelativityTrackPoint(
                    tOffsetSec = p.dbl("tOffsetSec"),
                    lat = p.dbl("lat"),
                    lng = p.dbl("lng"),
                    unwrapLng = p.dbl("unwrapLng"),
                )
            } ?: emptyList()
            out[id] = Triple(
                points,
                o.get("footprintRadiusKm")?.takeIf { !it.isJsonNull }?.asDouble,
                o.get("footprintCentralAngleRad")?.takeIf { !it.isJsonNull }?.asDouble,
            )
        }
        return out
    }

    // ─────────────────────────── derivation 四段 ───────────────────────────

    private fun parseStages(reader: RelativityAssetReader): List<RelativityStage> {
        val root = reader.json("$DIR/derivation.json") ?: return emptyList()
        val arr = root.arr("stages") ?: return emptyList()
        return arr.mapNotNull { el ->
            if (!el.isJsonObject) return@mapNotNull null
            val o = el.asJsonObject
            val output = o.obj("output")
            RelativityStage(
                index = o.get("index")?.asInt ?: 0,
                title = o.str("title").orEmpty(),
                symbol = o.str("symbol").orEmpty(),
                formula = o.str("formula").orEmpty(),
                outputName = output?.str("name").orEmpty(),
                unit = output?.str("unit").orEmpty(),
                valueUsPerDay = o.dbl("valueUsPerDay"),
                explain = o.str("explain").orEmpty(),
                source = o.str("source").orEmpty(),
                gpsFactoryOffsetUsPerDay = o.get("gpsFactoryOffsetUsPerDay")
                    ?.takeIf { !it.isJsonNull }?.asDouble,
                literatureReferenceUsPerDay = o.get("literatureReferenceUsPerDay")
                    ?.takeIf { !it.isJsonNull }?.asDouble,
                literatureDiffUsPerDay = o.get("literatureDiffUsPerDay")
                    ?.takeIf { !it.isJsonNull }?.asDouble,
            )
        }
    }

    // ─────────────────────────── 晶振漂移隔离口径 ───────────────────────────

    private fun parseSeparation(reader: RelativityAssetReader): RelativitySeparation {
        val root = reader.json("$DIR/observer_runtime.json") ?: return RelativitySeparation(null, null, null, null)
        val phoneClock = root.obj("phoneClock")
        val separation = root.obj("clock_separation")
        val driftItem = separation?.arr("items")?.firstOrNull { it.isJsonObject }?.asJsonObject
        return RelativitySeparation(
            driftPpm = driftItem?.get("typical_ppm")?.takeIf { !it.isJsonNull }?.asDouble,
            driftSecondsPerDay = driftItem?.get("typical_drift_seconds_per_day")
                ?.takeIf { !it.isJsonNull }?.asDouble,
            phoneDriftNote = phoneClock?.str("phoneDriftNote"),
            rule = separation?.str("rule"),
        )
    }

    private fun parseGroundModeProjection(reader: RelativityAssetReader): String? {
        val root = reader.json("$DIR/globe_anchor.json") ?: return null
        return root.obj("groundMode")?.str("projection")
    }

    private fun defaultAnchor() = RelativityAnchor(
        orbitRadiusInEarthRadii = 1.0,
        minTapRadiusPx = 44,
        highlightColor = null,
        cameraPushInFactor = 0.5,
    )

    // ─────────────────────────── gson 小工具（缺键 / null 安全回落） ───────────────────────────

    private fun RelativityAssetReader.json(path: String): JsonObject? =
        runCatching {
            readText(path)?.let { JsonParser.parseString(it) }?.takeIf { it.isJsonObject }?.asJsonObject
        }.getOrNull()

    private fun JsonObject.arr(key: String): JsonArray? =
        get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonObject.obj(key: String): JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.str(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.asString

    private fun JsonObject.dbl(key: String): Double =
        get(key)?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0
}
