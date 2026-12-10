package io.legado.app.core.host.millweight


/**
 * 地块排序主持者：先剔失实地块，再在参评集合内做 min-max 归一，
 * 按所选权重方案合成评分并截出 TopK，同时保留两路贡献分解。
 * 归一放在集合内做，是为了让「亩」与「斤/亩」两种量纲不互相淹没；
 * 量纲未归一时大数值字段会凭单位占便宜，排序口径失真。
 */
class MillWeightHost {

    /**
     * 按预设方案排名主入口。
     * @param plots 地块清单
     * @param scheme 两套预设权重之一，可在面积优先 / 单产优先间切换
     * @param topK 截取条数；非正数返回空榜，大于参评数则全量返回
     */
    fun rank(plots: List<MillWeightPlot>, scheme: MillWeightScheme, topK: Int): MillWeightRanking {
        return rankCustom(plots, scheme.areaWeight, scheme.yieldWeight, scheme.schemeKey, topK)
    }

    /**
     * 自定义权重排名入口：两路权重先归一到和为 1，避免调用方传入未配平的权重。
     * schemeKey 仅作注记落榜，不参与计算。
     */
    fun rankCustom(
        plots: List<MillWeightPlot>,
        areaWeight: Double,
        yieldWeight: Double,
        schemeKey: String,
        topK: Int
    ): MillWeightRanking {
        val normalizedWeights = normalizeWeights(areaWeight, yieldWeight)
        val validPlots = mutableListOf<MillWeightPlot>()
        val rejected = mutableListOf<MillWeightScore>()

        for (plot in plots) {
            val code = validate(plot)
            if (code == MillWeightError.OK) {
                validPlots.add(plot)
            } else {
                rejected.add(toRejected(plot, code))
            }
        }

        val normArea = normalize(validPlots.map { it.areaMu })
        val normYield = normalize(validPlots.map { it.yieldPerMu })
        val scored = validPlots.mapIndexed { index, plot ->
            scoreOne(
                plot = plot,
                normArea = normArea[index],
                normYield = normYield[index],
                areaWeight = normalizedWeights.first,
                yieldWeight = normalizedWeights.second
            )
        }

        val ordered = scored.sortedWith(
            compareByDescending<MillWeightScore> { it.totalScore }
                .thenBy { it.plotId }
        )
        val slice = if (topK <= 0) emptyList() else ordered.take(topK)
        return MillWeightRanking(
            scores = slice,
            schemeKey = schemeKey,
            topK = topK,
            scored = scored.size,
            rejected = rejected.size
        )
    }

    /** 按方案键反查预设方案；未知键返回 null，由上层回退默认方案。 */
    fun schemeByKey(key: String): MillWeightScheme? {
        return MillWeightScheme.values().firstOrNull { it.schemeKey == key }
    }

    /** 取预设方案的归一前权重对，供注记页展示当前偏重。 */
    fun weightsOf(scheme: MillWeightScheme): Pair<Double, Double> {
        return scheme.areaWeight to scheme.yieldWeight
    }

    /** 只出榜单标识次序，不取评分明细；适合精简列表陈列。 */
    fun rankPlotIds(plots: List<MillWeightPlot>, scheme: MillWeightScheme, topK: Int): List<String> {
        return rank(plots, scheme, topK).scores.map { it.plotId }
    }

    /** 收集失实地块的返修留痕；保留原标识与错误码，不丢弃原始记录。 */
    fun rejectedNotes(plots: List<MillWeightPlot>): List<MillWeightRejectedNote> {
        return plots.mapNotNull { plot ->
            val code = validate(plot)
            if (code == MillWeightError.OK) null
            else MillWeightRejectedNote(plot.id.ifBlank { "未命名" }, code)
        }
    }

    /** 评分档位：按归一总分切高 / 中 / 低三档，阈值见 Model 常量。 */
    fun bandOf(totalScore: Double): String {
        return when {
            totalScore >= MillWeightBand.HIGH -> MillWeightBand.LABEL_HIGH
            totalScore >= MillWeightBand.MID -> MillWeightBand.LABEL_MID
            else -> MillWeightBand.LABEL_LOW
        }
    }

    /** 单地块两路贡献占比对，和为百分制；总贡献为零时返回零对。 */
    fun contributionShare(score: MillWeightScore): Pair<Double, Double> {
        return score.areaSharePct to score.yieldSharePct
    }

    /** 逐字段校验：空标识、非有限值、负值分别落对应错误码。 */
    fun validate(plot: MillWeightPlot): Int {
        when {
            plot.id.isBlank() -> return MillWeightError.ERR_ID_EMPTY
            !isFinite(plot.areaMu) -> return MillWeightError.ERR_AREA_NAN
            plot.areaMu < 0.0 -> return MillWeightError.ERR_AREA_NEG
            !isFinite(plot.yieldPerMu) -> return MillWeightError.ERR_YIELD_NAN
            plot.yieldPerMu < 0.0 -> return MillWeightError.ERR_YIELD_NEG
            else -> return MillWeightError.OK
        }
    }

    /** 单地块评分：归一只与权重相乘，贡献分解两路可回溯。 */
    private fun scoreOne(
        plot: MillWeightPlot,
        normArea: Double,
        normYield: Double,
        areaWeight: Double,
        yieldWeight: Double
    ): MillWeightScore {
        val areaContrib = normArea * areaWeight
        val yieldContrib = normYield * yieldWeight
        val total = areaContrib + yieldContrib
        val areaShare = if (total > 0.0) areaContrib / total * 100.0 else 0.0
        val yieldShare = if (total > 0.0) yieldContrib / total * 100.0 else 0.0
        return MillWeightScore(
            plotId = plot.id,
            areaMu = plot.areaMu,
            yieldPerMu = plot.yieldPerMu,
            areaContrib = areaContrib,
            yieldContrib = yieldContrib,
            totalScore = total,
            areaSharePct = areaShare,
            yieldSharePct = yieldShare,
            errorCode = MillWeightError.OK
        )
    }

    /** 失实地块兜底记录：评分为零，错误码带出，不混入排序。 */
    private fun toRejected(plot: MillWeightPlot, code: Int): MillWeightScore {
        return MillWeightScore(
            plotId = plot.id.ifBlank { "未命名" },
            areaMu = plot.areaMu,
            yieldPerMu = plot.yieldPerMu,
            areaContrib = 0.0,
            yieldContrib = 0.0,
            totalScore = 0.0,
            areaSharePct = 0.0,
            yieldSharePct = 0.0,
            errorCode = code
        )
    }

    /**
     * min-max 归一：区间宽度为 0（全部同值）时取中位 0.5，
     * 既避免除零，又不让同值地块被压成零分。
     */
    private fun normalize(values: List<Double>): List<Double> {
        if (values.isEmpty()) return emptyList()
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val span = max - min
        return values.map { v ->
            if (span <= 0.0) 0.5 else (v - min) / span
        }
    }

    /** 权重归一到和为 1；两路皆非正时回退各半，保证方案可运行。 */
    private fun normalizeWeights(areaWeight: Double, yieldWeight: Double): Pair<Double, Double> {
        val sum = areaWeight + yieldWeight
        if (sum <= 0.0) return 0.5 to 0.5
        return areaWeight / sum to yieldWeight / sum
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
