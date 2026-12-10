package io.legado.app.core.host.bamboowareform

/** 批量器形汇总模型：只统计通过校验的结果，非法条目单独计数不污染均值。 */
data class FormBatchSummary(
    /** 参与汇总的原始条目总数。 */
    val totalCount: Int,
    /** 校验通过条目数。 */
    val validCount: Int,
    /** 校验失败条目数。 */
    val invalidCount: Int,
    /** 全部通过条目的侧面积之和，平方厘米。 */
    val areaSum: Double,
    /** 通过条目侧面积均值；无通过条目时记零。 */
    val meanArea: Double,
    /** 通过条目篾条总长均值；无通过条目时记零。 */
    val meanStripLength: Double,
    /** 收口曲率极差（最大减最小）；用于判断一批器形形制是否齐整。 */
    val curvatureSpread: Double,
    /** 用料最长的一件篾条总长；无通过条目时记零。 */
    val longestStrip: Double,
    /** 有效条目占比，0 到 1 之间。 */
    val validRatio: Double,
    /** 全部通过条目容积之和，立方厘米。 */
    val volumeSum: Double,
    /** 平均缠绕圈数；无通过条目时记零。 */
    val meanWrap: Double,
    /** 侧面积极差（最大减最小）；用于判断一批器形大小是否齐整。 */
    val areaSpread: Double
)

/**
 * 批量统计宿主：对一组 FormResult 做汇总与排序。
 * 适用条件：同一批次器形清单的横向对比；空清单返回零值汇总，不抛异常。
 */
object FormStats {

    /** 空汇总工厂：所有计数与数值落零，保证上层永远拿到确定对象。 */
    private fun emptySummary(total: Int) = FormBatchSummary(
        totalCount = total,
        validCount = 0,
        invalidCount = total,
        areaSum = 0.0,
        meanArea = 0.0,
        meanStripLength = 0.0,
        curvatureSpread = 0.0,
        longestStrip = 0.0,
        validRatio = 0.0,
        volumeSum = 0.0,
        meanWrap = 0.0,
        areaSpread = 0.0
    )

    /** 主汇总入口：先拆有效/无效，再对有效条目算和、均值、极差。 */
    fun summarize(results: List<FormResult>): FormBatchSummary {
        if (results.isEmpty()) return emptySummary(0)

        val valid = results.filter { it.valid }
        val invalid = results.size - valid.size

        if (valid.isEmpty()) return emptySummary(results.size)

        val areaSum = valid.sumOf { it.lateralArea }
        val meanArea = areaSum / valid.size
        val meanStrip = valid.map { it.stripTotalLength }.average()

        val curvatures = valid.map { it.rimCurvature }
        val spread = (curvatures.maxOrNull() ?: 0.0) - (curvatures.minOrNull() ?: 0.0)

        val longest = valid.maxOfOrNull { it.stripTotalLength } ?: 0.0
        val ratio = valid.size.toDouble() / results.size

        val volumeSum = valid.sumOf { it.volume }
        val meanWrap = valid.map { it.wrapCount }.average()
        val areaMax = valid.maxOfOrNull { it.lateralArea } ?: 0.0
        val areaMin = valid.minOfOrNull { it.lateralArea } ?: 0.0
        val areaSpread = areaMax - areaMin

        return FormBatchSummary(
            totalCount = results.size,
            validCount = valid.size,
            invalidCount = invalid,
            areaSum = areaSum,
            meanArea = meanArea,
            meanStripLength = meanStrip,
            curvatureSpread = spread,
            longestStrip = longest,
            validRatio = ratio,
            volumeSum = volumeSum,
            meanWrap = meanWrap,
            areaSpread = areaSpread
        )
    }

    /** 侧面积中位数：批量配料时取中间规格作基准；偶数条目取中间两项均值。 */
    fun medianArea(results: List<FormResult>): Double {
        val areas = results.filter { it.valid }.map { it.lateralArea }.sorted()
        if (areas.isEmpty()) return 0.0
        val mid = areas.size / 2
        return if (areas.size % 2 == 1) areas[mid] else (areas[mid - 1] + areas[mid]) / 2.0
    }

    /** 侧面积最小与最大成对返回；空清单返回 (0, 0)。 */
    fun areaRange(results: List<FormResult>): Pair<Double, Double> {
        val valid = results.filter { it.valid }
        if (valid.isEmpty()) return 0.0 to 0.0
        val min = valid.minOf { it.lateralArea }
        val max = valid.maxOf { it.lateralArea }
        return min to max
    }

    /** 按侧面积从大到小排序；非法条目排在末尾，保持结果可复现。 */
    fun rankByArea(results: List<FormResult>): List<FormResult> {
        return results.sortedWith(
            compareByDescending<FormResult> { if (it.valid) it.lateralArea else -1.0 }
                .thenBy { it.errorCode }
        )
    }

    /** 筛出同一收口倾向的条目：positive 收底、negative 撇口、zero 直筒。 */
    fun filterByTaper(results: List<FormResult>, kind: TaperKind): List<FormResult> {
        return results.filter { item ->
            when (kind) {
                TaperKind.UP_WIDE -> item.valid && item.rimCurvature > 1e-9
                TaperKind.DOWN_WIDE -> item.valid && item.rimCurvature < -1e-9
                TaperKind.STRAIGHT -> item.valid && kotlin.math.abs(item.rimCurvature) <= 1e-9
            }
        }
    }

    /** 收口倾向枚举：供筛选调用方显式选择，避免裸浮点比较散落各处。 */
    enum class TaperKind {
        /** 上宽下窄，收底。 */
        UP_WIDE,

        /** 上窄下宽，撇口。 */
        DOWN_WIDE,

        /** 上下同径，直筒。 */
        STRAIGHT
    }
}
