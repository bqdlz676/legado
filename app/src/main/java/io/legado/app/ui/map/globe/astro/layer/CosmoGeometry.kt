package io.legado.app.ui.map.globe.astro.layer

import io.legado.app.ui.map.globe.astro.cosmo.CosmoParams
import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import io.legado.app.ui.map.globe.astro.cosmo.Wuxing
import io.legado.app.ui.map.globe.geo.Geo
import io.legado.app.ui.map.globe.math.Vec3

/**
 * N-020 国学宇宙观层 · 道相图层纯函数几何（纯 JVM，可直接进单测；不碰 Canvas / Android 框架）。
 *
 * 出处：切片-27 冲突 14（203–207 行，节气盘连续 vs 吸附）、冲突 15（209–213 行，五方锚点几何）、
 * 冲突 16（215–219 行，物候锋线实现层）、§4.2（279–291 行，尺寸常量）、T1（418–425 行，中国区盒）。
 * 口径：全部函数幂等、非有限输入回落保底值不抛异常；几何计算与绘制着色分离，
 * 渲染层只读本对象算出的标量 / 向量，不在这里分配逐帧列表之外的对象。
 * 适用条件：[CosmoLayer] 合并绘制与节气盘 / 卦条挂件共用本文件；不新增独立 draw pass（冲突 3）。
 */
object CosmoGeometry {

    /** 回归线纬度对（南纬在前）：±23.44° 历算倾角；视觉 23.5° 双轨口径由模型矩阵施加（冲突 5 第 3 条）。 */
    fun tropicLatitudes(): Pair<Double, Double> =
        -CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG to CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG

    /**
     * 直射点纬度 = 直射赤纬；钳制在回归线带内，防止低精度公式越界画到极圈。
     * 与 `CosmoState.declinationDeg` 同向量（判据「天地一条线」只约束两侧读同一赤纬，冲突 1）。
     */
    fun subSolarLatitude(declinationDeg: Double): Double =
        declinationDeg.coerceIn(
            -CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG,
            CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG,
        )

    /**
     * 直射点经纬度：纬度取赤纬，经度跨 180° 经线时归一到 (-180, 180]。
     * 经度分量由 `Sun.direction(utcMillis)` 反解（同一太阳方向向量，冲突 1 第 1 条），本函数只做钳制。
     */
    fun subSolarLatLng(declinationDeg: Double, subsolarLngDeg: Double): Pair<Double, Double> =
        subSolarLatitude(declinationDeg) to Geo.wrapLng(subsolarLngDeg)

    /** 经纬度 → 单位球面方向（模型空间；地轴倾斜由渲染模型矩阵统一施加，这里不掺，对齐 [Geo.direction] 口径）。 */
    fun anchorDirection(latDeg: Double, lngDeg: Double): Vec3 = Geo.direction(latDeg, lngDeg)

    /** 五方锚点投影列表（与 [Wuxing.ANCHORS] 同序；T1 第 3 条坐标逐字）。 */
    fun anchorDirections(): List<Vec3> =
        Wuxing.ANCHORS.map { Geo.direction(it.lat, it.lng) }

    /**
     * 物候锋线纬度：随直射赤纬平移，钳在回归线带内；雪线不画线，走既有积雪阈值着色（冲突 16 第 1 条）。
     * 一期只画 1 条锋线并入既有线框 Path，不新建 shader / 纹理 / 位图（冲突 16 第 1 条）。
     */
    fun houLineLatitude(declinationDeg: Double): Double = subSolarLatitude(declinationDeg)

    /**
     * 物候锋线端点：同一条纬向锋线，东西跨 ±180° 经线；两端纬度都在回归线带内（T1 单测锚点同口径）。
     * 返回值顺序：西端 (lat, lng=-180)、东端 (lat, lng=180)。
     */
    fun houLineEndpoints(declinationDeg: Double): Pair<Pair<Double, Double>, Pair<Double, Double>> {
        val lat = houLineLatitude(declinationDeg)
        return (lat to -180.0) to (lat to 180.0)
    }

    /**
     * 节气盘指针角（度，0° = 盘顶 = 夏至黄经 90°，顺时针计量）。
     * 与 [dialDegToLongitude] 互为逆映射；非有限输入归一到 0°，不抛异常。
     */
    fun longitudeToDialDeg(solarLongitudeDeg: Double): Double {
        val lon = Jieqi.normalizeDeg(solarLongitudeDeg)
        return (((lon - 90.0) % 360.0) + 360.0) % 360.0
    }

    /** 指针角 → 太阳视黄经（度，归一到 [0, 360)）；[longitudeToDialDeg] 的逆函数。 */
    fun dialDegToLongitude(dialDeg: Double): Double =
        Jieqi.normalizeDeg(Jieqi.normalizeDeg(dialDeg) + 90.0)

    /**
     * 吸附最近节气刻度（冲突 14 第 1 条）：拖拽过程连续走黄经 / 指针角，不吸附；
     * 松手离散落点才调本函数。锚角等差 15°，正好中点按向上锚角归并（与 [Jieqi.jieqiAt] 同一判据）。
     */
    fun snapToJieqi(solarLongitudeDeg: Double): Jieqi.Jieqi =
        Jieqi.jieqiAt(solarLongitudeDeg)

    /**
     * 指针在竖轴上的位置：0 = 盘顶（夏至，赤纬 +23.44），1 = 盘底（冬至，赤纬 -23.44），二分落 0.5。
     * 卦条连续推进读数复用同一归一化口径；结果钳 [0,1]，幂等。
     */
    fun dialVerticalFraction(declinationDeg: Double): Float {
        val tilt = CosmoParams.AXIAL_TILT_ASTRONOMICAL_DEG
        val d = subSolarLatitude(declinationDeg)
        return ((tilt - d) / (2.0 * tilt)).coerceIn(0.0, 1.0).toFloat()
    }

    /** 球面方向 → 经纬度（[Geo.direction] 的逆映射；层内坐标自检用）。 */
    fun latLngOf(dir: Vec3): Pair<Double, Double> = Geo.latLng(dir.normalize())
}
