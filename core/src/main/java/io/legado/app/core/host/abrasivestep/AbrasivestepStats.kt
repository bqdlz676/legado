package io.legado.app.core.host.abrasivestep

/**
 * 琢磨分阶汇总 Stats。
 * 为什么单独成件：落阶判定在 Host，批次各档计数与平均粒径在此聚合，
 * 保持 Host 无状态；统计只吃 Result 列表，空列表返回结构完整的零值。
 * 适用条件：失败结果不计入档位均值，避免 NaN 或零值污染各档平均粒径。
 */

/** 分阶汇总结果：总数、成功数、各档计数、各档平均粒径。 */
data class AbrasivestepSummary(
    val total: Int,
    val okCount: Int,
    val perStageCount: Map<Int, Int>,
    val perStageAvgGrit: Map<Int, Double>
)

/** 汇总执行器：按阶序分组，计数与平均粒径一次遍历算出。 */
class AbrasivestepStats {

    /**
     * 汇总一批落阶结果。
     * 空态兜底：无成功件时各档计数为零、平均粒径为零；
     * 每档平均粒径分母先判该档是否有件，杜绝除零。
     */
    fun summarize(results: List<AbrasivestepResult>): AbrasivestepSummary {
        val ok = results.filter { it.ok }
        val perStageCount = Abrasivestage.entries.associate { it.index to 0 }.toMutableMap()
        val perStageGrits: MutableMap<Int, MutableList<Double>> = mutableMapOf()

        ok.forEach { r ->
            perStageCount[r.stageIndex] = (perStageCount[r.stageIndex] ?: 0) + 1
            perStageGrits.getOrPut(r.stageIndex) { mutableListOf() }.add(r.gritMicrometers)
        }

        // 各档平均粒径：该档无件记零，有件取算术平均
        val perStageAvgGrit: Map<Int, Double> = perStageCount.mapValues { (stage, count) ->
            if (count == 0) 0.0 else {
                val grits = perStageGrits[stage] ?: emptyList()
                grits.sumOf { it } / grits.size
            }
        }

        return AbrasivestepSummary(
            total = results.size,
            okCount = ok.size,
            perStageCount = perStageCount,
            perStageAvgGrit = perStageAvgGrit
        )
    }

    /** 某一档的件数；档序不存在或无件返回零。 */
    fun countOf(summary: AbrasivestepSummary, stageIndex: Int): Int =
        summary.perStageCount[stageIndex] ?: 0

    /**
     * 出现过的工序档数：用于判断一批料覆盖了几道工序；空批记零。
     * 为什么只数有件档：零件档是结构补零，不算实际经过的工序，避免覆盖度虚高。
     */
    fun coveredStages(summary: AbrasivestepSummary): Int =
        summary.perStageCount.count { it.value > 0 }

    /**
     * 各档最大粒径：返回档序到最大粒径的映射，无件档记零。
     * 为什么分档取极值：每道工序投料有粗有细，档内最粗料用于复核是否混入过粗颗粒。
     */
    fun maxGritByStage(results: List<AbrasivestepResult>): Map<Int, Double> {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return emptyMap()
        return ok.groupBy { it.stageIndex }
            .mapValues { (_, list) -> list.maxOf { it.gritMicrometers } }
    }

    /**
     * 各档最小粒径：返回档序到最小粒径的映射，无件档记零。
     * 为什么与最大配对出：档内粒径宽窄要看两头，单看最粗会漏掉过细提前跨档的料。
     */
    fun minGritByStage(results: List<AbrasivestepResult>): Map<Int, Double> {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return emptyMap()
        return ok.groupBy { it.stageIndex }
            .mapValues { (_, list) -> list.minOf { it.gritMicrometers } }
    }

    /** 批次是否由粗到细：委托 Host 判序，统计层不重复实现比较逻辑。 */
    fun isCoarseToFine(results: List<AbrasivestepResult>): Boolean {
        val grits = results.filter { it.ok }.map { it.gritMicrometers }
        return AbrasivestepHost().isCoarseToFine(grits)
    }

