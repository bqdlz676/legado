package io.legado.app.core.host.duneblank

import kotlin.math.abs

// 退化清洗宿主：把空序列、单点、退化线、全 NaN、极大、极小六类输入都归一成确定结果。
// 铁律：任何分支都返回 DuneBlankOutcome，不返回 null，不向上抛异常；
// 调用方拿到 fallback 中心即可画兜底标记，不会卡在空态。
class DuneBlankHost {

    /** 归一化入口：按固定顺序判别六类退化情形，任何输入都回确定 Outcome，调用方不必逐分支判 null。 */
    fun normalize(points: List<DuneBlankPoint>): DuneBlankOutcome {
        // 情形一：空序列。直接给零值中心，note 说明无采样。
        if (points.isEmpty()) {
            return DuneBlankOutcome(
                case = DuneBlankCase.EMPTY,
                pointCount = 0,
                hasValidPoint = false,
                fallbackLat = 0.0,
                fallbackLon = 0.0,
                note = "序列为空，无采样点"
            )
        }

        // 先筛出有限值点；NaN 与无穷都进不了后续几何判断。
        val finite = points.filter { isFinite(it.lat) && isFinite(it.lon) }

        // 情形四：坐标全 NaN/无穷。没有任何可算点，中心退化为原点。
        if (finite.isEmpty()) {
            return DuneBlankOutcome(
                case = DuneBlankCase.ALL_NAN,
                pointCount = points.size,
                hasValidPoint = false,
                fallbackLat = 0.0,
                fallbackLon = 0.0,
                note = "全部坐标非有限值（NaN 或无穷）"
            )
        }

        val center = meanOf(finite)

        // 情形五：数值极大。任一坐标超过量级阈值即判极大，防止后续平方溢出。
        val hasHuge = finite.any { abs(it.lat) > HUGE_ABS || abs(it.lon) > HUGE_ABS }
        if (hasHuge) {
            return DuneBlankOutcome(
                case = DuneBlankCase.HUGE,
                pointCount = finite.size,
                hasValidPoint = true,
                fallbackLat = center.first,
                fallbackLon = center.second,
                note = "存在量级极大的坐标，需上游截断或换投影"
            )
        }

        // 情形六：数值极小。所有坐标都贴近零点，属于测量噪声级，不构成真实轮廓。
        val allTiny = finite.all { abs(it.lat) < TINY_ABS && abs(it.lon) < TINY_ABS }
        if (allTiny) {
            return DuneBlankOutcome(
                case = DuneBlankCase.TINY,
                pointCount = finite.size,
                hasValidPoint = true,
                fallbackLat = center.first,
                fallbackLon = center.second,
                note = "坐标全部极小，疑为未标定的零值占位"
            )
        }

        val distinct = finite.distinct()

        // 情形二：去重后只剩一个点，轮廓退化为孤点。
        if (distinct.size == 1) {
            val p = distinct.first()
            return DuneBlankOutcome(
                case = DuneBlankCase.SINGLE_POINT,
                pointCount = points.size,
                hasValidPoint = true,
                fallbackLat = p.lat,
                fallbackLon = p.lon,
                note = "去重后仅一个有效点"
            )
        }

        // 情形三：多点但共线，面积极端退化，按线处理。
        if (isCollinear(distinct)) {
            return DuneBlankOutcome(
                case = DuneBlankCase.DEGENERATE_LINE,
                pointCount = points.size,
                hasValidPoint = true,
                fallbackLat = center.first,
                fallbackLon = center.second,
                note = "多点共线，无法构成面轮廓"
            )
        }

        // 正常轮廓：返回均值中心，hasValidPoint 置真。
        return DuneBlankOutcome(
            case = DuneBlankCase.NORMAL,
            pointCount = points.size,
            hasValidPoint = true,
            fallbackLat = center.first,
            fallbackLon = center.second,
            note = "有效轮廓"
        )
    }

    // 有限值判断：isNaN 与 isInfinite 都排除；不用 !isFinite 以便日志区分。
    private fun isFinite(v: Double): Boolean {
        return !v.isNaN() && !v.isInfinite()
    }

    // 有限点均值；finite 非空才调用，避免除零。
    private fun meanOf(pts: List<DuneBlankPoint>): Pair<Double, Double> {
        var latSum = 0.0
        var lonSum = 0.0
        for (p in pts) {
            latSum += p.lat
            lonSum += p.lon
        }
        return Pair(latSum / pts.size, lonSum / pts.size)
    }

    // 共线判定：取前两点作基向量，其余点相对起点的叉积若都近零即共线。
    // 叉积 = (b−a) × (p−a)；阈值取平面度数的极小量，规避浮点噪声。
    private fun isCollinear(pts: List<DuneBlankPoint>): Boolean {
        val a = pts[0]
        val b = pts[1]
        val baseLat = b.lat - a.lat
        val baseLon = b.lon - a.lon
        for (index in 2 until pts.size) {
            val p = pts[index]
            val cross = baseLon * (p.lat - a.lat) - baseLat * (p.lon - a.lon)
            if (abs(cross) > COLLINEAR_EPS) {
                return false
            }
        }
        return true
    }

    /** 单值有效性判断：有限且落在球面经纬度范围内；录入层据此即时提示越界点，不必等到整批归一化。 */
    fun isValidPoint(point: DuneBlankPoint): Boolean {
        return isFinite(point.lat) && isFinite(point.lon) &&
            point.lat in -90.0..90.0 && point.lon in -180.0..180.0
    }

    // 批次归一化：逐条走同一套判定，结果顺序与输入一致；单条失败也不会中断整批。
    fun normalizeBatch(points: List<List<DuneBlankPoint>>): List<DuneBlankOutcome> {
        return points.map { normalize(it) }
    }

    /** 两兜底中心的平面距离（度）：判断退化点是否挤在同一位置；用平面距离是因为退化样本本就不做球面测距。 */
    fun centerDistance(a: DuneBlankOutcome, b: DuneBlankOutcome): Double {
        val dLat = a.fallbackLat - b.fallbackLat
        val dLon = a.fallbackLon - b.fallbackLon
        return kotlin.math.sqrt(dLat * dLat + dLon * dLon)
    }

    // 是否为可渲染轮廓：只有 NORMAL 才参与面绘制，其余情形由注记层打兜底标记。
    fun isRenderable(outcome: DuneBlankOutcome): Boolean {
        return outcome.case == DuneBlankCase.NORMAL
    }

    // 退化类型的中文标签；集中在宿主层，避免 UI 层再拼枚举文案。
    fun caseLabel(outcome: DuneBlankOutcome): String {
        return outcome.case.label
    }

    companion object {
        // 极大阈值：1e15 度已远超球面范围，属于上游串字段或量纲错误。
        private const val HUGE_ABS = 1e15
        // 极小阈值：1e-9 度约毫米级，视为零值占位。
        private const val TINY_ABS = 1e-9
        // 共线叉积阈值：平方度量级，略高于浮点误差。
        private const val COLLINEAR_EPS = 1e-12
    }
}
