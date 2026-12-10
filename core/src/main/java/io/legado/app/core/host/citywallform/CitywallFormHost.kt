package io.legado.app.core.host.citywallform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * 城垣围合度计算宿主。
 * 口径：输入墙段折线（含由向量推算的转折角），输出总长、转折数、围合度；
 * 任何越界或退化输入都返回带错误码的确定对象，不抛异常。
 */
object CitywallFormHost {

    /** 错误码 0：计算成功，结果字段可信。 */
    const val ERR_OK = 0

    /** 错误码 1：点数不足，两点才能成一段墙，少于两点谈不上折线。 */
    const val ERR_TOO_FEW_POINTS = 1

    /** 错误码 2：坐标含 NaN 或超出合法区间，几何量无法定义。 */
    const val ERR_COORD_INVALID = 2

    /** 错误码 3：全长退化零长，围合度分母为零，必须单独兜底。 */
    const val ERR_DEGENERATE = 3

    /**
     * 单点坐标校验。
     * 适用条件：所有进入几何计算的点都先过这道闸；NaN 与越界同档处理，
     * 因为二者都会让 hypot / atan2 产生无意义结果。
     */
    fun isValidPoint(p: CitywallFormPoint): Boolean {
        if (p.x.isNaN() || p.y.isNaN()) return false
        if (p.x < CITYWALL_FORM_COORD_MIN || p.x > CITYWALL_FORM_COORD_MAX) return false
        if (p.y < CITYWALL_FORM_COORD_MIN || p.y > CITYWALL_FORM_COORD_MAX) return false
        return true
    }

    /** 单段欧氏距离： hypot 直接给平方根，避免手写 sqrt 漏平方。 */
    private fun segmentLength(a: CitywallFormPoint, b: CitywallFormPoint): Double =
        hypot(b.x - a.x, b.y - a.y)

    /**
     * 相邻墙段在节点处的有向夹角（弧度）。
     * 为什么取夹角绝对值并折叠到 [0, PI]：左转右转只影响形制不影响转折计数，
     * 夹角超过阈值即视为一处城垣折角；超过 PI 的补角由对称关系折回。
     */
    private fun turnAngle(
        prevA: CitywallFormPoint,
        joint: CitywallFormPoint,
        nextB: CitywallFormPoint
    ): Double {
        val ax = joint.x - prevA.x
        val ay = joint.y - prevA.y
        val bx = nextB.x - joint.x
        val by = nextB.y - joint.y
        val angleA = atan2(ay, ax)
        val angleB = atan2(by, bx)
        var delta = abs(angleB - angleA)
        if (delta > PI) delta = 2.0 * PI - delta
        return delta
    }

