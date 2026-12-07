package io.legado.app.core.host.pitchpipeweight

/**
 * 双权重排序入口（Host 层）。
 * 职责：批次归一化 → 按所选方案加权 → 稳定排序 → 截 TopK。
 * 约束：空批次返回空表；非法数值在归一化层兜底，不抛异常、不返回 null。
 */
class PitchpipeWeightHost {

    /**
     * 全量打分并排序。
     * 排序口径：总分降序；总分并列时按 itemId 升序，保证同批次复算结果稳定。
     */
    fun rankAll(
        items: List<PitchpipeWeightItem>,
        scheme: PitchpipeWeightScheme
    ): List<PitchpipeWeightScore> {
        if (items.isEmpty()) {
            return emptyList()
        }
        val counts = items.map { it.bellCount.toDouble() }
        val spans = items.map { it.spanCents }
        val countMin = counts.minOrNull() ?: 0.0
        val countMax = counts.maxOrNull() ?: 0.0
        val spanMin = spans.minOrNull() ?: 0.0
        val spanMax = spans.maxOrNull() ?: 0.0

        val scored = items.map { item ->
            val normCount = PitchpipeWeightMath.normalize(item.bellCount.toDouble(), countMin, countMax)
            val normSpan = PitchpipeWeightMath.normalize(item.spanCents, spanMin, spanMax)
            val (countPart, spanPart) = PitchpipeWeightMath.weigh(normCount, normSpan, scheme)
            val total = PitchpipeWeightMath.totalOf(countPart, spanPart)
            PitchpipeWeightScore(
                itemId = item.itemId,
                bellCount = item.bellCount,
                spanCents = item.spanCents,
                normalizedCount = normCount,
                normalizedSpan = normSpan,
                countContribution = countPart,
                spanContribution = spanPart,
                totalScore = total,
                rank = 0
            )
        }

        val sorted = scored.sortedWith(
            compareByDescending<PitchpipeWeightScore> { it.totalScore }
                .thenBy { it.itemId }
        )
        return sorted.mapIndexed { index, score -> score.copy(rank = index + 1) }
    }

    /**
     * TopK 截断：k 小于等于 0 返回空表，k 大于批次长度返回全量。
     * 为什么在 Host 内钳制：调用方传入的 k 不可信，边界口径集中处理。
     */
    fun rankTopK(
        items: List<PitchpipeWeightItem>,
        scheme: PitchpipeWeightScheme,
        topK: Int
    ): List<PitchpipeWeightScore> {
        val ranked = rankAll(items, scheme)
        if (topK <= 0) {
            return emptyList()
        }
        return ranked.take(topK)
    }

    /**
     * 两套方案对照：同一批次分别打分，返回两枚序列，供注记层比较排序差异。
     * 适用条件：批次非空；两序列各自独立排序，不互相借用名次。
     */
    fun compareSchemes(items: List<PitchpipeWeightItem>):
        Map<PitchpipeWeightScheme, List<PitchpipeWeightScore>> {
        return mapOf(
            PitchpipeWeightScheme.COUNT_FIRST to rankAll(items, PitchpipeWeightScheme.COUNT_FIRST),
            PitchpipeWeightScheme.SPAN_FIRST to rankAll(items, PitchpipeWeightScheme.SPAN_FIRST)
        )
    }

    /** 单条反查：在已排序序列中按 itemId 取名次；查不到返回 0，不抛异常。 */
    fun rankOf(ranked: List<PitchpipeWeightScore>, itemId: String): Int =
        ranked.firstOrNull { it.itemId == itemId }?.rank ?: 0

    /** 方案说明文案：写出两侧权重，供注记层标明当前按哪一口径排序。 */
    fun schemeDescription(scheme: PitchpipeWeightScheme): String =
        "${scheme.label}：枚数权重 ${"%.2f".format(scheme.countWeight)}，" +
            "跨度权重 ${"%.2f".format(scheme.spanWeight)}"

    /**
     * 并列组：总分相同的条目归为一组，按 itemId 升序返回。
     * 为什么暴露并列：验收层需要确认并列时次序由 id 兜底，而不是随机。
     */
    fun tieGroupIds(ranked: List<PitchpipeWeightScore>, totalScore: Double): List<String> =
        ranked.filter { it.totalScore == totalScore }
            .map { it.itemId }
            .sorted()

    /** 贡献分解文案：枚数侧与跨度侧各占多少，总分另列，便于回源对账。 */
    fun breakdownText(score: PitchpipeWeightScore): String =
        "枚数贡献 ${"%.3f".format(score.countContribution)}，" +
            "跨度贡献 ${"%.3f".format(score.spanContribution)}，" +
            "总分 ${"%.3f".format(score.totalScore)}"

    /**
     * 双方案名次对照：逐条目给出两套方案下的名次。
     * 适用条件：批次非空；两序列各自独立排序，名次从 1 起算。
     */
    fun schemePairs(items: List<PitchpipeWeightItem>): List<PitchpipeSchemePair> {
        val byCount = rankAll(items, PitchpipeWeightScheme.COUNT_FIRST)
        val bySpan = rankAll(items, PitchpipeWeightScheme.SPAN_FIRST)
        return items.map { item ->
            PitchpipeSchemePair(
                itemId = item.itemId,
                countFirstRank = rankOf(byCount, item.itemId),
                spanFirstRank = rankOf(bySpan, item.itemId)
            )
        }
    }

    /**
     * 两条目直接对照：返回总分较高者标识；并列返回固定标识 "TIE"。
     * 为什么单独提供：注记层常需两两比较，不必拉出整批排序结果。
     */
    fun compareTwo(
        first: PitchpipeWeightItem,
        second: PitchpipeWeightItem,
        scheme: PitchpipeWeightScheme
    ): String {
        val ranked = rankAll(listOf(first, second), scheme)
        if (ranked.size < 2) {
            return ranked.firstOrNull()?.itemId ?: ""
        }
        if (ranked[0].totalScore == ranked[1].totalScore) {
            return "TIE"
        }
        return ranked[0].itemId
    }

    /** 名次归属复核：第 rank 名是否为指定条目；越界名次返回 false，不抛异常。 */
    fun holdsRank(ranked: List<PitchpipeWeightScore>, rank: Int, itemId: String): Boolean =
        ranked.firstOrNull { it.rank == rank }?.itemId == itemId
}
