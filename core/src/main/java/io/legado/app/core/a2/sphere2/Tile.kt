package io.legado.app.core.a2.sphere2

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.tan

/**
 * 球面瓦片（Web Mercator 滑窗编号）换算结果。
 *
 * @param z 缩放层级；越界时兜底 0
 * @param x 横向瓦片号 [0, 2^z)
 * @param y 纵向瓦片号 [0, 2^z)
 * @param clamped 纬度越出墨卡托有效带，已被钳到 ±85.0511°
 * @param wrapped 经度越出 [-180,180)，已按圆周归一
 * @param invalid 层级越界（<0 或 >22）或输入非数值，结果不可信
 * @param centerLon 瓦片中心经度（度，归一后）；非法结果为 0
 * @param centerLat 瓦片中心纬度（度，钳制后）；非法结果为 0
 */
data class TileResult(
    val z: Int,
    val x: Int,
    val y: Int,
    val clamped: Boolean,
    val wrapped: Boolean,
    val invalid: Boolean,
    val centerLon: Double,
    val centerLat: Double,
)

/**
 * 经纬度到瓦片编号换算器。
 *
 * 为什么纬度硬顶 ±85.0511°：墨卡托投影在两极趋向无穷远，超出此带的纬度没有合法
 * 瓦片行列；直接丢弃会让定位点无声消失，故钳到边界并把越界事实由 clamped 外露。
 * 为什么层级上限 22：再细的层瓦片号会越过整数安全区间，且无真实数据源；越界判
 * invalid 取 0 号瓦片，避免上层按非法层级去取图。
 */
object TileMapper {

    /** 墨卡托有效纬度边界（度），与 slippy tile 全仓口径一致。 */
    const val LAT_LIMIT: Double = 85.0511287798066

    /** 合法层级硬顶。 */
    const val MAX_ZOOM: Int = 22

    /** 把经度包回 [-180,180)。 */
    private fun wrapLon(lon: Double): Double = ((lon + 180.0) % 360.0 + 360.0) % 360.0 - 180.0

    /** 瓦片中心纬度：由 y 行列反解墨卡托逆投影，弧度转度。 */
    internal fun latitudeAt(y: Int, z: Int): Double {
        val n = 1 shl z
        val inv = PI * (1.0 - 2.0 * (y + 0.5) / n)
        return Math.toDegrees(Math.atan(Math.sinh(inv)))
    }

    /**
     * 由 [lon]（度）、[lat]（度）、层级 [z] 求瓦片编号。
     *
     * 经度越界圆周归一标 wrapped；纬度越界钳到边界标 clamped；层级越界或非数值
     * 判 invalid，返回 0/0/0 占位。
     */
    fun tile(lon: Double, lat: Double, z: Int): TileResult {
        val invalid = z < 0 || z > MAX_ZOOM || lon.isNaN() || lat.isNaN()
        if (invalid) {
            return TileResult(0, 0, 0, clamped = false, wrapped = false, invalid = true,
                centerLon = 0.0, centerLat = 0.0)
        }

        val wrapped = lon < -180.0 || lon >= 180.0
        val normLon = wrapLon(lon)
        val clamped = lat < -LAT_LIMIT || lat > LAT_LIMIT
        val normLat = lat.coerceIn(-LAT_LIMIT, LAT_LIMIT)

        val n = 1 shl z
        var x = ((normLon + 180.0) / 360.0 * n).toInt()
        x = ((x % n) + n) % n

        val latRad = Math.toRadians(normLat)
        val merc = ln(tan(latRad) + 1.0 / cos(latRad))
        var y = ((1.0 - merc / PI) / 2.0 * n).toInt()
        y = y.coerceIn(0, n - 1)

        val centerLon = -180.0 + (x + 0.5) * 360.0 / n
        val centerLat = latitudeAt(y, z)
        return TileResult(z, x, y, clamped, wrapped, invalid = false, centerLon, centerLat)
    }

    /**
     * 瓦片所覆盖的经度跨度（度）；同一层级每片宽度相同。
     * 非法层级返回 0，不除零。
     */
    fun lonSpan(tile: TileResult): Double {
        if (tile.invalid || tile.z < 0) return 0.0
        return 360.0 / (1 shl tile.z)
    }

    /**
     * 瓦片在球面上的近似面积（平方米）。
     *
     * 为什么用球台带公式而不是等距矩形：同一瓦片在高纬度东西向收缩，矩形近似会
     * 把高纬瓦片面积高估一截；取南北两边纬正弦差乘经度弧长，才与真实球面投影口径对齐。
     */
    fun tileArea(tile: TileResult): Double {
        if (tile.invalid || tile.z < 0) return 0.0
        val n = 1 shl tile.z
        if (tile.y < 0 || tile.y >= n) return 0.0
        val radius = 6371008.8
        val dLon = Math.toRadians(360.0 / n)
        val northEdge = latitudeAt(tile.y, tile.z)
        val southEdge = if (tile.y + 1 < n) latitudeAt(tile.y + 1, tile.z) else -LAT_LIMIT
        val latNorth = Math.toRadians(northEdge)
        val latSouth = Math.toRadians(southEdge)
        val sinDiff = sin(latNorth) - sin(latSouth)
        return radius * radius * dLon * sinDiff.coerceAtLeast(0.0)
    }
}
