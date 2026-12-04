package io.legado.app.core.a2.globe2

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 球面地理判定三态契约。
 *
 * 为什么地理归一也要走三态：经纬度越界、跨度非法在地图选块与剔除里都属于常态输入，
 * 直接抛异常会让瓦片调度在脏数据上整批中断；归一器就地夹取 / 环绕并显式标记，上层
 * 按状态决定是缓存兜底块还是跳过本次编号。
 */
sealed class GeoState {

    /** 输入可解析，缺省项按内置假设补齐。 */
    object Assumed : GeoState()

    /** 角度或跨度越过合法区间，已夹取 / 环绕到边界后继续计算。 */
    object Clamped : GeoState()

    /** 输入非法（非数值、跨度非正、边界盒颠倒等），value 为兜底值，结果不可信。 */
    object Invalid : GeoState()
}

/**
 * 带三态标记的地理结果。
 *
 * @param value 兜底后的可用值
 * @param state 本次判定落到的三态之一
 * @param note 判定原因的简短说明
 */
data class GeoOutcome<T>(val value: T, val state: GeoState, val note: String)

/**
 * 球面网格单元。
 *
 * @param row 纬度向行号；本件只给整数编号，南北口径由调用方约定
 * @param col 经度向列号
 * @param state 编号过程落到的三态
 */
data class SphereCell(val row: Int, val col: Int, val state: GeoState)

/**
 * 球面网格索引器：经纬度归一、网格编号、边界夹取的纯算术实现。
 *
 * 为什么不挂地球半径与投影参数：网格编号只依赖角度与格子跨度，半径与投影属于可见性
 * 与绘制层的事；本件保持角度算术，可在纯 JVM 下独立单测，不引用任何地图 SDK 对象。
 */
object SphereGridIndexer {

    /** 纬度合法区间下界（度）。 */
    const val MIN_LAT: Double = -90.0

    /** 纬度合法区间上界（度）。 */
    const val MAX_LAT: Double = 90.0

    /** 经度合法区间下界（度）。 */
    const val MIN_LON: Double = -180.0

    /** 经度合法区间上界（度）。 */
    const val MAX_LON: Double = 180.0

    /** 环绕判定容差：贴近 ±180 视为做过环绕处理。 */
    private const val EPSILON: Double = 1e-12

    /**
     * 纬度归一：越界夹到南北极记 Clamped；非数值判 Invalid 兜底 0。
     */
    fun normalizeLatitude(lat: Double): GeoOutcome<Double> {
        if (lat.isNaN()) {
            return GeoOutcome(0.0, GeoState.Invalid, "纬度非数值")
        }
        if (lat < MIN_LAT || lat > MAX_LAT) {
            val clamped = min(MAX_LAT, max(MIN_LAT, lat))
            return GeoOutcome(clamped, GeoState.Clamped, "纬度越界已夹到极点")
        }
        return GeoOutcome(lat, GeoState.Assumed, "纬度在合法区间")
    }

    /**
     * 经度归一：环绕到 [-180, 180)；非数值判 Invalid 兜底 0。
     *
     * 环绕用加减整圈完成，不做取模除法，避免负角度取模在不同语言口径上的边界分歧。
     */
    fun normalizeLongitude(lon: Double): GeoOutcome<Double> {
        if (lon.isNaN()) {
            return GeoOutcome(0.0, GeoState.Invalid, "经度非数值")
        }
        var wrapped = lon
        while (wrapped >= MAX_LON) {
            wrapped -= 360.0
        }
        while (wrapped < MIN_LON) {
            wrapped += 360.0
        }
        val state = if (abs(lon) >= MAX_LON - EPSILON) GeoState.Clamped else GeoState.Assumed
        return GeoOutcome(wrapped, state, "经度环绕完成")
    }

    /**
     * 核定网格跨度：非正或非数值判 Invalid 兜底 1 度；跨度超过半圈夹取到 180 度。
     */
    fun normalizeCellDegrees(cellDeg: Double): GeoOutcome<Double> {
        if (cellDeg.isNaN() || cellDeg <= 0.0) {
            return GeoOutcome(1.0, GeoState.Invalid, "网格跨度非法，兜底 1 度")
        }
        if (cellDeg > 180.0) {
            return GeoOutcome(180.0, GeoState.Clamped, "网格跨度超半圈已夹取")
        }
        return GeoOutcome(cellDeg, GeoState.Assumed, "网格跨度合法")
    }

    /**
     * 经纬度编号到网格单元。
     *
     * 先归一纬度经度，再按 [cellDeg] 向下取整编号；任一输入项非法时兜底 (0,0) 记
     * Invalid，不抛异常。归一过程出现夹取 / 环绕时，单元状态记 Clamped。
     */
    fun indexCell(lat: Double, lon: Double, cellDeg: Double): GeoOutcome<SphereCell> {
        val latOut = normalizeLatitude(lat)
        val lonOut = normalizeLongitude(lon)
        val cellOut = normalizeCellDegrees(cellDeg)
        if (latOut.state == GeoState.Invalid ||
            lonOut.state == GeoState.Invalid ||
            cellOut.state == GeoState.Invalid
        ) {
            return GeoOutcome(SphereCell(0, 0, GeoState.Invalid), GeoState.Invalid, "编号输入含非法项")
        }
        val row = floor((latOut.value - MIN_LAT) / cellOut.value).toInt()
        val col = floor((lonOut.value - MIN_LON) / cellOut.value).toInt()
        val state = if (latOut.state == GeoState.Clamped || lonOut.state == GeoState.Clamped) {
            GeoState.Clamped
        } else {
            GeoState.Assumed
        }
        return GeoOutcome(SphereCell(row, col, state), state, "网格编号完成")
    }

    /**
     * 边界夹取：把点位压到 [minLat, maxLat] × [minLon, maxLon] 盒内。
     *
     * 盒参数含非数值或上下限颠倒判 Invalid，兜底角 (0,0)；点位被压出原值记 Clamped。
     */
    fun clampToBounds(
        lat: Double,
        lon: Double,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double,
    ): GeoOutcome<Pair<Double, Double>> {
        if (lat.isNaN() || lon.isNaN() || minLat.isNaN() || maxLat.isNaN() ||
            minLon.isNaN() || maxLon.isNaN()
        ) {
            return GeoOutcome(Pair(0.0, 0.0), GeoState.Invalid, "夹取输入含非数值")
        }
        if (minLat > maxLat || minLon > maxLon) {
            return GeoOutcome(Pair(0.0, 0.0), GeoState.Invalid, "边界盒上下限颠倒")
        }
        val cLat = min(maxLat, max(minLat, lat))
        val cLon = min(maxLon, max(minLon, lon))
        val clamped = cLat != lat || cLon != lon
        val state = if (clamped) GeoState.Clamped else GeoState.Assumed
        return GeoOutcome(Pair(cLat, cLon), state, "边界夹取完成")
    }
}
