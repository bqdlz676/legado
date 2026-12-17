package io.legado.app.help.place

import kotlin.math.roundToInt

/**
 * 世界地名合并表（`assets/map/modern/world_places_merged.tsv`）纯 JVM 解析器（审计缺口 18-5）。
 * 不持 Context、不碰 assets；资产读取薄壳在 [WorldPlacesLoader]，单测直喂行序列验收。
 *
 * 列序：name / name_zh / lon / lat / kind / epoch / source / confidence。
 * 坏行计数丢弃、不抛、不留半份状态：`#` 表头/注释剥离；空行跳过不计；列数不足 5、name 为空、
 * 经纬非有限数、越界（lon [-180,180] / lat [-90,90]）→ skipped；confidence 非 high/medium/low 落 low；
 * name_zh 空回退 name；同名同坐标重复行去重，后到件计 skipped，同名异地保留为多个候选。
 */
data class WorldPlace(
    val name: String,
    val nameZh: String,
    val lon: Double,
    val lat: Double,
    val kind: String,
    val epoch: String,
    val source: String,
    val confidence: String,
)

/** 解析统计：[loaded] 入库条数，[skipped] 丢弃坏行/重复条数，[header] 表头原文。 */
data class WorldPlacesParseResult(
    val places: List<WorldPlace>,
    val loaded: Int,
    val skipped: Int,
    val header: String?,
)

object WorldPlacesTsv {

    /** 资产相对路径（DataAssets 包优先 → 内置回落）。 */
    const val ASSET_PATH = "map/modern/world_places_merged.tsv"

    /** 最少必需列：name / name_zh / lon / lat / kind；后三列缺省走默认值。 */
    private const val MIN_COLS = 5

    /** 按行序列解析；空序列返回 loaded=0 / skipped=0 空结果，不抛。 */
    fun parse(lines: Sequence<String>): WorldPlacesParseResult {
        val out = ArrayList<WorldPlace>()
        val seen = HashSet<String>()
        var skipped = 0
        var header: String? = null

        lines.forEach { raw ->
            val line = raw.trimEnd()
            if (line.isBlank()) return@forEach
            if (line.startsWith("#")) {
                if (header == null) header = line.trim()
                return@forEach
            }

            val col = line.split('\t')
            if (col.size < MIN_COLS) { skipped++; return@forEach }
            val name = col[0].trim()
            val nameZh = col.getOrNull(1)?.trim().orEmpty().ifBlank { name }
            val lon = col[2].trim().toDoubleOrNull()
            val lat = col[3].trim().toDoubleOrNull()
            if (name.isBlank() || lon == null || lat == null) { skipped++; return@forEach }
            if (!lon.isFinite() || !lat.isFinite() ||
                lon !in -180.0..180.0 || lat !in -90.0..90.0
            ) { skipped++; return@forEach }

            val kind = col.getOrNull(4)?.trim().orEmpty()
            val epoch = col.getOrNull(5)?.trim().orEmpty()
            val source = col.getOrNull(6)?.trim().orEmpty()
            val confidence = col.getOrNull(7)?.trim().orEmpty().lowercase().let { raw ->
                if (raw == "high" || raw == "medium" || raw == "low") raw else "low"
            }

            // 去重键：归一化双名 + 两位小数坐标；同名异地（坐标不同）保留。
            val dedupKey = buildString {
                append(PlaceDirectory.normalize(name)); append('|')
                append(PlaceDirectory.normalize(nameZh)); append('|')
                append((lon * 100).roundToInt()); append('|')
                append((lat * 100).roundToInt())
            }
            if (!seen.add(dedupKey)) { skipped++; return@forEach }

            out += WorldPlace(name, nameZh, lon, lat, kind, epoch, source, confidence)
        }

        return WorldPlacesParseResult(out, out.size, skipped, header)
    }
}
