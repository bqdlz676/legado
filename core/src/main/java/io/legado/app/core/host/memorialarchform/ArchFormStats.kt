package io.legado.app.core.host.memorialarchform

/**
 * 形制注记汇总：对一批 Host 折算结果做成功/失败计数、比率均值与极值，
 * 并对判级报告做两段判级分桶。
 * 适用条件：供列表页概览使用；空列表返回全零确定汇总，不抛异常、不返回 null。
 */
class ArchFormStats {

    /** 折算汇总数据类：均值与极值在无成功样本时取 0，便于上层直接渲染。 */
    data class Summary(
        val total: Int,                          // 样本总数
        val success: Int,                        // 折算成功条数
        val failed: Int,                         // 折算失败条数
        val meanHeightWidth: Double,             // 成功样本高宽比均值
        val meanSlenderness: Double,              // 成功样本柱长细比均值
        val widestWidth: Double,                   // 成功样本最大通面阔
        val minHeightWidth: Double,              // 成功样本最小高宽比
        val maxHeightWidth: Double,              // 成功样本最大高宽比
        val minSlenderness: Double,               // 成功样本最小长细比
        val maxSlenderness: Double,               // 成功样本最大长细比
        val errorCodes: Map<ArchFormErrorCode, Int> // 错误码分布计数
    )

    /** 判级汇总数据类：两段判级各分五档内计数，无样本时桶内为 0。 */
    data class ReportSummary(
        val total: Int,
        val success: Int,
        val failed: Int,
        val heightCounts: Map<HeightVerdict, Int>,
        val slendernessCounts: Map<SlendernessVerdict, Int>
    )

    /**
     * 折算汇总入口：遍历结果列表，分桶统计成功样本与错误码，并记录两段极值。
     * 均值按成功样本数分母计算；无成功样本时分母为零，直接返回 0 避免除零。
     */
    fun summarize(results: List<ArchFormResult>): Summary {
        var success = 0
        var failed = 0
        var sumHeightWidth = 0.0
        var sumSlenderness = 0.0
        var widestWidth = 0.0
        var minHeightWidth = Double.MAX_VALUE
        var maxHeightWidth = Double.MIN_VALUE
        var minSlenderness = Double.MAX_VALUE
        var maxSlenderness = Double.MIN_VALUE
        val errorCodes = mutableMapOf<ArchFormErrorCode, Int>()

        for (result in results) {
            when (result) {
                is ArchFormResult.Ok -> {
                    success += 1
                    val model = result.model
                    sumHeightWidth += model.heightWidthRatio
                    sumSlenderness += model.columnSlenderness
                    if (model.overallWidth > widestWidth) {
                        widestWidth = model.overallWidth
                    }
                    // 极值逐样本刷新；首个成功样本同时更新最小与最大。
                    if (model.heightWidthRatio < minHeightWidth) {
                        minHeightWidth = model.heightWidthRatio
                    }
                    if (model.heightWidthRatio > maxHeightWidth) {
                        maxHeightWidth = model.heightWidthRatio
                    }
                    if (model.columnSlenderness < minSlenderness) {
                        minSlenderness = model.columnSlenderness
                    }
                    if (model.columnSlenderness > maxSlenderness) {
                        maxSlenderness = model.columnSlenderness
                    }
                }
                is ArchFormResult.Err -> {
                    failed += 1
                    errorCodes[result.code] = (errorCodes[result.code] ?: 0) + 1
                }
            }
        }

        val meanHeightWidth = if (success == 0) 0.0 else sumHeightWidth / success
        val meanSlenderness = if (success == 0) 0.0 else sumSlenderness / success
        // 无成功样本时极值回 0，不把 Double 边界值漏给上层。
        val safeMinHw = if (success == 0) 0.0 else minHeightWidth
        val safeMaxHw = if (success == 0) 0.0 else maxHeightWidth
        val safeMinSl = if (success == 0) 0.0 else minSlenderness
        val safeMaxSl = if (success == 0) 0.0 else maxSlenderness

        return Summary(
            total = results.size,
            success = success,
            failed = failed,
            meanHeightWidth = meanHeightWidth,
            meanSlenderness = meanSlenderness,
            widestWidth = widestWidth,
            minHeightWidth = safeMinHw,
            maxHeightWidth = safeMaxHw,
            minSlenderness = safeMinSl,
            maxSlenderness = safeMaxSl,
            errorCodes = errorCodes
        )
    }

    /**
     * 判级汇总入口：遍历报告结果，按高宽比判级与长细比判级分别分桶。
     * 两个桶先置零，避免上层取到缺失键。
     */
    fun summarizeReports(results: List<ReportResult>): ReportSummary {
        var success = 0
        var failed = 0
        val heightCounts = mutableMapOf<HeightVerdict, Int>()
        val slendernessCounts = mutableMapOf<SlendernessVerdict, Int>()
        for (verdict in HeightVerdict.values()) {
            heightCounts[verdict] = 0
        }
        for (verdict in SlendernessVerdict.values()) {
            slendernessCounts[verdict] = 0
        }

        for (result in results) {
            when (result) {
                is ReportResult.Ok -> {
                    success += 1
                    val report = result.report
                    heightCounts[report.heightVerdict] =
                        (heightCounts[report.heightVerdict] ?: 0) + 1
                    slendernessCounts[report.slendernessVerdict] =
                        (slendernessCounts[report.slendernessVerdict] ?: 0) + 1
                }
                is ReportResult.Err -> failed += 1
            }
        }

        return ReportSummary(
            total = results.size,
            success = success,
            failed = failed,
            heightCounts = heightCounts,
            slendernessCounts = slendernessCounts
        )
    }
}
