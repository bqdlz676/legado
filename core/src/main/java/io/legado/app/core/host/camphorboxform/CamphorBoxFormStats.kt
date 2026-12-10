package io.legado.app.core.host.camphorboxform

/**
 * 樟木箱—形制汇总 Stats。
 * 职责：对一批形制结果做计数、均值、极值与错误码分布；空列表返回零值口径，不抛异常。
 */
object CamphorBoxFormStats {

    /** 汇总主入口：只统计 ok=true 的容积与材积，错误码单独按分布计数。 */
    fun summarize(results: List<CamphorBoxFormResult>): CamphorBoxFormSummary {
        if (results.isEmpty()) {
            return CamphorBoxFormSummary(
                sampleCount = 0,
                validCount = 0,
                invalidCount = 0,
                avgInnerVolume = 0.0,
                maxPanelArea = 0.0,
                totalBoardVolume = 0.0,
                errorCodeCounts = emptyMap()
            )
        }

        val valid = results.filter { it.ok }
        val invalid = results.filter { !it.ok }
        val avgVolume = if (valid.isEmpty()) 0.0 else valid.sumOf { it.innerVolume } / valid.size
        val maxArea = valid.maxByOrNull { it.totalPanelArea }?.totalPanelArea ?: 0.0
        val totalBoard = valid.sumOf { it.boardVolume }
        val codeCounts = invalid.groupingBy { it.errorCode }.eachCount()

        return CamphorBoxFormSummary(
            sampleCount = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            avgInnerVolume = avgVolume,
            maxPanelArea = maxArea,
            totalBoardVolume = totalBoard,
            errorCodeCounts = codeCounts
        )
    }

    /** 合法占比：非法样本拉低合格率；全空列表返回 0.0，避免空分母。 */
    fun validRatio(results: List<CamphorBoxFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val valid = results.count { it.ok }
        return valid.toDouble() / results.size.toDouble()
    }

    /** 非法率：与合法占比互补；全空列表返回 0.0。 */
    fun defectRate(results: List<CamphorBoxFormResult>): Double = 1.0 - validRatio(results)

    /** 按错误码取条数：报表筛某一类越界原因时复用，未出现的码返回 0。 */
    fun countByCode(results: List<CamphorBoxFormResult>, code: Int): Int =
        results.count { !it.ok && it.errorCode == code }

    /** 最大单箱材积：挑材积最高的一件，供备料峰值参考；空列表返回 0.0。 */
    fun peakBoardVolume(results: List<CamphorBoxFormResult>): Double =
        results.filter { it.ok }.maxByOrNull { it.boardVolume }?.boardVolume ?: 0.0

    /** 平均材积：合法样本材积均值；空列表返回 0.0。 */
    fun avgBoardVolume(results: List<CamphorBoxFormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.boardVolume } / valid.size
    }

    /** 平均面材面积：合法样本六面展开总面积的均值；空列表返回 0.0。 */
    fun avgPanelArea(results: List<CamphorBoxFormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.totalPanelArea } / valid.size
    }

    /** 面材极差：最大与最小展开面积之差，看批次用料散开程度；空列表返回 0.0。 */
    fun panelAreaSpread(results: List<CamphorBoxFormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        val areas = valid.map { it.totalPanelArea }
        return (areas.maxOrNull() ?: 0.0) - (areas.minOrNull() ?: 0.0)
    }

    /** 容积最大的一件：返回结果对象供后续取字段；空列表返回 null 由调用方兜底。 */
    fun largestVolumeResult(results: List<CamphorBoxFormResult>): CamphorBoxFormResult? =
        results.filter { it.ok }.maxByOrNull { it.innerVolume }

    /** 错误码是否全部集中在同一类：定位批次性下料问题时用；全合法返回 null。 */
    fun singleFailureCause(results: List<CamphorBoxFormResult>): Int? {
        val invalid = results.filter { !it.ok }
        if (invalid.isEmpty()) return null
        val codes = invalid.map { it.errorCode }.distinct()
        return if (codes.size == 1) codes.first() else null
    }
}
