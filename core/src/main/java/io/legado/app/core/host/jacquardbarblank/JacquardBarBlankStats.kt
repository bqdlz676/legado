package io.legado.app.core.host.jacquardbarblank

/**
 * 兜底汇总层：统计一批花板落入六类兜底的分布、清洗后均值与钳制字段频次。
 * 空列表返回零值汇总；兜底条目与正常条目分开计数。
 */
data class BlankSummary(
    val totalCount: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val fallbackRatio: Double,
    val emptyCount: Int,
    val zeroHolesCount: Int,
    val negThicknessCount: Int,
    val allNanCount: Int,
    val oversizeCount: Int,
    val tinyCount: Int,
    val clampHolesCount: Int,
    val clampLengthCount: Int,
    val clampThicknessCount: Int,
    val avgSafeLength: Double,
    val avgSafeThickness: Double,
    val avgLengthMargin: Double,
    val avgThicknessMargin: Double
)

/** 兜底统计宿主：各类别按代码归集，钳制字段按标记拆分，均值在空集合上回退 0.0。 */
class JacquardBarBlankStats {

    /**
     * 汇总兜底结果。
     * 为什么六类分别计数：选型前需要知道脏输入主要卡在哪一类，是补默认值还是修采集；
     * 钳制字段另算频次，用于定位采集链路最容易越界的是孔数、板长还是板厚。
     */
    fun summarize(results: List<BlankResult>): BlankSummary {
        val total = results.size
        if (total == 0) {
            return emptySummary()
        }
        val normal = results.count { it.caseCode == BlankCase.NORMAL.code }
        val fallback = total - normal
        val avgLength = results.sumOf { it.safeLength } / total
        val avgThickness = results.sumOf { it.safeThickness } / total
        val avgLengthMargin = results.sumOf { it.lengthMargin } / total
        val avgThicknessMargin = results.sumOf { it.thicknessMargin } / total
        val clampHoles = results.count { it.clampedFields.contains(ClampField.HOLES) }
        val clampLength = results.count { it.clampedFields.contains(ClampField.LENGTH) }
        val clampThickness = results.count { it.clampedFields.contains(ClampField.THICKNESS) }
        return BlankSummary(
            totalCount = total,
            normalCount = normal,
            fallbackCount = fallback,
            fallbackRatio = fallback.toDouble() / total,
            emptyCount = countByCode(results, BlankCase.EMPTY.code),
            zeroHolesCount = countByCode(results, BlankCase.ZERO_HOLES.code),
            negThicknessCount = countByCode(results, BlankCase.NEG_THICKNESS.code),
            allNanCount = countByCode(results, BlankCase.ALL_NAN.code),
            oversizeCount = countByCode(results, BlankCase.OVERSIZE.code),
            tinyCount = countByCode(results, BlankCase.TINY.code),
            clampHolesCount = clampHoles,
            clampLengthCount = clampLength,
            clampThicknessCount = clampThickness,
            avgSafeLength = avgLength,
            avgSafeThickness = avgThickness,
            avgLengthMargin = avgLengthMargin,
            avgThicknessMargin = avgThicknessMargin
        )
    }

    /** 按分类代码计数，汇总层不重复写分类判断。 */
    private fun countByCode(results: List<BlankResult>, code: String): Int {
        return results.count { it.caseCode == code }
    }

    /** 空态汇总：六类计数、钳制频次与均值全零，供空数据报表直接出图。 */
    private fun emptySummary(): BlankSummary {
        return BlankSummary(
            0, 0, 0, 0.0, 0, 0, 0, 0, 0, 0,
            0, 0, 0, 0.0, 0.0, 0.0, 0.0
        )
    }
}