    /** 全批平均粒径：不分档的总体磨料粗细参考；无成功件记零。 */
    fun averageGrit(results: List<AbrasivestepResult>): Double {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0
        return ok.sumOf { it.gritMicrometers } / ok.size
    }

    /**
     * 全批最粗粒径：最大粒径值，无成功件记零。
     * 为什么不分档取全局极值：流程起点用料粗度决定是否需要先开料，是整批的粗度上限。
     */
    fun coarsestGrit(results: List<AbrasivestepResult>): Double {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0
        return ok.maxOf { it.gritMicrometers }
    }

    /**
     * 全批最细粒径：最小粒径值，无成功件记零。
     * 为什么与最粗配对：流程终点细度由最细料衡量，配合最粗料可看出整批打磨跨度。
     */
    fun finestGrit(results: List<AbrasivestepResult>): Double {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0
        return ok.minOf { it.gritMicrometers }
    }

    /** 已覆盖工序档的中文标签列表：按阶序升序，便于上层展示流程。 */
    fun coveredStageLabels(summary: AbrasivestepSummary): List<String> =
        Abrasivestage.entries.filter { (summary.perStageCount[it.index] ?: 0) > 0 }
            .map { it.label }

    /**
     * 合法落阶层数：成功结果条数；空批记零。
     * 为什么与错误数互补：成功率分母是全部结果，合法与非法分列才便于对账。
     */
    fun validCount(results: List<AbrasivestepResult>): Int =
        results.count { it.ok }

    /**
     * 非法落阶层数：失败结果条数，与合法数互补。
     * 为什么单列非法数：脏料不进档位均值，但其条数需留痕，供复核输入质量。
     */
    fun errorCount(results: List<AbrasivestepResult>): Int =
        results.count { !it.ok }

    /** 是否五阶全覆盖：每档都有件才记为完整流程；空批记 false。 */
    fun allStagesCovered(summary: AbrasivestepSummary): Boolean =
        Abrasivestage.entries.all { (summary.perStageCount[it.index] ?: 0) > 0 }

    /** 失败结果的文案清单：按错误码查表，供上层逐条提示。 */
    fun errorMessages(results: List<AbrasivestepResult>): List<String> =
        results.filter { !it.ok }
            .map { AbrasivestepErrorGuide.messageOf(it.errorCode) }

    /**
     * 全批粒径区间：返回最细到最粗的双值；空批返回 (0,0)。
     * 为什么成对返回：区间两头必须同源同批，拆开取值容易混用两批料的粗细边界。
     */
    fun gritRange(results: List<AbrasivestepResult>): Pair<Double, Double> {
        val ok = results.filter { it.ok }
        if (ok.isEmpty()) return 0.0 to 0.0
        return ok.minOf { it.gritMicrometers } to ok.maxOf { it.gritMicrometers }
    }

    /** 合法件粒径总和：磨料用量粗估的参考量；无成功件记零。 */
    fun totalGrit(results: List<AbrasivestepResult>): Double =
        results.filter { it.ok }.sumOf { it.gritMicrometers }

    /**
     * 工序档固定数量：五阶，供报表表头校验。
     * 为什么取边界常量：档数在 Model 集中定义，报表与统计两侧引用同一来源，增减档只改一处。
     */
    fun stageCount(): Int = AbrasivestepBoundaries.STAGE_COUNT

    /**
     * 各档件数占比：档序到占比的映射，分母为成功件总数。
     * 为什么单独算：流程报表需要看每道工序投料比重；分母先判空，杜绝除零。
     */
    fun stageRatios(summary: AbrasivestepSummary): Map<Int, Double> {
        if (summary.okCount == 0) return emptyMap()
        return summary.perStageCount.mapValues { (_, count) ->
            count.toDouble() / summary.okCount
        }
    }
}
