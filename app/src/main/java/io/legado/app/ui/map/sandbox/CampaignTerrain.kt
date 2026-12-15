package io.legado.app.ui.map.sandbox

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sqrt

/** 战役栅格高程：消费 JSON heightPixels 灰度 + minEl/maxEl 米制，双线性采样后按 0.34×单格宽隆起。 */
class CampaignGridElevation(
    private val cols: Int,
    private val rows: Int,
    private val data: IntArray,
    private val bbox: DemTerrainElevation.Bbox,
    private val reliefWorldFull: Double,
) : TerrainElevation {

    override fun heightAt(lat: Double, lng: Double): Double {
        if (cols < 2 || rows < 2 || data.isEmpty()) return 0.0
        if (!lat.isFinite() || !lng.isFinite()) return 0.0
        val spanLat = bbox.north - bbox.south
        val spanLng = bbox.east - bbox.west
        if (spanLat <= 0.0 || spanLng <= 0.0) return 0.0
        val u = ((lng - bbox.west) / spanLng).coerceIn(0.0, 1.0)
        val v = ((bbox.north - lat) / spanLat).coerceIn(0.0, 1.0)
        val x0 = floor(u * (cols - 1)).toInt().coerceIn(0, cols - 1)
        val y0 = floor(v * (rows - 1)).toInt().coerceIn(0, rows - 1)
        val x1 = (x0 + 1).coerceAtMost(cols - 1)
        val y1 = (y0 + 1).coerceAtMost(rows - 1)
        val fx = u * (cols - 1) - x0
        val fy = v * (rows - 1) - y0
        val nw = data[y0 * cols + x0]; val ne = data[y0 * cols + x1]
        val sw = data[y1 * cols + x0]; val se = data[y1 * cols + x1]
        val gray = (nw + (ne - nw) * fx + ((sw + (se - sw) * fx) - (nw + (ne - nw) * fx)) * fy)
            .coerceIn(0.0, 255.0)
        val up = (gray / 255.0).coerceIn(0.0, 1.0) * reliefWorldFull
        return if (up.isFinite()) up else 0.0
    }
}

/** 战役沙盘装载结果：高程采样器 + 焦点 + 实测高程 + 内建水系；资产缺省时壳层回落 DEM / 种子。 */
data class CampaignTerrain(
    val id: String,
    val title: String,
    val era: String,
    val focus: LatLng,
    val minEl: Double,
    val maxEl: Double,
    val elevation: TerrainElevation,
    val rivers: List<RiverLine>,
)

/** 战役 JSON → [CampaignTerrain] 解析器（纯 JVM，Gson；残缺字段兜底，关键栅格缺失返 null）。 */
object CampaignTerrainParser {

    fun parse(json: String?): CampaignTerrain? {
        if (json.isNullOrBlank()) return null
        val root = try { JsonParser.parseString(json) } catch (_: Throwable) { return null }
        if (root == null || !root.isJsonObject) return null
        val obj = root.asJsonObject
        val focus = focusOf(obj)
        val terrain = obj.getAsJsonObject("terrain") ?: return null
        val pixels = terrain.getAsJsonArray("heightPixels") ?: return null
        val cols = floor(sqrt(pixels.size().toDouble())).toInt()
        if (cols < 2) return null
        val rows = pixels.size() / cols
        if (cols * rows != pixels.size()) return null
        val data = IntArray(pixels.size()) { i -> pixels[i].getAsNumber().toInt().coerceIn(0, 255) }
        val bbox = bboxOf(terrain, focus)
        if (bbox.east <= bbox.west || bbox.north <= bbox.south) return null
        val loEl = terrain.primitiveDouble("minEl", Double.NaN).let { if (it.isFinite()) it else data.min().toDouble() }
        val hiEl = terrain.primitiveDouble("maxEl", Double.NaN).let { if (it.isFinite()) it else data.max().toDouble() }
        if (!loEl.isFinite() || !hiEl.isFinite() || hiEl <= loEl) return null
        val midLat = Math.toRadians((bbox.south + bbox.north) / 2)
        val spanEastKm = (bbox.east - bbox.west) * SandboxConfig.EARTH_RADIUS_KM * cos(midLat)
        val cellKm = (spanEastKm / cols).coerceAtLeast(1e-6)
        val reliefFull = SandboxConfig.CAMPAIGN_CELL_LIFT_RATIO * cellKm
        val elevation = CampaignGridElevation(cols, rows, data, bbox, reliefFull)
        return CampaignTerrain(
            id = obj.str("id", "unknown"),
            title = obj.str("title", "战役沙盘"),
            era = obj.str("era", ""),
            focus = focus,
            minEl = loEl,
            maxEl = hiEl,
            elevation = elevation,
            rivers = riversOf(terrain, bbox),
        )
    }

    private fun focusOf(obj: JsonObject): LatLng {
        val center = obj.getAsJsonObject("terrainFocus")?.getAsJsonArray("center") ?: return LatLng(33.5, 117.2)
        if (center.size() < 2) return LatLng(33.5, 117.2)
        return LatLng(lat = center[1].getAsNumber().toDouble(), lng = center[0].getAsNumber().toDouble())
    }

    private fun bboxOf(terrain: JsonObject, focus: LatLng): DemTerrainElevation.Bbox {
        val box = terrain.getAsJsonArray("bbox")
        if (box != null && box.size() >= 4) {
            val west = box[0].getAsNumber().toDouble(); val south = box[1].getAsNumber().toDouble()
            val east = box[2].getAsNumber().toDouble(); val north = box[3].getAsNumber().toDouble()
            if (east > west && north > south) return DemTerrainElevation.Bbox(south, north, west, east)
        }
        val latDeg = 80.0 / SandboxConfig.EARTH_RADIUS_KM
        val lngDeg = 80.0 / (SandboxConfig.EARTH_RADIUS_KM * cos(Math.toRadians(focus.lat))).coerceAtLeast(1e-6)
        return DemTerrainElevation.Bbox(focus.lat - latDeg, focus.lat + latDeg, focus.lng - lngDeg, focus.lng + lngDeg)
    }

    private fun riversOf(terrain: JsonObject, bbox: DemTerrainElevation.Bbox): List<RiverLine> {
        val arr: JsonArray = terrain.getAsJsonArray("rivers") ?: return emptyList()
        val spanLng = bbox.east - bbox.west
        val spanLat = bbox.north - bbox.south
        val out = ArrayList<RiverLine>()
        arr.forEachIndexed { i, el ->
            if (!el.isJsonObject) return@forEachIndexed
            val seg = el.asJsonObject
            val a = seg.getAsJsonArray("a"); val b = seg.getAsJsonArray("b")
            if (a == null || b == null || a.size() < 2 || b.size() < 2) return@forEachIndexed
            val pt = { p: JsonArray ->
                LatLng(bbox.north - p[1].getAsNumber().toDouble() * spanLat,
                    bbox.west + p[0].getAsNumber().toDouble() * spanLng)
            }
            val width = (seg.primitiveDouble("w", 0.05) * 20.0).coerceIn(0.4, 1.5)
            out.add(RiverLine("gaixia_river_$i", "淮水", "all", null, null, null, listOf(pt(a), pt(b)), width))
        }
        return out
    }

    private fun JsonObject.str(key: String, fallback: String): String =
        if (has(key) && get(key).isJsonPrimitive) get(key).asString else fallback

    private fun JsonObject.primitiveDouble(key: String, fallback: Double): Double =
        if (has(key) && get(key).isJsonPrimitive) get(key).getAsNumber().toDouble() else fallback
}
