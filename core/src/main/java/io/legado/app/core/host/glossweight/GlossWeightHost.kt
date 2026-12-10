package io.legado.app.core.host.glossweight

/**
 * 双权重排序 Host：按墨色浓度与耗烟两套量纲归一化后加权，输出 TopK 与贡献分解。
 *
 * 计算口径：
 * - 墨色为“越高越好”，归一化 gN = (g − min)/(max − min)；
 * - 耗烟为“越低越好”，省烟度 sN = 1 − (s − min)/(max − min)；
 * - 得分 = 墨色权重 × gN + 省烟权重 × sN；
 * - 贡献占比 = 各段得分 / 总分，总分非正时分摊为各半，避免除零。
 *
 * 除零闸口：区间极差为 0（全部相同）时归一化一律取 1.0；
 * 条目总分非正时占比取 0.5/0.5；空列表返回空结果，不抛异常、不返回 null。
 */
class GlossWeightHost {

    /**
     * 排序主入口。
     * @param entries 墨次条目列表，可为空
     * @param scheme 权重方案，均衡或省烟优先
     * @param topK 取前几名；负值按 0 处理，超过列表长度按全长收敛
     */
    fun rank(entries: List<GlossEntry>, scheme: WeightScheme, topK: Int): RankResult {
        if (entries.isEmpty()) {
            return RankResult(scheme = scheme, entries = emptyList(), topK = 0)
        }
        val k = clampK(topK, entries.size)
        val clean = entries.map { sanitize(it) }
        val glossNorm = normalizeHigh(clean.map { it.gloss })
        val sootNorm = normalizeLow(clean.map { it.soot })

        val scored = clean.mapIndexed { index, entry ->
            val gN = glossNorm[index]
            val sN = sootNorm[index]
            val glossPart = scheme.glossWeight * gN
            val sootPart = scheme.sootWeight * sN
            val score = glossPart + sootPart
            val (glossShare, sootShare) = splitShare(glossPart, sootPart)
            RankedEntry(
                entry = entry,
                score = score,
                glossPart = glossPart,
                sootPart = sootPart,
                glossShare = glossShare,
                sootShare = sootShare,
                rank = 0
            )
        }

        // 同分按编号升序兜底，保证同输入两次排序完全一致（幂等）
        val ordered = scored.sortedWith(
            compareByDescending<RankedEntry> { it.score }.thenBy { it.entry.id }
        )
        val ranked = ordered.mapIndexed { index, item -> item.copy(rank = index + 1) }
        return RankResult(
            scheme = scheme,
            entries = ranked.take(k),
            topK = k
        )
    }

    /**
     * 查询参数重载：方案与 K 由 [RankQuery] 一并给出。
     * 为什么保留这个入口：批量任务常把查询条件打包传递，避免字段错位。
     */
    fun rank(entries: List<GlossEntry>, query: RankQuery): RankResult =
        rank(entries, query.scheme, query.topK)

    /**
     * 便捷重载：默认均衡方案。
     * 适用条件：调用方未指定省烟倾向时，色泽与省烟等权比较。
     */
    fun rank(entries: List<GlossEntry>, topK: Int): RankResult =
        rank(entries, WeightScheme.BALANCED, topK)

    /**
     * 只取名次编号列表，供下拉与比对使用。
     * 返回顺序与排序结果一致；空批返回空列表。
     */
    fun rankIds(entries: List<GlossEntry>, scheme: WeightScheme, topK: Int): List<String> =
        rank(entries, scheme, topK).entries.map { it.entry.id }

    /**
     * 榜首条目；空批返回 null 之外的确定空值由上层判 result.entries 是否为空。
     * 为什么直接取第一：排序已按分数降序，首条即最优。
     */
    fun bestEntry(result: RankResult): RankedEntry? = result.entries.firstOrNull()

    /**
     * 得分分档：优 ≥0.7，中 0.4–0.7，差 <0.4。
     * 阈值固定在 Host，注记分档与排序口径分离，互不影响。
     */
    fun scoreBand(score: Double): ScoreBand = when {
        score >= BAND_EXCELLENT -> ScoreBand.EXCELLENT
        score >= BAND_FAIR -> ScoreBand.FAIR
        else -> ScoreBand.POOR
    }

