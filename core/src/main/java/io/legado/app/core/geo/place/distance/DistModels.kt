package io.legado.app.core.geo.place.distance

/**
 * 距离（distance）子包纯数据模型：球面坐标、距离单位、钳制回执与封闭查询结论。
 *
 * 为什么单列模型件：钳制 / 球面公式 / 门面分件后，单测可直接构造坐标断言钳制边界与
 * 单位换算。本包类型 FQN 落在 `core.geo.place.distance` 下，与既有
 * `core.campaign.CampaignModeArbiter.GeoCoord`、`core.campaign.GeoPolygon.LatLng`、
 * `core.port.VisionPort.GeoPoint`、`core.layers.PhenologyLineGeometry.GeoPoint`、
 * `core.globe.MapLabelPlacement.GeoPoint` 等坐标裸名隔离。
 */

/**
 * 球面坐标（度制纬度 / 经度，只读）。
 *
 * @param latDeg 纬度，有效区间 [-90, 90]；非法值由 [CoordClamp] 钳制，本数据类不校验。
 * @param lngDeg 经度，有效区间 [-180, 180]；非法值由 [CoordClamp] 钳制。
 */
data class SphereCoord(
    val latDeg: Double,
    val lngDeg: Double,
)

/**
 * 距离输出单位：公里（公制）与里（市制）。
 *
 * 为什么不用既有 UnitKind 裸名：`core.compute.LineBreakPolicy.UnitKind`、
 * `core.a11y.focus.FocusUnitPlanner.UnitKind` 已占该裸名，本件按 FQN 隔离另立枚举。
 */
enum class DistanceUnit {
    /** 公里（km），球面距离公式的原生量纲。 */
    KILOMETER,

    /** 里（市里）：1 里 = 0.5 公里，换算在门面件统一完成。 */
    LI,
}

/**
 * 钳制回执：钳制后的坐标 + 是否越界被夹 + 非有限值兜底原因。
 *
 * @param coord 钳制结果坐标；[invalidReason] 非空时兜底到原点 (0, 0)。
 * @param wasClamped true 表示原坐标有分量越界并被夹回有效区间。
 * @param invalidReason 非有限值（NaN / ∞）兜底原因；null 表示输入有限。
 */
data class ClampedCoord(
    val coord: SphereCoord,
    val wasClamped: Boolean,
    val invalidReason: String?,
)

/**
 * 距离封闭结论：有效距离 / 输入非法；禁 null 兜底。
 */
sealed interface DistQuery {

    /** 有效距离：[km] 为公里值，单位换算由门面按 [DistanceUnit] 完成。 */
    data class Ok(val km: Double) : DistQuery

    /** 输入非法：两点坐标均非有限值，无法构成球面距离；[reason] 留痕。 */
    data class Invalid(val reason: String) : DistQuery
}
