package io.legado.app.core.host.flyerframestep

/**
 * 牵伸分阶汇总（Stats 层）。
 *
 * 全部纯函数、无内部可变状态；同一批数据重复汇总结果一致，保证幂等复验。
 */
class FlyerFrameStepStats {

    /** 分阶汇总结果：阶段计数、临界命中与错误分布并列输出。 */
    data class StepSummary(
        val totalCount: Int,
        val validCount: Int,
        val invalidCount: Int,
        val stageCounts: Map<DraftStage, Int>,
        val boundaryHitCount: Int,
        val errorCodeBreakdown: Map<String, Int>,
        val topStageRank: Int
    )

    /**
     * 汇总一批分阶结果。
     *
     * 口径：阶段计数只统计有效条目；临界命中单独成数；错误码分布覆盖全部条目。
     */
    fun summarize(models: List<DraftStepModel>): StepSummary {
        var valid = 0
        var invalid = 0
        var boundaryHits = 0
        var topRank = 0
        val stageCounts = LinkedHashMap<DraftStage, Int>()
        val breakdown = LinkedHashMap<String, Int>()

        for (model in models) {
            breakdown[model.errorCode] = breakdown.getOrDefault(model.errorCode, 0) + 1

            if (model.isValid && model.stage != null) {
                valid += 1
                stageCounts[model.stage] = stageCounts.getOrDefault(model.stage, 0) + 1
                if (model.onBoundary) boundaryHits += 1
                if (model.stage.rank > topRank) topRank = model.stage.rank
            } else {
                invalid += 1
            }
        }

        return StepSummary(
            totalCount = models.size,
            validCount = valid,
            invalidCount = invalid,
            stageCounts = stageCounts,
            boundaryHitCount = boundaryHits,
            errorCodeBreakdown = breakdown,
            topStageRank = topRank
        )
    }

    /**
     * 挑出恰好踩在边界上的条目。
     * 适用场景：临界批次需要人工复核归属，避免生产波动造成阶间横跳。
     */
    fun boundaryHits(models: List<DraftStepModel>): List<DraftStepModel> =
        models.filter { it.onBoundary && it.isValid }

    /**
     * 按阶段标签给出可读分布表。
     * 标签取自枚举，避免在统计层另写一套中文名导致漂移。
     */
    fun labeledDistribution(models: List<DraftStepModel>): Map<String, Int> {
        val summary = summarize(models)
        val labeled = LinkedHashMap<String, Int>()
        for ((stage, count) in summary.stageCounts) {
            labeled[stage.label] = count
        }
        return labeled
    }

    /**
     * 统计落入指定阶段的条目数。
     * 传入 null 不做匹配；越界查询返回 0，不抛异常。
     */
    fun countByStage(models: List<DraftStepModel>, stage: DraftStage?): Int {
        if (stage == null) return 0
        return models.count { it.isValid && it.stage == stage }
    }

    /**
     * 无效条目占比：错误条目数除以总条数。
     * 空批记 0；占比用于判断一批牵伸记录的录入质量。
     */
    fun invalidRatio(models: List<DraftStepModel>): Double {
        if (models.isEmpty()) return 0.0
        val invalid = models.count { !it.isValid }
        return invalid.toDouble() / models.size
    }

    /**
     * 按五阶段固定顺序输出阶段计数表。
     * 未出现的阶段补 0，保证报告每次渲染的阶段列一致。
     */
    fun orderedStageCounts(models: List<DraftStepModel>): List<Pair<DraftStage, Int>> {
        val summary = summarize(models)
        return DraftStepConst.STAGE_ORDER.map { stage ->
            stage to summary.stageCounts.getOrDefault(stage, 0)
        }
    }

    /**
     * 挑出最接近边界的有效条目。
     * 适用场景：临界批次需要复核；返回距离最小的一条，无有效条目返回 null。
     */
    fun nearestBoundaryRecord(models: List<DraftStepModel>): DraftStepModel? {
        return models.filter { it.isValid }
            .minByOrNull { model ->
                DraftStepConst.BOUNDARIES.minOf { kotlin.math.abs(it - model.draftRatio) }
            }
    }

    /**
     * 统计各阶段之间的流转对数：相邻两条若阶段不同，记一次阶间流转。
     * 顺序敏感：按入参顺序逐条比对，用于观察工艺流是否反复横跳。
     */
    fun stageTransitions(models: List<DraftStepModel>): Int {
        var transitions = 0
        var previous: DraftStage? = null
        for (model in models) {
            if (!model.isValid) continue
            val current = model.stage ?: continue
            if (previous != null && previous != current) transitions += 1
            previous = current
        }
        return transitions
    }