    /** 暴露方案两段权重，供台账核对加权口径 */
    fun weightsOf(scheme: WeightScheme): Pair<Double, Double> =
        scheme.glossWeight to scheme.sootWeight

    /**
     * 一批条目在指定方案下的平均分。
     * 先排全长再取均分；空表返回 0.0，分母先判空。
     */
    fun averageScore(entries: List<GlossEntry>, scheme: WeightScheme): Double {
        if (entries.isEmpty()) {
            return 0.0
        }
        val result = rank(entries, scheme, entries.size)
        return result.entries.sumOf { it.score } / result.entries.size
    }

    /** 两条名次先后：前者靠前返回负，同名次返回 0 */
    fun compareRank(a: RankedEntry, b: RankedEntry): Int = a.rank.compareTo(b.rank)

    /** 结果条目数直取，等价于 entries.size，供台账快速读数 */
    fun entryCount(result: RankResult): Int = result.entries.size

    /** 方案中文名直取，避免上层自行拼枚举文案 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /** 按编号查排序条目；查不到返回 null，调用方需自行判空 */
    fun findById(result: RankResult, id: String): RankedEntry? =
        result.entries.firstOrNull { it.entry.id == id }

    /** 条目编号清单，保持排序次序，供下拉与比对直接取用 */
    fun entryIds(result: RankResult): List<String> = result.entries.map { it.entry.id }

    /** 指定名次是否落在 TopK 截断范围内；名次从 1 起，越界返回 false */
    fun isWithinTopK(rank: Int, result: RankResult): Boolean = rank in 1..result.topK

    /** 按得分档筛条目；档位判定与 [scoreBand] 同一阈值，避免两处口径漂移 */
    fun entriesByBand(result: RankResult, band: ScoreBand): List<RankedEntry> =
        result.entries.filter { scoreBand(it.score) == band }

    /**
     * TopK 收敛：负值归 0，超长按列表长度，保证 take 不越界。
     */
    private fun clampK(topK: Int, size: Int): Int = topK.coerceIn(0, size)

    /**
     * 高优量归一化：值越大越接近 1。
     * 极差为 0 时全部取 1.0，避免除以零；此时所有条目在该量纲上并列满分。
     */
    private fun normalizeHigh(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val range = max - min
        if (range <= 0.0) {
            return values.map { 1.0 }
        }
        return values.map { (it - min) / range }
    }

    /**
     * 低优量归一化为省烟度：耗烟越低越接近 1。
     * 极差为 0 时全部取 1.0，口径与 [normalizeHigh] 一致。
     */
    private fun normalizeLow(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val range = max - min
        if (range <= 0.0) {
            return values.map { 1.0 }
        }
        return values.map { 1.0 - (it - min) / range }
    }

    /**
     * 两段贡献占比拆分。
     * 总分非正（两段均为零）时各占一半；占比之和恒为 1.0。
     */
    private fun splitShare(glossPart: Double, sootPart: Double): Pair<Double, Double> {
        val total = glossPart + sootPart
        if (total <= 0.0) {
            return 0.5 to 0.5
        }
        return (glossPart / total) to (sootPart / total)
    }

    /**
     * 脏值清洗：NaN、无穷大回退为 0.0。
     * 为什么在入口统一清洗：归一化与加权都假设有限数，
     * 脏值若漏到比较环节会让整条排序结果失真，故先截获。
     */
    private fun sanitize(entry: GlossEntry): GlossEntry {
        val gloss = if (entry.gloss.isFinite()) entry.gloss else 0.0
        val soot = if (entry.soot.isFinite()) entry.soot else 0.0
        return entry.copy(gloss = gloss, soot = soot)
    }

    companion object {
        /** 优档分数线：总分达到此值记为优 */
        const val BAND_EXCELLENT = 0.7

        /** 中档分数线：达到此值但未到优档记为中 */
        const val BAND_FAIR = 0.4
    }
}
