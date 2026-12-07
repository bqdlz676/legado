package io.legado.app.core.host.scraperblank

// Stats 层：对兜底结果做类型分布与可折算率汇总，不重复归并。
// 所有比率先判空列表；归并值逐项判有限，避免 NaN 污染汇总。

/** 一批兜底结果的汇总视图。 */
data class BlankSummary(
    val total: Int,
    val defectiveCount: Int,
    val normalCount: Int,
    val resolveRatio: Double,
    val unresolvedCount: Int,
    val caseTally: Map<String, Int>
)

/** 汇总器；无状态，可重复调用。 */
class BlankStats {

    private val host = BlankHost()

    /** 空批汇总：计数与比率落零，类型分布为空表。 */
    fun empty(): BlankSummary = BlankSummary(0, 0, 0, 0.0, 0, emptyMap())

    /** 汇总一批归并结果：缺陷 / 正常计数、可折算率与类型分布一并给出。 */
    fun summarize(models: List<BlankModel>): BlankSummary {
        if (models.isEmpty()) return empty()
        val defective = host.defectiveOnly(models)
        val normal = host.normalOnly(models)
        val unresolved = models.count {
            !BlankMath.isResolvable(it.areaSafe, it.thickSafe, it.moistSafe)
        }
        val ratio = host.resolveRatio(models)
        val tally = caseTally(models).mapKeys { it.key.title }
        return BlankSummary(
            models.size,
            defective.size,
            normal.size,
            ratio,
            unresolved,
            tally
        )
    }

    /** 按缺陷类型归组计数；正常态单列，不计入六类兜底。 */
    fun caseTally(models: List<BlankModel>): Map<BlankCase, Int> {
        val tally = mutableMapOf<BlankCase, Int>()
        models.forEach { m ->
            tally[m.case] = (tally[m.case] ?: 0) + 1
        }
        return tally
    }

    /** 每类代表样本：每种类型取第一条，供抽查兜底口径是否一致。 */
    fun representativesByCase(models: List<BlankModel>): List<BlankModel> {
        val seen = mutableSetOf<BlankCase>()
        val out = mutableListOf<BlankModel>()
        models.forEach { m ->
            if (seen.add(m.case)) out.add(m)
        }
        return out
    }

    /**
     * 幂等审计：逐条归并两次并比对；全部一致返回 true。
     * 用途：兜底默认值一旦被改动，审计会立刻在测试层暴露漂移。
     */
    fun idempotencyAudit(inputs: List<BlankInput>): Boolean =
        inputs.all { host.isIdempotent(it) }

    /** 使用缺省面积兜底的条数：归并面积等于默认面积的样本数。 */
    fun areaDefaultCount(models: List<BlankModel>): Int =
        models.count { it.areaSafe == BlankConstants.AREA_DEFAULT }

    /** 使用缺省厚度兜底的条数。 */
    fun thickDefaultCount(models: List<BlankModel>): Int =
        models.count { it.thickSafe == BlankConstants.THICK_DEFAULT }

    /** 使用缺省含水率兜底的条数。 */
    fun moistDefaultCount(models: List<BlankModel>): Int =
        models.count { it.moistSafe == BlankConstants.MOIST_DEFAULT }

    /** 缺陷样本归并面积合计：供对照正常批面积量级。 */
    fun defectiveSafeAreaTotal(models: List<BlankModel>): Double =
        host.defectiveOnly(models).sumOf { it.areaSafe }

    /** 归并面积分档：残片 / 常幅 / 大张；档界取经验区间三分，残缺归并值同样可分。 */
    fun areaBand(model: BlankModel): String = when {
        model.areaSafe < 1.0 -> "残片"
        model.areaSafe <= 5.0 -> "常幅"
        else -> "大张"
    }

    /** 归并面积分档计数：三档分别统计，便于看兜底后面积结构。 */
    fun areaBandTally(models: List<BlankModel>): Map<String, Int> {
        val bands = listOf("残片", "常幅", "大张")
        return bands.associateWith { label -> models.count { areaBand(it) == label } }
    }

    /** 归并含水率分档：偏干 / 适中 / 偏湿；与形制模块档界一致。 */
    fun moistBand(model: BlankModel): String = when {
        model.moistSafe < 0.35 -> "偏干"
        model.moistSafe <= 0.60 -> "适中"
        else -> "偏湿"
    }

    /** 归并含水率分档计数。 */
    fun moistBandTally(models: List<BlankModel>): Map<String, Int> {
        val bands = listOf("偏干", "适中", "偏湿")
        return bands.associateWith { label -> models.count { moistBand(it) == label } }
    }

    /** 各类型缺省值使用条数：返回类型标题到三项缺省命中数的对照。 */
    fun defaultUsageByCase(models: List<BlankModel>): Map<String, Map<String, Int>> {
        return host.defectiveOnly(models).groupBy { it.case.title }.mapValues { (_, list) ->
            mapOf(
                "面积缺省" to list.count { it.areaSafe == BlankConstants.AREA_DEFAULT },
                "厚度缺省" to list.count { it.thickSafe == BlankConstants.THICK_DEFAULT },
                "含水率缺省" to list.count { it.moistSafe == BlankConstants.MOIST_DEFAULT }
            )
        }
    }

    /** 归并摘要清单：逐条压成四元组，供留档索引使用。 */
    fun resolutionTuples(models: List<BlankModel>): List<Quadruple> =
        models.map { host.resolutionTuple(it) }

    /** 审计记录：汇总视图加上幂等结论，一次性带出留档所需字段。 */
    fun auditRecord(models: List<BlankModel>, inputs: List<BlankInput>): BlankAudit = BlankAudit(
        summary = summarize(models),
        idempotent = host.batchIdempotent(inputs),
        areaBand = areaBandTally(models),
        moistBand = moistBandTally(models)
    )
}

/** 审计记录值对象：汇总视图、幂等结论与两张分档表并列，不嵌套可变状态。 */
data class BlankAudit(
    val summary: BlankSummary,
    val idempotent: Boolean,
    val areaBand: Map<String, Int>,
    val moistBand: Map<String, Int>
)
