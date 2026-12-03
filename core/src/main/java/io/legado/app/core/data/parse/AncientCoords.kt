package io.legado.app.core.data.parse

import io.legado.app.core.data.AssetReader
import io.legado.app.core.data.DataAssetRegistry
import io.legado.app.core.data.DataDomain
import io.legado.app.core.data.source.AssetResolver
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 古地名坐标查询内核（纯 JVM、确定性、零平台依赖；不读盘、不联网、不取时钟随机）。
 *
 * 职责边界：本件只做「古地名 → 经纬度」检索与就近范围查询；地名消歧（同名异地
 * 按年代 / 朝代筛）归 core/bubble 消歧层，本件按名返回全部命中条目；地形 / 疆域
 * 面归 core/globe 层，本件只出点坐标。
 *
 * 口径回源：`map/ancient/ancient_coords.tsv`：name / kind / lon / lat / method /
 * anchor / confidence，实测 10,515 行。
 *
 * 就近检索口径：经纬度按 [CELL_DEG] 度切网格桶，查询只扫目标格 + 周边八邻格，
 * 禁 O(n²) 全表扫；距离走 Haversine 大圆距离（km）。网格在经度 ±180 / 纬度 ±90
 * 边界不做跨边回绕，极边条目就近检索由接线层后续补边界桶。
 *
 * 边界：坐标越界（lon 超出 ±180 / lat 超出 ±90）或非数值行进坏行统计，不进索引；
 * 未知地名返空表；半径非正返空表；输出排序走显式比较器。
 */

/** 古地名条目：名 / 类别 / 经纬度 / 定位方法 / 锚点说明 / 置信度。 */
data class AncientPlace(
    val name: String,
    val kind: String,
    val lon: Double,
    val lat: Double,
    val method: String?,
    val anchor: String?,
    val confidence: String?,
)

/**
 * 古地名坐标表：条目经构造注入；生产经 [fromRegistry] 接注册表句柄，
 * 测试经 [fromText] 注入内联样本，两条路径共用同一套解析与检索口径。
 */
