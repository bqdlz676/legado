package io.legado.app.core.host.deltaform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

// 轮廓计算宿主：吃边界采样序列，吐面积、周长、紧凑度。
// 适用条件：采样点顺序沿轮廓同向（顺/逆时针均可，面积取绝对值）；
// 不适用于自相交多边形——自相交时鞋带公式给出的是净面积，注记层需另做拓扑检查。
class DeltaFormHost {

    // 主入口：先做结构与脏值校验，再算几何；任何一步失败都返回 Failure，不抛异常。
    // 为什么校验前置：把脏坐标挡在求和公式之外，避免 NaN/Inf 顺着面积周长静默扩散。
    fun analyze(sample: DeltaFormSample): DeltaFormResult {
        val pts = sample.points

        if (pts.isEmpty()) {
            return DeltaFormResult.Failure(DeltaFormError.E_EMPTY, "采样序列为空，无法构成轮廓")
        }
        if (pts.size < 3) {
            return DeltaFormResult.Failure(DeltaFormError.E_TOO_FEW, "采样点不足三个，构不成面")
        }

        // 逐点校验：脏坐标在进入几何公式前挡下，避免 NaN 顺着求和传播成静默错误。
        for (index in pts.indices) {
            val p = pts[index]
            if (p.lat.isNaN() || p.lon.isNaN()) {
                return DeltaFormResult.Failure(DeltaFormError.E_COORD_NAN, "第 $index 点坐标为 NaN")
            }
            if (p.lat.isInfinite() || p.lon.isInfinite()) {
                return DeltaFormResult.Failure(DeltaFormError.E_COORD_INF, "第 $index 点坐标为无穷大")
            }
            if (p.lat < LAT_MIN || p.lat > LAT_MAX || p.lon < LON_MIN || p.lon > LON_MAX) {
                return DeltaFormResult.Failure(DeltaFormError.E_RANGE, "第 $index 点经纬度越界")
            }
        }

        val ring = closeRing(pts, sample.closed)
        val area = shoelaceArea(ring)
        val perimeter = ringPerimeter(ring)

        // 共线、重合点的面积与周长会退化到零；单列一个错误码，便于注记层跳过这类样本。
        if (area <= DEGENERATE_EPS || perimeter <= DEGENERATE_EPS) {
            return DeltaFormResult.Failure(
                DeltaFormError.E_DEGENERATE,
                "轮廓退化：面积或周长接近零，无法计紧凑度"
            )
        }

        val compactness = compactnessOf(area, perimeter)
        val success = DeltaFormSuccess(
            pointCount = pts.size,
            areaDeg2 = area,
            perimeterDeg = perimeter,
            compactness = compactness
        )
        return DeltaFormResult.Success(success)
    }

    // 闭合环：首尾不重合时补回首点，使末点回连首点；手工闭合但首尾重合时原样保留。
    // 为什么补点而不是改公式：鞋带公式要求末点回连首点，统一成闭环后周长与面积口径一致。
    private fun closeRing(pts: List<DeltaGeoPoint>, closed: Boolean): List<DeltaGeoPoint> {
        val coincident = pts.first().lat == pts.last().lat && pts.first().lon == pts.last().lon
        if (coincident) return pts
        return pts + pts.first()
    }

    // 鞋带公式求有向面积再取绝对值。
    // 公式 A = 1/2 · |Σ (lon_i·lat_{i+1} − lon_{i+1}·lat_i)|；x 取经度、y 取纬度。
    private fun shoelaceArea(ring: List<DeltaGeoPoint>): Double {
        var cross = 0.0
        for (i in 0 until ring.size - 1) {
            val a = ring[i]
            val b = ring[i + 1]
            cross += a.lon * b.lat - b.lon * a.lat
        }
        return abs(cross) / 2.0
    }

    // 周长：平面欧氏分段长度求和。
    // 高纬大轮廓上经度方向会被压缩，这里接受相对误差；需要实测里程时换球面大圆距离。
    private fun ringPerimeter(ring: List<DeltaGeoPoint>): Double {
        var total = 0.0
        for (i in 0 until ring.size - 1) {
            val a = ring[i]
            val b = ring[i + 1]
            val dLat = a.lat - b.lat
            val dLon = a.lon - b.lon
            total += sqrt(dLat * dLat + dLon * dLon)
        }
        return total
    }

    // 紧凑度（等周比）：4πA / P²。标准圆等于 1，越扁越趋近 0。
    // 先钳到 [0,1]：浮点误差可能让结果微超 1，钳制后注记分档不会误判。
    private fun compactnessOf(area: Double, perimeter: Double): Double {
        val raw = 4.0 * PI * area / (perimeter * perimeter)
        return when {
            raw.isNaN() -> 0.0
            raw < 0.0 -> 0.0
            raw > 1.0 -> 1.0
            else -> raw
        }
    }

    // 外包矩形：返回纬度与经度的上下界，供注记层定视图范围；失败样本不调用本方法。
    // 为什么在 Host 内一次算好：渲染层直接取四界定位视图，不必再遍历一遍采样点。
    fun boundingBox(sample: DeltaFormSample): BoundingBox? {
        val pts = sample.points
        if (pts.isEmpty()) return null
        var latMin = Double.POSITIVE_INFINITY
        var latMax = Double.NEGATIVE_INFINITY
        var lonMin = Double.POSITIVE_INFINITY
        var lonMax = Double.NEGATIVE_INFINITY
        for (p in pts) {
            if (p.lat.isNaN() || p.lon.isNaN()) return null
            if (p.lat < latMin) latMin = p.lat
            if (p.lat > latMax) latMax = p.lat
            if (p.lon < lonMin) lonMin = p.lon
            if (p.lon > lonMax) lonMax = p.lon
        }
        return BoundingBox(latMin, latMax, lonMin, lonMax)
    }

    // 是否圆整：紧凑度达到圆整档阈值即视为圆轮廓，注记层据此选圆形标号。
    fun isRound(success: DeltaFormSuccess): Boolean {
        return success.compactness >= DeltaCompactBand.ROUND.lower
    }

    // 轮廓一句话描述：把面积、周长、紧凑度拼成中文短语，供侧栏摘要直接展示。
    // 为什么描述与判定分开：文案只拼展示串，分档仍由 compactness 决定，拼文案分支不反写结果。
    fun describe(success: DeltaFormSuccess): String {
        val band = DeltaCompactBand.of(success.compactness)
        return "面积 ${format(success.areaDeg2)} 平方度，周长 ${format(success.perimeterDeg)} 度，轮廓${band.label}"
    }

    private fun format(value: Double): String {
        return "%.3f".format(value)
    }

    // 外包矩形数据类：四边边界齐全，缺样本时宿主返回 null，不在此留空字段。
    data class BoundingBox(
        val latMin: Double,
        val latMax: Double,
        val lonMin: Double,
        val lonMax: Double
    )

    companion object {
        const val LAT_MIN = -90.0
        const val LAT_MAX = 90.0
        const val LON_MIN = -180.0
        const val LON_MAX = 180.0

        // 退化阈值：平方度/度小于该值视为零，规避浮点噪声把共线误判成微小面。
        private const val DEGENERATE_EPS = 1e-12
    }
}