    /**
     * 折线总长：逐段欧氏距离求和。
     * 适用条件：点数不少于 2；不足时返回 0.0，不调用 hypot 避免空窗。
     */
    fun totalLength(points: List<CitywallFormPoint>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until points.size) {
            sum += segmentLength(points[i - 1], points[i])
        }
        return sum
    }

    /**
     * 转折数：只统计内部节点，端点不参与。
     * 适用条件：点数不少于 3；两点成线天然无折角，直接返回 0。
     */
    fun turnCount(points: List<CitywallFormPoint>): Int {
        if (points.size < 3) return 0
        var count = 0
        for (i in 1 until points.size - 1) {
            val angle = turnAngle(points[i - 1], points[i], points[i + 1])
            if (angle > CITYWALL_FORM_TURN_EPS) count += 1
        }
        return count
    }

    /**
     * 围合度：1 - 首尾间距 / 总长，截断到 [0,1]。
     * 为什么这样算：首尾间距相对总长越小，折线越接近闭合；总长退化时返回 0.0，
     * 杜绝除零。截断是因为折线自交等情形理论上可能出现负比值，注记口径只认 [0,1]。
     */
    fun closureRatio(points: List<CitywallFormPoint>): Double {
        if (points.size < 2) return 0.0
        val len = totalLength(points)
        if (len <= CITYWALL_FORM_DEGEN_EPS) return 0.0
        val gap = segmentLength(points.first(), points.last())
        var ratio = 1.0 - gap / len
        if (ratio < 0.0) ratio = 0.0
        if (ratio > 1.0) ratio = 1.0
        return ratio
    }

    /**
     * 主入口：一次性给出总长、转折数、围合度。
     * 错误分级：先查点数，再查坐标，最后查退化长度；幂等，同输入多次调用结果一致。
     */
    fun analyze(points: List<CitywallFormPoint>): CitywallFormResult {
        if (points.size < 2) {
            return CitywallFormResult(0.0, 0, 0.0, 0, ERR_TOO_FEW_POINTS)
        }
        for (p in points) {
            if (!isValidPoint(p)) {
                return CitywallFormResult(0.0, 0, 0.0, points.size - 1, ERR_COORD_INVALID)
            }
        }
        val len = totalLength(points)
        if (len <= CITYWALL_FORM_DEGEN_EPS) {
            return CitywallFormResult(0.0, 0, 0.0, points.size - 1, ERR_DEGENERATE)
        }
        return CitywallFormResult(len, turnCount(points), closureRatio(points), points.size - 1, ERR_OK)
    }

    /**
     * 墙段列表入口：把相邻段首尾相接还原成点列再交主入口。
     * 适用条件：段间起讫点由调用方保证衔接；本方法只做展平，不修补错位。
     */
    fun analyzeSegments(segments: List<CitywallFormSegment>): CitywallFormResult {
        if (segments.isEmpty()) {
            return CitywallFormResult(0.0, 0, 0.0, 0, ERR_TOO_FEW_POINTS)
        }
        val points = ArrayList<CitywallFormPoint>()
        points.add(segments.first().start)
        for (seg in segments) points.add(seg.end)
        return analyze(points)
    }

    /**
     * 各内部节点夹角序列：端点不参与转折，序列长度为点数减二。
     * 适用条件：供 Stats 层统计转角分布，阈值过滤仍由转折数口径负责。
     */
    fun jointAngles(points: List<CitywallFormPoint>): List<Double> {
        if (points.size < 3) return emptyList()
        val out = ArrayList<Double>()
        for (i in 1 until points.size - 1) {
            out.add(turnAngle(points[i - 1], points[i], points[i + 1]))
        }
        return out
    }

    /** 最长墙段长度；不足两段返回 0.0，不做异常兜底之外的特殊处理。 */
    fun longestSegment(points: List<CitywallFormPoint>): Double {
        if (points.size < 2) return 0.0
        var max = 0.0
        for (i in 1 until points.size) {
            val len = segmentLength(points[i - 1], points[i])
            if (len > max) max = len
        }
        return max
    }

    /** 均段长度：总长除以段数；段数为零返回 0.0，杜绝除零。 */
    fun averageSegmentLength(points: List<CitywallFormPoint>): Double {
        if (points.size < 2) return 0.0
        return totalLength(points) / (points.size - 1)
    }

    /**
     * 外接范围：先过滤非法坐标再取极值；全部非法时返回全零范围。
     * 适用条件：只描述占地尺度，不参与围合度判定。
     */
    fun extent(points: List<CitywallFormPoint>): CitywallFormExtent {
        val valid = points.filter { isValidPoint(it) }
        if (valid.isEmpty()) return CitywallFormExtent(0.0, 0.0, 0.0, 0.0)
        return CitywallFormExtent(
            valid.minOf { it.x },
            valid.maxOf { it.x },
            valid.minOf { it.y },
            valid.maxOf { it.y }
        )
    }

    /** 是否闭合：首尾间距不超过退化阈值即视为城圈闭合。 */
    fun isClosed(points: List<CitywallFormPoint>): Boolean {
        if (points.size < 2) return false
        return segmentLength(points.first(), points.last()) <= CITYWALL_FORM_DEGEN_EPS
    }

    /**
     * 多边形面积（鞋带公式）：开放折线按首尾相连处理。
     * 为什么面积只作参考口径：开放折线补边后的面积不代表真实围合，
     * 注记时需配合围合度一并解读；点数不足返回 0.0。
     */
    fun polygonArea(points: List<CitywallFormPoint>): Double {
        if (points.size < 3) return 0.0
        var sum = 0.0
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) / 2.0
    }

    /** 结果中文落榜注记：总长、转折、围合度与错误码一行汇总。 */
    fun describeResult(r: CitywallFormResult): String =
        "总长 %.2f · 转折 %d · 围合 %.2f · %s".format(
            r.totalLength,
            r.turnCount,
            r.closureRatio,
            describeErrorCode(r.errorCode)
        )

    /** 错误码中文注记：供城郭形制落榜与测试断言引用，避免各处自造措辞。 */
    fun describeErrorCode(code: Int): String = when (code) {
        ERR_OK -> "正常"
        ERR_TOO_FEW_POINTS -> "点数不足两段成线"
        ERR_COORD_INVALID -> "坐标含 NaN 或越界"
        ERR_DEGENERATE -> "全长退化零长"
        else -> "未知错误码"
    }
}
