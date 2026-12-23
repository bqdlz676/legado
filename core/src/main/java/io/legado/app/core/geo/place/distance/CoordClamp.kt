package io.legado.app.core.geo.place.distance

/**
 * 经纬钳制层：越界纬度 / 经度夹回有效区间；非有限值（NaN / ∞）兜底原点并留痕。
 *
 * 为什么钳制放在距离公式之前：球面公式只认合法度制输入；在入口统一夹取，
 * 下游公式与单位换算不必再各自判边界。纯函数，不读系统钟、不抛异常。
 */
object CoordClamp {

    /** 纬度有效下界（南极）。 */
    const val LAT_MIN: Double = -90.0

    /** 纬度有效上界（北极）。 */
    const val LAT_MAX: Double = 90.0

    /** 经度有效下界。 */
    const val LNG_MIN: Double = -180.0

    /** 经度有效上界。 */
    const val LNG_MAX: Double = 180.0

    /**
     * 钳制主入口：先判有限性，再夹纬度、经度。
     *
     * 分支顺序：非有限值闸 → 纬度夹取 → 经度夹取；任一入口非有限即整体兜底，
     * 防止 NaN 进入 coerceIn 后传播成不可比较结果。
     */
    fun clamp(latDeg: Double, lngDeg: Double): ClampedCoord {
        if (!latDeg.isFinite() || !lngDeg.isFinite()) {
            return ClampedCoord(
                coord = SphereCoord(0.0, 0.0),
                wasClamped = false,
                invalidReason = "经纬含 NaN 或无穷大，无法钳制，兜底到原点 (0, 0)。",
            )
        }

        val lat = latDeg.coerceIn(LAT_MIN, LAT_MAX)
        val lng = lngDeg.coerceIn(LNG_MIN, LNG_MAX)
        // 原值与钳制后不同才标记越界；完全落在区间内不记 wasClamped。
        val wasClamped = lat != latDeg || lng != lngDeg
        return ClampedCoord(SphereCoord(lat, lng), wasClamped, null)
    }
}