class AncientCoords(
    places: List<AncientPlace>,
) {
    /** 地名 → 条目分组：同名异地全部保留，交消歧层筛年代。 */
    private val byName: Map<String, List<AncientPlace>> = places.groupBy { it.name }

    /** 空间网格桶：键为 (经度格, 纬度格)；就近检索只扫邻域桶，不全表扫。 */
    private val buckets: Map<Pair<Int, Int>, List<AncientPlace>> =
        places.groupBy { cellOf(it.lon) to cellOf(it.lat) }

    /** 已装载条目数；供接线层 / 测试对账契约 minRows。 */
    val loaded: Map<String, Int> = mapOf("ancient_coords" to places.size)

    /** 坏行数（坐标越界 / 非数值 / 必填空值）；构造时快照。 */
    val skipped: Map<String, Int> = skippedCounts.toMap()

    /** 按名取条目：同名异地全部返回；未知地名返空表。 */
    fun coordOf(name: String): List<AncientPlace> = byName[name].orEmpty()

    /**
     * 就近检索：以 (lon, lat) 为圆心、[radiusKm] 为半径的全部条目，
     * 按距离升序，距离相同按地名 / 经度 / 纬度确定性兜底。
     * 只扫目标格与周边八邻格；半径非正返空表。
     */
    fun nearest(lon: Double, lat: Double, radiusKm: Double): List<AncientPlace> {
        if (radiusKm <= 0) return emptyList()
        val cx = cellOf(lon)
        val cy = cellOf(lat)
        val candidates = ArrayList<AncientPlace>()
        for (dx in -1..1) {
            for (dy in -1..1) {
                buckets[Pair(cx + dx, cy + dy)]?.let { candidates.addAll(it) }
            }
        }
        return candidates
            .map { it to haversineKm(lon, lat, it.lon, it.lat) }
            .filter { it.second <= radiusKm }
            .sortedWith(
                compareBy(
                    { it.second },
                    { it.first.name },
                    { it.first.lon },
                    { it.first.lat },
                ),
            )
            .map { it.first }
    }

    companion object {
        /** 网格桶边长（度）：1° 约合赤道 111 km；邻域八邻格覆盖半径内常规城邑密度。 */
        private const val CELL_DEG: Double = 1.0

        /** 地球平均半径（km）：Haversine 大圆距离口径。 */
        private const val EARTH_RADIUS_KM: Double = 6371.0

        /** 坏行计数暂存：解析期累加，构造期快照带出。 */
        private val skippedCounts: MutableMap<String, Int> = mutableMapOf()

        /** 注册表工厂：契约登记才开出表；未登记返回 null。 */
        fun fromRegistry(): AncientCoords? {
            val reader = DataAssetRegistry.open(DataDomain.ANCIENT_COORD, "map/ancient/ancient_coords.tsv")
                ?: return null
            return fromReaders(reader)
        }

        /**
         * 资产源工厂：经 [AssetResolver] 按域定位 + 清单核对；Missing（无句柄）返回 null，
         * Unlisted / Drifted 降级可读，文本仍走既有 [fromText] 解析口径。
         */
        fun fromResolver(resolver: AssetResolver): AncientCoords? {
            val place = resolver.resolve(DataDomain.ANCIENT_COORD, "map/ancient/ancient_coords.tsv")
                ?: return null
            if (place.handle == null) return null
            return fromText(place.handle?.text)
        }

        /** 句柄装配口径：文本由供给方注入；测试 / 生产互换实现不改解析件。 */
        fun fromReaders(reader: AssetReader): AncientCoords = fromText(reader.text)

        /** 文本装配口径：null 文本按空表处理；解析失败行进坏行统计。 */
        fun fromText(text: String?): AncientCoords {
            skippedCounts.clear()
            return AncientCoords(parsePlaces(text))
        }

        /** 解析地名坐标行：name / kind / lon / lat 必填；坐标越界或非数值落坏行。 */
        private fun parsePlaces(text: String?): List<AncientPlace> {
            if (text == null) return emptyList()
            val table = TsvTableParser.parse(text)
            var skipped = 0
            val out = table.rows.mapNotNull { row ->
                val name = row["name"]
                val kind = row["kind"]
                val lon = row["lon"].toDoubleOrNullSafe()
                val lat = row["lat"].toDoubleOrNullSafe()
                if (name == null || kind == null || lon == null || lat == null) {
                    skipped++; return@mapNotNull null
                }
                if (lon !in -180.0..180.0 || lat !in -90.0..90.0) {
                    skipped++; return@mapNotNull null
                }
                AncientPlace(
                    name = name,
                    kind = kind,
                    lon = lon,
                    lat = lat,
                    method = row["method"],
                    anchor = row["anchor"],
                    confidence = row["confidence"],
                )
            }
            skippedCounts["ancient_coords"] = skipped + table.malformed.size
            return out
        }

        /** 网格格号：按 [CELL_DEG] 度取整；负向坐标向负无穷取整，保证桶连续。 */
        private fun cellOf(v: Double): Int = floor(v / CELL_DEG).toInt()

        /** Haversine 大圆距离（km）：球面两点间最短地表距离。 */
        internal fun haversineKm(lon1: Double, lat1: Double, lon2: Double, lat2: Double): Double {
            val dLat = toRad(lat2 - lat1)
            val dLon = toRad(lon2 - lon1)
            val a = sin(dLat / 2).sq() + cos(toRad(lat1)) * cos(toRad(lat2)) * sin(dLon / 2).sq()
            return 2 * EARTH_RADIUS_KM * atan2(sqrt(a), sqrt(1 - a))
        }

        private fun toRad(deg: Double): Double = deg * Math.PI / 180.0

        private fun Double.sq(): Double = this * this

        private fun Double?.toDoubleOrNullSafe(): Double? = this?.trim()?.toDoubleOrNull()
    }
}
