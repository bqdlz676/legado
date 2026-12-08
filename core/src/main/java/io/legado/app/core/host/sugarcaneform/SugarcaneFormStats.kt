package io.legado.app.core.host.sugarcaneform

/**
 * 蔗料批次汇总：把多捆合格形制归集为总量与平均口径。
 *
 * 为什么单独成层：单捆核算在 Host，跨捆汇总在 Stats，
 * 避免 Host 既算单料又算批次，职责混在一起后续难改。
 * 适用条件：只聚合 isValid 的模型，越界料计入废弃数但不进总量。
 */
data class SugarcaneFormBatchStats(
    val totalStalk: Double,
    val totalJuice: Double,
    val totalSugar: Double,
    val totalBagasse: Double,
    val avgYield: Double,
    val qualifiedCount: Int,
    val droppedCount: Int
) {

    /** 批次整体出糖率：总糖 / 总茎重；无合格料时为零，不做除零。 */
    val batchYield: Double
        get() = if (totalStalk > 0.0) totalSugar / totalStalk else 0.0

    companion object {
        /** 空批次兜底：全字段归零，保证汇总永不返回 null。 */
        fun empty(): SugarcaneFormBatchStats =
            SugarcaneFormBatchStats(0.0, 0.0, 0.0, 0.0, 0.0, 0, 0)
    }
}

/** 出糖率分级计数：优、中、薄三档各计捆数。 */
data class SugarcaneGradeTally(
    val highCount: Int,
    val midCount: Int,
    val thinCount: Int
) {
    /** 三档合计：与合格捆数对照，防止漏计。 */
    val total: Int
        get() = highCount + midCount + thinCount

    companion object {
        fun empty(): SugarcaneGradeTally = SugarcaneGradeTally(0, 0, 0)
    }
}

/**
 * 批次汇总主持。
 * 聚合理由：总量用求和，平均出糖率用总糖除以总茎重（加权口径），
 * 而不是各捆出糖率简单算术平均——茎重不同时算术平均会把小捆权重抬高。
 */
object SugarcaneFormStats {

    fun summarize(models: List<SugarcaneFormModel>): SugarcaneFormBatchStats {
        if (models.isEmpty()) return SugarcaneFormBatchStats.empty()

        var totalStalk = 0.0
        var totalJuice = 0.0
        var totalSugar = 0.0
        var totalBagasse = 0.0
        var qualified = 0
        var dropped = 0

        for (model in models) {
            if (!model.isValid) {
                dropped += 1
                continue
            }
            qualified += 1
            totalStalk += model.stalkWeight
            totalJuice += model.juiceAvailable
            totalBagasse += model.bagasse
            totalSugar += SugarcaneFormHost.estimateSugar(model)
        }

        val avgYield = if (totalStalk > 0.0) totalSugar / totalStalk else 0.0
        return SugarcaneFormBatchStats(
            totalStalk = totalStalk,
            totalJuice = totalJuice,
            totalSugar = totalSugar,
            totalBagasse = totalBagasse,
            avgYield = avgYield,
            qualifiedCount = qualified,
            droppedCount = dropped
        )
    }

    /**
     * 汁渣比：可榨汁量与蔗渣量之比，看纤维占比是否偏高。
     * 适用条件：仅对汇总结果计算；渣量为零时返回零，避免除零。
     */
    fun juiceToBagasseRatio(stats: SugarcaneFormBatchStats): Double {
        if (stats.totalBagasse <= 0.0) return 0.0
        return stats.totalJuice / stats.totalBagasse
    }

    /**
     * 出汁率：可榨汁量 / 总茎重，反映这批料的多汁程度。
     * 为什么和出糖率分开记：出汁多不等于出糖高，中间隔着含糖率与结晶损耗，
     * 台账两项都要看，不能互相替代。
     */
    fun juiceRate(stats: SugarcaneFormBatchStats): Double {
        if (stats.totalStalk <= 0.0) return 0.0
        return stats.totalJuice / stats.totalStalk
    }

    /** 合格占比：用于判断这批料里废捆多不多；无料时为零。 */
    fun qualifiedRatio(stats: SugarcaneFormBatchStats): Double {
        val total = stats.qualifiedCount + stats.droppedCount
        if (total == 0) return 0.0
        return stats.qualifiedCount.toDouble() / total
    }

    /**
     * 分级计数：按 Host 的优中薄口径逐捆归档。
     * 为什么在 Stats 层聚合：分级口径随 Host 阈值走，汇总只做计数，
     * 阈值调整后不必改本层归类逻辑。
     */
    fun tallyGrades(models: List<SugarcaneFormModel>): SugarcaneGradeTally {
        var high = 0
        var mid = 0
        var thin = 0
        for (model in models) {
            when (SugarcaneFormHost.yieldGrade(model)) {
                "优" -> high += 1
                "中" -> mid += 1
                else -> thin += 1
            }
        }
        return SugarcaneGradeTally(high, mid, thin)
    }

    /** 渣率：潮渣 / 总茎重，看这批料纤维占比是否偏重。 */
    fun bagasseRate(stats: SugarcaneFormBatchStats): Double {
        if (stats.totalStalk <= 0.0) return 0.0
        return stats.totalBagasse / stats.totalStalk
    }

    /**
     * 批次成糖区间：总糖点估计上下浮动一成。
     * 口径与单捆区间一致，汇总后再浮动，不逐捆浮动再相加，避免浮动重复放大。
     */
    fun estimatedSugarRange(stats: SugarcaneFormBatchStats): Pair<Double, Double> {
        if (stats.totalSugar <= 0.0) return 0.0 to 0.0
        val margin = stats.totalSugar * SugarcaneFormModel.SUGAR_MARGIN
        return (stats.totalSugar - margin) to (stats.totalSugar + margin)
    }

    /** 薄级捆占比：糖率偏薄的料在合格捆里占多少，供排榨搭配参考。 */
    fun thinGradeRatio(tally: SugarcaneGradeTally): Double {
        if (tally.total == 0) return 0.0
        return tally.thinCount.toDouble() / tally.total
    }

    /** 偏干捆占比：纤维率超三成的合格捆比例；无合格料返回零。 */
    fun dryMaterialRatio(models: List<SugarcaneFormModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        val dry = valid.count { SugarcaneFormHost.isDryMaterial(it) }
        return dry.toDouble() / valid.size
    }

    /**
     * 纤维偏重捆占比：渣汁比高于 0.6 的合格捆视为纤维偏重。
     * 理由：纤维偏重的料出汁少，榨时要配多汁料搭榨；阈值为经验注记。
     */
    fun fiberHeavyRatio(models: List<SugarcaneFormModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        val heavy = valid.count { SugarcaneFormHost.bagasseJuiceRatio(it) > 0.6 }
        return heavy.toDouble() / valid.size
    }
}
