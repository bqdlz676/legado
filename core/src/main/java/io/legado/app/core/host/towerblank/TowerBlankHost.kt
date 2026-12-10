package io.legado.app.core.host.towerblank

import kotlin.math.hypot

/**
 * 退化输入安全兜底宿主。
 * 口径：空折线、单段、退化零长、坐标全 NaN、极多段、极短六种输入各返回确定对象，
 * 不返回 null，不抛异常；所有几何量在兜底路径上归零。
 */
object TowerBlankHost {

    /** 错误码 0：正常折线，几何量可信。 */
    const val ERR_OK = 0

    /** 错误码 1：空折线，无任何墙段。 */
    const val ERR_EMPTY = 1

    /** 错误码 2：单点，构不成线段。 */
    const val ERR_SINGLE = 2

    /** 错误码 3：退化零长，所有点重合。 */
    const val ERR_ZERO_LENGTH = 3

    /** 错误码 4：坐标含 NaN，几何量无法定义。 */
    const val ERR_ALL_NAN = 4

    /** 错误码 5：段数超上限，极多段场景。 */
    const val ERR_OVERFLOW = 5

    /** 错误码 6：总长极短，低于退化阈值。 */
    const val ERR_TOO_SHORT = 6

    /** 单点是否为非有限点：x 或 y 任一为 NaN 或 ±∞ 即算；Inf 进坐标差与围合度除法会产 NaN，须一并挡下。 */
    private fun isNaNPoint(p: TowerBlankPoint): Boolean = !p.x.isFinite() || !p.y.isFinite()

    /** 是否存在 NaN 坐标：含部分 NaN 与全 NaN 同档兜底，避免分段距离出 NaN。 */
    fun hasAnyNaN(points: List<TowerBlankPoint>): Boolean = points.any { isNaNPoint(it) }

    /**
     * 原始总长：遇 NaN 点跳过该段，不把 NaN 累加进长度。
     * 适用条件：分类前的探测计算，正常路径上坐标已确认有限。
     */
    private fun rawLength(points: List<TowerBlankPoint>): Double {
        var sum = 0.0
        for (i in 1 until points.size) {
            val a = points[i - 1]
            val b = points[i]
            if (isNaNPoint(a) || isNaNPoint(b)) continue
            sum += hypot(b.x - a.x, b.y - a.y)
        }
        return sum
    }

    /**
     * 安全转折数：正常路径上相邻向量方向变化超过小阈值计一次转折；
     * 退化路径不调用本方法，统一由兜底结果记 0。
     */
    private fun safeTurns(points: List<TowerBlankPoint>): Int {
        if (points.size < 3) return 0
        var count = 0
        for (i in 1 until points.size - 1) {
            val ax = points[i].x - points[i - 1].x
            val ay = points[i].y - points[i - 1].y
            val bx = points[i + 1].x - points[i].x
            val by = points[i + 1].y - points[i].y
            val cross = ax * by - ay * bx
            if (kotlin.math.abs(cross) > 1.0e-9) count += 1
        }
        return count
    }

    /**
     * 安全围合度：1 - 首尾间距 / 总长，截断 [0,1]。
     * 总长为零时返回 0.0，杜绝除零；NaN 输入在分类阶段已被拦截。
     */
    private fun safeClosure(points: List<TowerBlankPoint>, length: Double): Double {
        if (points.size < 2 || length <= 0.0) return 0.0
        val gap = hypot(points.last().x - points.first().x, points.last().y - points.first().y)
        var ratio = 1.0 - gap / length
        if (ratio < 0.0) ratio = 0.0
        if (ratio > 1.0) ratio = 1.0
        return ratio
    }

    /**
     * 分类主入口。
     * 分类顺序写死：空 → 单点 → NaN → 超量 → 零长 → 极短 → 正常；
     * 前一档命中即返回，保证类别互斥、结果可复现。
     */
    fun classify(points: List<TowerBlankPoint>): BlankCategory {
        if (points.isEmpty()) return BlankCategory.EMPTY
        if (points.size == 1) return BlankCategory.SINGLE
        if (hasAnyNaN(points)) return BlankCategory.ALL_NAN
        if (points.size > OVERFLOW_LIMIT) return BlankCategory.OVERFLOW
        val len = rawLength(points)
        if (len <= 0.0) return BlankCategory.ZERO_LENGTH
        if (len < SHORT_EPS) return BlankCategory.TOO_SHORT
        return BlankCategory.NORMAL
    }

    /** 类别对应错误码：与分类顺序一一绑定。 */
    fun errorCodeOf(category: BlankCategory): Int = when (category) {
        BlankCategory.NORMAL -> ERR_OK
        BlankCategory.EMPTY -> ERR_EMPTY
        BlankCategory.SINGLE -> ERR_SINGLE
        BlankCategory.ZERO_LENGTH -> ERR_ZERO_LENGTH
        BlankCategory.ALL_NAN -> ERR_ALL_NAN
        BlankCategory.OVERFLOW -> ERR_OVERFLOW
        BlankCategory.TOO_SHORT -> ERR_TOO_SHORT
    }

