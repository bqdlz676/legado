package io.legado.app.core.text.layout.globe

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.toDegrees
import kotlin.math.toRadians

/**
 * 球面构造与运算过程留下的口径标记。
 *
 * 为什么把所有口径收进同一枚举：统计快照按类别计数，枚举即类别键，
 * 避免各件自造一套布尔名导致对账时口径漂移。
 */
enum class GlobeFlag {
    /** 入参非有限（NaN / ±Inf）：结果返零向量，不参与几何运算。 */
    INVALID,

    /** 纬度越出 ±90，已钳到边界。 */
    CLAMPED,

    /** 经度已归一到 [-180, 180)。 */
    NORMALIZED,

    /** 两点重合：距离 0，方位角无意义。 */
    SAME_POINT,

    /** 两点对径：大圆周不唯一，方向不可定。 */
    ANTIPODAL,

    /** 背面剔除判定：不可见。 */
    BACK,

    /** 背面剔除判定：擦边，渲染侧需淡出，避免球缘硬切。 */
    EDGE_FADE,

    /** 背面剔除判定：可见。 */
    FRONT,

    /** 折线跨国际日期变更线，绘制时必须拆两段。 */
    SPLIT_AT_DATE_LINE,

    /** 插值段数低于下限，已回落为下限值。 */
    ASSUMED,
}

/** 三维向量；零向量只在入参非有限或对径取中点时出现。 */
data class Vec3(
    val x: Double,
    val y: Double,
    val z: Double,
) {
    val isZero: Boolean get() = x == 0.0 && y == 0.0 && z == 0.0

    fun dot(other: Vec3): Double = x * other.x + y * other.y + z * other.z

    fun norm(): Double = sqrt(x * x + y * y + z * z)

    /** 归一化；模长接近零时返零向量，避免除零产生 NaN 污染后续几何。 */
    fun normalized(): Vec3 {
        val n = norm()
        if (n < 1e-12) return ZERO
        return Vec3(x / n, y / n, z / n)
    }

    companion object {
        val ZERO = Vec3(0.0, 0.0, 0.0)
    }
}

/**
 * 经纬度到单位球面点的对应关系。
 *
 * @property latDeg 纬度（度）；越界后已钳到 [-90, 90]。
 * @property lonDeg 经度（度）；已归一到 [-180, 180)。
 * @property vec 单位向量；[GlobeFlag.INVALID] 时为 [Vec3.ZERO]。
 * @property x 向量分量别名，供渲染与几何直接取用。
 * @property y 向量分量别名。
 * @property z 向量分量别名。
 * @property flags 本次构造留下的口径标记集合。
 */
data class SpherePoint(
    val latDeg: Double,
    val lonDeg: Double,
    val vec: Vec3,
    val flags: Set<GlobeFlag>,
) {
    val x: Double get() = vec.x
    val y: Double get() = vec.y
    val z: Double get() = vec.z

    val isValid: Boolean get() = GlobeFlag.INVALID !in flags

    companion object {
        /** 非有限入参的兜底结果：零向量，纬度经度归零并留痕。 */
        val INVALID = SpherePoint(0.0, 0.0, Vec3.ZERO, setOf(GlobeFlag.INVALID))

        /** 经度归一到 [-180, 180)；180 折回 -180，与日期变更线口径一致。 */
        private fun wrapLon(lon: Double): Double {
            val shifted = (lon + 180.0) % 360.0
            val wrapped = if (shifted < 0) shifted + 360.0 else shifted
            return wrapped - 180.0
        }

        /**
         * 经纬度 → 单位向量。
         *
         * 纬度越界钳边界；经度不限幅但归一；任一值非有限则返 [INVALID] 并留痕。
         */
        fun fromLatLon(latDeg: Double, lonDeg: Double): SpherePoint {
            if (!latDeg.isFinite() || !lonDeg.isFinite()) return INVALID

            val flags = mutableSetOf<GlobeFlag>()
            var lat = latDeg
            if (lat > 90.0) {
                lat = 90.0
                flags += GlobeFlag.CLAMPED
            } else if (lat < -90.0) {
                lat = -90.0
                flags += GlobeFlag.CLAMPED
            }

            val lon = wrapLon(lonDeg)
            if (lon != lonDeg) flags += GlobeFlag.NORMALIZED

            val latRad = lat.toRadians()
            val lonRad = lon.toRadians()
            val equatorial = cos(latRad)
            val vec = Vec3(
                x = equatorial * cos(lonRad),
                y = equatorial * sin(lonRad),
                z = sin(latRad),
            )
            return SpherePoint(lat, lon, vec, flags)
        }

        /** 由单位向量反解经纬度；向量非单位长先归一，零向量返 [INVALID]。 */
        fun fromVec(vec: Vec3): SpherePoint {
            val unit = vec.normalized()
            if (unit.isZero) return INVALID
            val lat = asin(unit.z.coerceIn(-1.0, 1.0)).toDegrees()
            val lon = atan2(unit.y, unit.x).toDegrees()
            val wrapped = wrapLon(lon)
            val flags = mutableSetOf<GlobeFlag>()
            if (wrapped != lon) flags += GlobeFlag.NORMALIZED
            return SpherePoint(lat, wrapped, unit, flags)
        }
    }
}
