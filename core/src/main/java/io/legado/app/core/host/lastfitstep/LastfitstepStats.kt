package io.legado.app.core.host.lastfitstep

/**
 * 纳底分阶统计：汇总一批鞋样的档位、阶段分布与边界命中情况。
 * 为什么统计独立成类：Host 只管单件落阶，批次口径（错误项剔除、分布分母）在此集中约束。
 * 适用条件：空列表返回零值汇总，禁止抛异常、禁止除零。
 */
class LastfitstepStats {

    /** 批次汇总记录：分布表为空时兜底空 Map，占比兜底 0.0。 */
    data class StepSummary(
        val total: Int,
        val okCount: Int,
        val errorCount: Int,
        val averageLayers: Double,
        val boundaryCount: Int,
        val gradeDistribution: Map<String, Int>,
        val stageDistribution: Map<String, Int>
    )

    /**
     * 汇总一批分阶结果。
     * 为什么错误项不计入层数均值：错误项层数为兜底 0，混入均值会拉薄整批估算。
     */
    fun summarize(results: List<LastfitstepStepResult>): StepSummary {
        val total = results.size
        val okList = results.filter { it.ok }
        val errorCount = total - okList.size
        val okCount = okList.size
        val averageLayers = if (okCount == 0) 0.0 else okList.sumOf { it.layers }.toDouble() / okCount
        val boundaryCount = okList.count { it.layers in LastfitstepBounds.BOUNDARIES }
        val gradeDist = okList.groupingBy { it.grade?.code ?: "NA" }.eachCount()
        val stageDist = okList.groupingBy { it.stage?.code ?: "NA" }.eachCount()
        return StepSummary(
            total = total,
            okCount = okCount,
            errorCount = errorCount,
            averageLayers = averageLayers,
            boundaryCount = boundaryCount,
            gradeDistribution = gradeDist,
            stageDistribution = stageDist
        )
    }

    /**
     * 工序完成进度：当前阶段 order 占五阶的比例。
     * 为什么按 order 折算：五阶为固定链条，进度只看走到第几阶，不按工时加权。
     * 适用条件：入参为有效阶段；非法入参返回 0.0。
     */
    fun progressOf(stage: LastfitstepStage?): Double {
        if (stage == null) {
            return 0.0
        }
        return stage.order.toDouble() / LastfitstepStage.values().size
    }

    /**
     * 厚底及以上档占比：G3、G4 合计，供备料预判厚底占比。
     * 为什么只看 G3/G4：薄中薄纳底工艺相近，厚底以上才需要额外绱帮与定型工时。
     */
    fun thickRatio(summary: StepSummary): Double {
        if (summary.okCount == 0) {
            return 0.0
        }
        val thick = summary.gradeDistribution[LastfitstepGrade.THICK.code] ?: 0
        val extra = summary.gradeDistribution[LastfitstepGrade.EXTRA_THICK.code] ?: 0
        return (thick + extra).toDouble() / summary.okCount
    }

    /**
     * 批次总工时：合法条目按档位工时求和，供排产人力估算。
     * 为什么在统计层汇总：单件工时在 Host，批次总量属复核口径。
     */
    fun totalWorkload(results: List<LastfitstepStepResult>): Double =
        results.filter { it.ok }.sumOf { it.grade?.workloadHours ?: 0.0 }

    /**
     * 批次平均工时：总工时除以合法条目数，空批次兜底 0。
     */
    fun averageWorkload(results: List<LastfitstepStepResult>): Double {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) {
            return 0.0
        }
        return totalWorkload(results) / okList.size
    }

    /**
     * 各阶段积压量：按落阶阶段计数，供看哪一阶排队最多。
     * 为什么按落阶阶段统计：同一档鞋样集中卡在某阶即形成该阶积压。
     */
    fun stageBacklog(results: List<LastfitstepStepResult>): Map<String, Int> =
        results.filter { it.ok }.groupingBy { it.stage?.code ?: "NA" }.eachCount()

    /**
     * 档位厚薄清单：按层数下限升序返回出现过的档位码。
     * 为什么排序返回：排料备档要从薄到厚堆料，无序清单不便领料。
     */
    fun orderedGrades(summary: StepSummary): List<String> =
        summary.gradeDistribution.keys.sortedBy { code ->
            LastfitstepGrade.values().firstOrNull { it.code == code }?.minLayers ?: Int.MAX_VALUE
        }

    /**
     * 各档位工时汇总：档码对工时，供看工时集中在哪一档。
     */
    fun workloadByGrade(results: List<LastfitstepStepResult>): Map<String, Double> =
        results.filter { it.ok }.groupBy { it.grade?.code ?: "NA" }
            .mapValues { entry -> entry.value.sumOf { it.grade?.workloadHours ?: 0.0 } }

    /**
     * 最忙阶段：积压条数最多的阶段码，空批次返回空串。
     * 为什么取积压条数：瓶颈先看排队长度，再看单条工时。
     */
    fun busiestStage(results: List<LastfitstepStepResult>): String {
        val backlog = stageBacklog(results)
        return backlog.maxByOrNull { it.value }?.key ?: ""
    }

    /**
     * 平均工序段长度：合法条目从打袼褙到落阶的平均阶数。
     * 为什么统计段长：段长越长占用工序越多，可预估在制周期。
     */
    fun averageChainLength(results: List<LastfitstepStepResult>): Double {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) {
            return 0.0
        }
        val host = LastfitstepHost()
        val total = okList.sumOf { host.stagesUpTo(it.grade ?: LastfitstepGrade.THIN).size }
        return total.toDouble() / okList.size
    }

    /**
     * 厚底档单均工时：G3/G4 工时除以厚底条数，供厚底专项排产。
     */
    fun thickAverageWorkload(results: List<LastfitstepStepResult>): Double {
        val thickList = results.filter {
            it.ok && (it.grade == LastfitstepGrade.THICK || it.grade == LastfitstepGrade.EXTRA_THICK)
        }
        if (thickList.isEmpty()) {
            return 0.0
        }
        val total = thickList.sumOf { it.grade?.workloadHours ?: 0.0 }
        return total / thickList.size
    }
}