    /**
     * 输出本批最高阶段的中文标签。
     * 无有效条目返回空串，避免在报告里出现 null 字样。
     */
    fun topStageLabel(models: List<DraftStepModel>): String {
        val summary = summarize(models)
        if (summary.topStageRank == 0) return ""
        return DraftStepConst.STAGE_ORDER
            .lastOrNull { it.rank == summary.topStageRank }
            ?.label.orEmpty()
    }

    /**
     * 取指定阶段下的全部记录。
     * 保持原顺序；阶段传 null 返回空表，不做歧义匹配。
     */
    fun recordsByStage(models: List<DraftStepModel>, stage: DraftStage?): List<DraftStepModel> {
        if (stage == null) return emptyList()
        return models.filter { it.isValid && it.stage == stage }
    }

    /**
     * 临界条目的牵伸倍数清单。
     * 只含有效且踩边界的记录，按原顺序返回，供复核表逐项列出。
     */
    fun boundaryRatios(models: List<DraftStepModel>): List<Double> =
        boundaryHits(models).map { it.draftRatio }

    /**
     * 有效条目占比：合法阶段数除以总条数。
     * 与无效占比互补，空批记 0，供录入质量看板取用。
     */
    fun validRatio(models: List<DraftStepModel>): Double {
        if (models.isEmpty()) return 0.0
        val valid = models.count { it.isValid }
        return valid.toDouble() / models.size
    }

    /**
     * 统计相邻阶段流转是否频繁。
     * 返回流转次数与有效条数的比值；有效条数为 0 时记 0。
     */
    fun transitionRate(models: List<DraftStepModel>): Double {
        val valid = models.count { it.isValid }
        if (valid == 0) return 0.0
        return stageTransitions(models).toDouble() / valid
    }

    /**
     * 输出阶段名次序列：每条有效记录对应其阶段排名。
     * 便于对照工艺流在阶间爬升或回落的轨迹。
     */
    fun rankTrace(models: List<DraftStepModel>): List<Int> =
        models.filter { it.isValid }.map { it.stage?.rank ?: 0 }

    /** 非法记录清单：保持原顺序，供回查错误码与原始牵伸倍数。 */
    fun invalidModels(models: List<DraftStepModel>): List<DraftStepModel> =
        models.filter { !it.isValid }

    /** 阶段标签序列：有效记录按原顺序给出中文阶段名。 */
    fun stageLabels(models: List<DraftStepModel>): List<String> =
        models.filter { it.isValid }.map { it.stage?.label.orEmpty() }

    /**
     * 各阶段条数转中文标签表。
     * 与 labeledDistribution 互补：本表固定五阶段列，未出现补 0。
     */
    fun orderedLabelCounts(models: List<DraftStepModel>): List<Pair<String, Int>> =
        orderedStageCounts(models).map { (stage, count) -> stage.label to count }

    /**
     * 统计本批是否覆盖了全部五个阶段。
     * 覆盖齐全返回 true；缺阶返回 false，便于判断工艺流完整度。
     */
    fun coversAllStages(models: List<DraftStepModel>): Boolean {
        val present = models.filter { it.isValid }.mapNotNull { it.stage }.toSet()
        return DraftStepConst.STAGE_ORDER.all { it in present }
    }

    /** 非法条目原因码清单：按原顺序收集，供逐行回查。 */
    fun invalidCodes(models: List<DraftStepModel>): List<String> =
        invalidModels(models).map { it.errorCode }

    /**
     * 阶段名次跨度：最高阶排名减最低阶排名。
     * 有效条目不足两条记 0；跨度大说明本批工艺覆盖范围宽。
     */
    fun stageSpread(models: List<DraftStepModel>): Int {
        val ranks = rankTrace(models)
        if (ranks.size < 2) return 0
        val lo = ranks.minOrNull() ?: 0
        val hi = ranks.maxOrNull() ?: 0
        return hi - lo
    }

    /**
     * 合法条目数与阶段数对照文案。
     * 返回“有效 X 条 / 覆盖 Y 阶”形式，供报告行内直接引用。
     */
    fun coverageText(models: List<DraftStepModel>): String {
        val summary = summarize(models)
        return "有效 ${summary.validCount} 条 / 覆盖 ${summary.stageCounts.size} 阶"
    }
}