    /** 兜底手段注记：标明退化场景用了哪条零值路径，供排查空态来源。 */
    fun fallbackFor(category: BlankCategory): String = when (category) {
        BlankCategory.NORMAL -> "无兜底，原始折线直接计算"
        BlankCategory.EMPTY -> "空折线补零值结果"
        BlankCategory.SINGLE -> "单点补零段结果"
        BlankCategory.ZERO_LENGTH -> "零长重合点补零围合"
        BlankCategory.ALL_NAN -> "NaN 坐标拦截后归零"
        BlankCategory.OVERFLOW -> "极多段截断后归零"
        BlankCategory.TOO_SHORT -> "极短折线按退化归零"
    }

    /** 是否退化类别：非 NORMAL 即走了兜底路径，供 Stats 汇总分类。 */
    fun isDegenerate(category: BlankCategory): Boolean = category != BlankCategory.NORMAL

    /** 是否正常类别：与 isDegenerate 互补。 */
    fun isNormal(category: BlankCategory): Boolean = category == BlankCategory.NORMAL

    /** 类别汉文注记：与枚举名一一对应，供落榜标注退化来源。 */
    fun categoryLabel(category: BlankCategory): String = when (category) {
        BlankCategory.NORMAL -> "正常"
        BlankCategory.EMPTY -> "空折线"
        BlankCategory.SINGLE -> "单点"
        BlankCategory.ZERO_LENGTH -> "零长重合"
        BlankCategory.ALL_NAN -> "坐标 NaN"
        BlankCategory.OVERFLOW -> "极多段"
        BlankCategory.TOO_SHORT -> "极短折线"
    }

    /** 对外暴露安全转折数：内部走安全分析入口，退化路径结果恒为 0。 */
    fun safeTurnCount(points: List<TowerBlankPoint>): Int = safeAnalyze(points).safeTurns

    /** 对外暴露安全总长：退化路径恒为 0，不回传 NaN。 */
    fun safeLengthOf(points: List<TowerBlankPoint>): Double = safeAnalyze(points).safeLength

    /** 错误码反查类别：与 errorCodeOf 双向绑定，未知码回落空类。 */
    fun categoryOfCode(code: Int): BlankCategory = when (code) {
        ERR_OK -> BlankCategory.NORMAL
        ERR_EMPTY -> BlankCategory.EMPTY
        ERR_SINGLE -> BlankCategory.SINGLE
        ERR_ZERO_LENGTH -> BlankCategory.ZERO_LENGTH
        ERR_ALL_NAN -> BlankCategory.ALL_NAN
        ERR_OVERFLOW -> BlankCategory.OVERFLOW
        ERR_TOO_SHORT -> BlankCategory.TOO_SHORT
        else -> BlankCategory.EMPTY
    }

    /** 首尾间距（安全版）：任一端点含 NaN 时返回 0.0，不回传 NaN。 */
    fun safeGap(points: List<TowerBlankPoint>): Double {
        if (points.size < 2) return 0.0
        val first = points.first()
        val last = points.last()
        if (isNaNPoint(first) || isNaNPoint(last)) return 0.0
        return hypot(last.x - first.x, last.y - first.y)
    }

    /** 原始点数：原样带回，供复核分类阈值是否被触发。 */
    fun pointCount(points: List<TowerBlankPoint>): Int = points.size

    /** 兜底零值结果工厂：退化类别统一走这里归零，避免各处手写零值字段。 */
    private fun zeroOutcome(category: BlankCategory, count: Int): BlankOutcome = BlankOutcome(
        category = category,
        safeLength = 0.0,
        safeTurns = 0,
        closure = 0.0,
        fallbackUsed = fallbackFor(category),
        errorCode = errorCodeOf(category),
        pointCount = count
    )

    /** 结果中文注记：类别、点数、兜底手段一行汇总。 */
    fun describeOutcome(outcome: BlankOutcome): String =
        "%s · 点数 %d · 兜底 %s".format(
            outcome.category.name,
            outcome.pointCount,
            outcome.fallbackUsed
        )

    /**
     * 安全分析主入口：任何输入都返回非空确定对象。
     * 正常路径走几何计算，退化路径全部归零并标注兜底手段；幂等，同输入结果一致。
     */
    fun safeAnalyze(points: List<TowerBlankPoint>): BlankOutcome {
        val category = classify(points)
        val code = errorCodeOf(category)
        val fallback = fallbackFor(category)
        if (category == BlankCategory.NORMAL) {
            val len = rawLength(points)
            return BlankOutcome(
                category = category,
                safeLength = len,
                safeTurns = safeTurns(points),
                closure = safeClosure(points, len),
                fallbackUsed = fallback,
                errorCode = code,
                pointCount = points.size
            )
        }
        return zeroOutcome(category, points.size)
    }
}
