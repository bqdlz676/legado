package io.legado.app.core.host.scoopweight

import kotlin.math.isFinite

/**
 * 双权重排序主机（weight 包执行层）。
 *
 * 打分口径：承重、精度各自归一化到 0..1，再按方案权重拆成两段；总分两段相加。
 * 为什么先归一化再加权：承重单位是千克、精度是百分制，量纲不同，直接加权会被大量纲压死。
 * 两套方案权重和均为 1，总分都落在 0..1，方案之间可比。
 */
class ScoopWeightHost {

    /** 按方案 code 取权重；未知 code 回退承重优先方案，不抛异常。 */
    fun schemeOf(code: String): ScoopWeightScheme {
        return BUILTIN_SCHEMES.firstOrNull { it.code == code } ?: BUILTIN_SCHEMES.first()
    }

    /**
     * 全表打分排序。
     * 坏值先清洗：NaN 归 0、负值归 0、精度超百分制截到 100；清洗后再归一化。
     * 并列分时保持入参先后（稳定排序），避免同分行次乱跳。
     */
    fun rankAll(items: List<ScoopWeightItem>, schemeCode: String): List<ScoopWeightRanked> {
        if (items.isEmpty()) {
            return emptyList()
        }
        val scheme = schemeOf(schemeCode)
        val clean = items.map { sanitize(it) }
        val maxLoad = clean.maxOf { it.loadKg }
        val ranked = clean.map { item ->
            val loadNorm = if (maxLoad > 0.0) item.loadKg / maxLoad else 0.0
            val precNorm = item.precisionScore / PRECISION_FULL_SCORE
            val loadSegment = scheme.wLoad * loadNorm
            val precSegment = scheme.wPrecision * precNorm
            ScoopWeightRanked(
                item = item,
                loadNorm = loadNorm,
                precNorm = precNorm,
                loadSegment = loadSegment,
                precSegment = precSegment,
                totalScore = loadSegment + precSegment,
                rank = 0,
            )
        }
        val ordered = ranked.sortedByDescending { it.totalScore }
        return ordered.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }

    /** 取 TopK：K 小于等于 0 或超出表长时按表长截断，返回确定列表。 */
    fun takeTopK(items: List<ScoopWeightItem>, topK: Int, schemeCode: String): List<ScoopWeightRanked> {
        val ordered = rankAll(items, schemeCode)
        if (topK <= 0 || ordered.isEmpty()) {
            return emptyList()
        }
        return ordered.take(topK)
    }

    /** 入参清洗：保证下游只碰有限非负数值；清洗规则在注释里写明适用条件。 */
    private fun sanitize(item: ScoopWeightItem): ScoopWeightItem {
        val load = when {
            !item.loadKg.isFinite() -> 0.0
            item.loadKg < 0.0 -> 0.0
            else -> item.loadKg
        }
        val precision = when {
            !item.precisionScore.isFinite() -> 0.0
            item.precisionScore < 0.0 -> 0.0
            item.precisionScore > PRECISION_FULL_SCORE -> PRECISION_FULL_SCORE
            else -> item.precisionScore
        }
        return item.copy(loadKg = load, precisionScore = precision)
    }

    /** 两套方案对同一批器物分别排序，供统计层算 TopK 重合度。 */
    fun rankByBothSchemes(items: List<ScoopWeightItem>): Pair<List<ScoopWeightRanked>, List<ScoopWeightRanked>> {
        return rankAll(items, SCHEME_LOAD_FIRST) to rankAll(items, SCHEME_PRECISION_FIRST)
    }

    /**
     * 单件总分：归一化后按方案加权。
     * 与 rankAll 同口径，供外层不展开全表时快速估分；坏值清洗规则与主流程一致。
     */
    fun scoreOf(item: ScoopWeightItem, schemeCode: String): Double {
        val scheme = schemeOf(schemeCode)
        val load = if (item.loadKg.isFinite() && item.loadKg > 0.0) item.loadKg else 0.0
        val prec = if (item.precisionScore.isFinite()) item.precisionScore.coerceIn(0.0, PRECISION_FULL_SCORE) else 0.0
        return scheme.wLoad * (if (load > 0.0) load / safeMaxLoad(item) else 0.0) + scheme.wPrecision * (prec / PRECISION_FULL_SCORE)
    }

    /** 单件两段占比：总分作分母，总分为 0 时两段各记 0，避免除零。 */
    fun segmentBreakdown(entry: ScoopWeightRanked): SegmentBreakdown {
        val total = entry.totalScore
        if (total <= 0.0) {
            return SegmentBreakdown(0.0, 0.0)
        }
        return SegmentBreakdown(
            loadShare = entry.loadSegment / total,
            precShare = entry.precSegment / total,
        )
    }

    /** 取某方案下得分最高的器物；空表返回 null，调用方兜底。 */
    fun bestItem(items: List<ScoopWeightItem>, schemeCode: String): ScoopWeightItem? {
        return rankAll(items, schemeCode).firstOrNull()?.item
    }

    /** 名次标识列表：只回 id，供报表与重合度对照，不夹带打分细节。 */
    fun rankIds(items: List<ScoopWeightItem>, schemeCode: String): List<String> {
        return rankAll(items, schemeCode).map { it.item.id }
    }

    /** 单条记录在其方案中的两段得分是否都非负；用于自检打分不出现负贡献。 */
    fun hasNonNegativeSegments(entry: ScoopWeightRanked): Boolean {
        return entry.loadSegment >= 0.0 && entry.precSegment >= 0.0
    }

    /** 兜底最大承重：单件估分时没有全表样本，退用自身承重作分母，避免除零。 */
    private fun safeMaxLoad(item: ScoopWeightItem): Double {
        return if (item.loadKg > 0.0) item.loadKg else 1.0
    }

    /** 清洗后的器物表：坏值已规整，打分与展示共用同一份干净输入。 */
    fun sanitizedItems(items: List<ScoopWeightItem>): List<ScoopWeightItem> {
        return items.map { sanitize(it) }
    }

    /** 承重归一化序列（0..1）；全表最大承重为 0 时全部记 0。 */
    fun normalizedLoads(items: List<ScoopWeightItem>): List<Double> {
        val clean = sanitizedItems(items)
        val maxLoad = clean.maxOf { it.loadKg }
        return clean.map { if (maxLoad > 0.0) it.loadKg / maxLoad else 0.0 }
    }

    /** 精度归一化序列（0..1）；超百分制已截顶，负值已归 0。 */
    fun normalizedPrecisions(items: List<ScoopWeightItem>): List<Double> {
        return sanitizedItems(items).map { it.precisionScore / PRECISION_FULL_SCORE }
    }

    /** 方案标签：对外展示用，未知 code 回退后标签与实际权重方案保持一致。 */
    fun schemeLabel(schemeCode: String): String = schemeOf(schemeCode).label

    /** 方案承重权重取值；供外层核对权重方案，不暴露内部方案对象。 */
    fun schemeLoadWeight(schemeCode: String): Double = schemeOf(schemeCode).wLoad

    /** 方案精度权重取值；与承重权重互补，二者之和恒为 1。 */
    fun schemePrecisionWeight(schemeCode: String): Double = schemeOf(schemeCode).wPrecision

    /** 全部内置方案 code；配置层列举可切方案时用。 */
    fun availableSchemeCodes(): List<String> = BUILTIN_SCHEMES.map { it.code }
}
