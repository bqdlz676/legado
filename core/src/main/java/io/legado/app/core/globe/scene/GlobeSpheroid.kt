package io.legado.app.core.globe.scene

import io.legado.app.core.globe.GlobeProjection
import io.legado.app.core.globe.GlobeVec3

/**
 * 经纬度 + 海拔（米）快照（不可变）；纬度北正南负，经度东经正西经负。
 */
data class SpheroidLatLngAlt(
    val latDeg: Double,
    val lngDeg: Double,
    val altitudeM: Double,
)

/**
 * 地球球面坐标换算内核（纯 JVM，不画图、不读盘、不联网）。
 *
 * ## 定位
 *
 * 把三条消费路径——地形径向位移、卫星球外摆高、地平线弧——统一到同一个球心原点、
 * 同一个半径、同一套单位向量约定。单位向量只借 [GlobeProjection.direction]，本件不另立
 * 轴系；半径口径单一来源 [R_EARTH_KM]，下游任何一件都不许再抄一份地球常数。
 *
 * ## 半径口径：为什么用球平均半径 6371.0 km 而不是 WGS84 长半轴 6378.137 km
 *
 * 本层是展示球面：地形隆起、卫星摆高、地平弧都贴同一个抽象球，渲染一致性优先于测绘
 * 精度。WGS84 扁率（约 1/298.257）只让两极 / 赤道半径差约 21 km，而消费方不做大地
 * 测量反算；引入椭球长短半轴只会让三条路径的半径口径互相漂移。测绘级椭球坐标反解归
 * 地理信息层，不在本件。
 *
 * ## 坐标约定（逐字对齐 [GlobeProjection]，不另立轴系）
 *
 * 球心在原点；Y 轴过两极（北极 +Y）；经度 0 指向 +Z，东经绕 +Y 右手系，赤道东经 90°
 * 落 +X。方向向量由 [GlobeProjection.direction] 产出；本件只乘半径，不改分量。
 */
object GlobeSpheroid {

    /** 地球半径 km：单一来源对齐 [GlobeProjection.EARTH_RADIUS_KM]，别名引用不抄第二份数值。 */
    const val R_EARTH_KM: Double = GlobeProjection.EARTH_RADIUS_KM

    /** 米 ↔ km 换算常数：海拔入参走米制，几何半径走 km，接缝处一次性换算。 */
    private const val M_PER_KM: Double = 1000.0

    /** 零向量兜底长度平方阈值：低于它视为球心零向量，反解不再开方。 */
    private const val ORIGIN_EPS: Double = 1e-18

    /**
     * 经纬度 + 海拔（米）→ 地心笛卡尔向量（km）。
     *
     * 向量长度 = R⊕ + altitudeM/1000；方向走 [GlobeProjection.direction]（注意其形参
     * 次序是 lat 先、lng 后，本件对外签名 lon 先、lat 后，内部转交时顺序对齐）。
     * 非有限海拔钳到 0；坐标非法由 direction 自身兜底——极点无切线分量、经度回绕主支。
     */
    fun toCartesian(lon: Double, lat: Double, altitudeM: Double = 0.0): GlobeVec3 {
        val safeAlt = if (altitudeM.isFinite()) altitudeM.coerceAtLeast(0.0) else 0.0
        val radiusKm = R_EARTH_KM + safeAlt / M_PER_KM
        val dir = GlobeProjection.direction(lat, lon)
        return dir * radiusKm
    }

    /**
     * 地心笛卡尔向量（km）→ 经纬度 + 海拔（米）；[toCartesian] 的逆映射。
     *
     * 零向量返回赤道零点、海拔 0，不产 NaN；海拔 = 向量长度 − R⊕，可为负（地表以下），
     * 负值原样回传，是否裁剪由消费路径自己决定，本件不吞高程。
     */
    fun fromCartesian(point: GlobeVec3): SpheroidLatLngAlt {
        if (point.lengthSquared() < ORIGIN_EPS) {
            return SpheroidLatLngAlt(0.0, 0.0, 0.0)
        }
        val (lat, lng) = GlobeProjection.latLng(point)
        val altitudeM = (point.length - R_EARTH_KM) * M_PER_KM
        return SpheroidLatLngAlt(lat, lng, altitudeM)
    }
}
