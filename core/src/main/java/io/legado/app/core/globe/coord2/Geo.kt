package io.legado.app.core.globe.coord2

import kotlin.math.abs
import kotlin.math.round

/**
 * 归一化后的坐标点快照。
 *
 * @param lat 归一化纬度（度，[-90,90]）；非法输入时保留原值并 [valid]=false
 * @param lng 归一化经度（度，(-180,180]）；非法输入时保留原值并 [valid]=false
 * @param valid 输入是否可参与计算：NaN 或 ±Inf 一律判 invalid
 * @param wrapped 经度是否发生过 ±180 整周折算
 */
data class CoordPoint(
    val lat: Double,
    val lng: Double,
    val valid: Boolean,
    val wrapped: Boolean,
)

/**
 * 经纬度归一化：纬度钳制到 [-90,90]，经度跨 ±180 折算到 (-180,180]。
 *
 * 口径与兜底理由：
 * - 纬度只钳不折：南北极是硬边界，超界按就近边界收（91→90，-91→-90）。
 * - 经度是环形量：按 360° 整周折算，361°→1°，-181°→179°；恰为 ±180 归到 +180 一侧。
 * - NaN / ±Inf 判 invalid：脏坐标不进球面距离与后续天象链路，避免 Inf 链式污染。
 * - 本件不引用 coord2 内其他类型；计数归 [CoordStatsRecorder]。
 *
 * 注：类名取 [CoordNorm] 而非 Geo，因仓内已存在三处 `Geo` 类型（见派单查重）。
 */
object CoordNorm {

    /** 纬度硬顶（度）。 */
    const val LAT_LIMIT: Double = 90.0

    /** 经度整周（度）。 */
    const val LNG_CYCLE: Double = 360.0

    /**
     * 归一化经纬度。
     *
     * @param lat 纬度（度），任意有限/无限值皆可传入
     * @param lng 经度（度），任意有限/无限值皆可传入
     */
    fun normalize(lat: Double, lng: Double): CoordPoint {
        if (lat.isNaN() || lng.isNaN() || lat.isInfinite() || lng.isInfinite()) {
            return CoordPoint(lat, lng, valid = false, wrapped = false)
        }
        val latFixed = when {
            lat > LAT_LIMIT -> LAT_LIMIT
            lat < -LAT_LIMIT -> -LAT_LIMIT
            else -> lat
        }
        var folded = lng - LNG_CYCLE * round(lng / LNG_CYCLE)
        if (folded == -180.0) folded = 180.0
        var wrapped = abs(lng) > 180.0
        if (folded == 180.0 && abs(lng) <= 180.0) wrapped = false
        return CoordPoint(latFixed, folded, valid = true, wrapped = wrapped)
    }
}
