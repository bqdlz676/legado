package io.legado.app.core.host.molasscaskblank

/**
 * 兜底批次汇总：六类兜底各计条数，统计救回与未救回数量及救回率。
 *
 * 为什么单独成层：单条兜底归类在 Host，一炉坏料的分布画像在 Stats，
 * 两层分开后，调整钳位口径不会牵动汇总。
 * 适用条件：空列表返回归零汇总，不抛异常。
 */
data class MolasscaskBlankBatchStats(
    val countsByCase: Map<Int, Int>,
    val recoveredCount: Int,
    val unrecoveredCount: Int,
    val usableCount: Int,
    val total: Int
) {

    /** 救回率：救回条数 / 总条数；无记录时为零，不做除零。 */
    val recoveryRate: Double
        get() = if (total == 0) 0.0 else recoveredCount.toDouble() / total

    companion object {
        /** 空批次兜底：计数空表、各计数归零，返回对象永不 null。 */
        fun empty(): MolasscaskBlankBatchStats =
            MolasscaskBlankBatchStats(emptyMap(), 0, 0, 0, 0)
    }
}

/** 兜底汇总主持。 */
object MolasscaskBlankStats {

    fun summarize(models: List<MolasscaskBlankModel>): MolasscaskBlankBatchStats {
        if (models.isEmpty()) return MolasscaskBlankBatchStats.empty()

        val counts = HashMap<Int, Int>()
        var recovered = 0
        var unrecovered = 0
        var usable = 0

        for (model in models) {
            counts[model.caseCode] = (counts[model.caseCode] ?: 0) + 1
            if (model.recovered) {
                recovered += 1
            } else {
                unrecovered += 1
            }
            if (model.isUsable) {
                usable += 1
            }
        }

        return MolasscaskBlankBatchStats(
            countsByCase = counts,
            recoveredCount = recovered,
            unrecoveredCount = unrecovered,
            usableCount = usable,
            total = models.size
        )
    }

    /** 某类兜底条数；无记录返回零，调用方不必判空表。 */
    fun countOf(stats: MolasscaskBlankBatchStats, caseCode: Int): Int {
        return stats.countsByCase[caseCode] ?: 0
    }

    /**
     * 未救回占比：空料、零糖、全 NaN 这类挂起料的比例。
     * 为什么单独算：救回料可并入批次，未救回料要补料重称，
     * 占比高说明上游称量环节出了系统性问题，需要回看收蔗环节。
     */
    fun unrecoveredRatio(stats: MolasscaskBlankBatchStats): Double {
        if (stats.total == 0) return 0.0
        return stats.unrecoveredCount.toDouble() / stats.total
    }

    /** 可直接工序使用的料占比；无记录时为零。 */
    fun usableRatio(stats: MolasscaskBlankBatchStats): Double {
        if (stats.total == 0) return 0.0
        return stats.usableCount.toDouble() / stats.total
    }

    /** 救回料合计重量：口径取自 Host，汇总层只求和。 */
    fun recoveredWeight(models: List<MolasscaskBlankModel>): Double {
        return MolasscaskBlankHost.recoverableWeight(models)
    }

    /** 各类兜底案名对照表：案号到中文名，供台账表头抄写。 */
    fun caseNameMap(): Map<Int, String> {
        return MolasscaskBlankHost.caseRegistry().associate { it.first to it.second }
    }

    /**
     * 未救回料按案号分组：空料、零糖、全 NaN 各有多少。
     * 理由：未救回料要分类补料，笼统记一个总数看不出缺的是哪一类。
     */
    fun unrecoveredByCase(models: List<MolasscaskBlankModel>): Map<Int, Int> {
        val result = HashMap<Int, Int>()
        for (model in models) {
            if (!model.recovered) {
                result[model.caseCode] = (result[model.caseCode] ?: 0) + 1
            }
        }
        return result
    }

    /** 兜底率：六类兜底（含未救回与钳位救回）占总条数之比；合法料不计入。 */
    fun safeguardedRatio(stats: MolasscaskBlankBatchStats): Double {
        if (stats.total == 0) return 0.0
        val guarded = stats.total - stats.usableCount
        return guarded.toDouble() / stats.total
    }

    /** 某案是否有记录：供台账判断该类坏料本炉有没有出现。 */
    fun hasCase(stats: MolasscaskBlankBatchStats, caseCode: Int): Boolean {
        return (stats.countsByCase[caseCode] ?: 0) > 0
    }

    /** 归一后重量合计：六类兜底钳位后的重量总和，供批次重量对照。 */
    fun totalNormalizedWeight(models: List<MolasscaskBlankModel>): Double {
        return models.sumOf { it.weight }
    }

    /** 崩坏料占比：全 NaN 一类在总条数中的比例；无记录时为零。 */
    fun brokenRatio(models: List<MolasscaskBlankModel>): Double {
        if (models.isEmpty()) return 0.0
        val broken = models.count { MolasscaskBlankHost.isBroken(it) }
        return broken.toDouble() / models.size
    }

    /** 未救回料清单：按案号归组后回填案名，供补料台账抄写。 */
    fun unrecoveredNamed(models: List<MolasscaskBlankModel>): Map<String, Int> {
        val byCase = unrecoveredByCase(models)
        val names = caseNameMap()
        return byCase.mapKeys { (code, _) -> names[code] ?: "未定类" }
    }
}
