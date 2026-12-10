package io.legado.app.core.host.sealpatternweight

/**
 * 排序 Host：归一化、加权打分、贡献分解、TopK 截取一条龙。
 * 约束：空列表返回空结果不抛异常；坏数据按最差归一处理并在 note 标明；TopK 越界自动收敛。
 */
class SealPatternWeightHost {

    /**
     * 主入口：items 候选列表，scheme 权重方案，topK 取榜前 K。
     * K 小于等于 0 时 topK 为空但全量明细仍返回；K 大于条目数时取全部。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): WeightResult {
        if (items.isEmpty()) {
            return WeightResult(
                scheme = scheme,
                ranked = emptyList(),
                topK = emptyList(),
                totalItems = 0,
                note = "空候选列表"
            )
        }

        val finiteMinutes = items.map { it.minutes }.filter { WeightMath.isFinite(it) }
        val finiteGrams = items.map { it.grams }.filter { WeightMath.isFinite(it) }
        val minM = finiteMinutes.minOrNull() ?: 0.0
        val maxM = finiteMinutes.maxOrNull() ?: 0.0
        val minG = finiteGrams.minOrNull() ?: 0.0
        val maxG = finiteGrams.maxOrNull() ?: 0.0

        var badCount = 0
        val scored = items.map { item ->
            val mNorm = if (WeightMath.isFinite(item.minutes)) {
                WeightMath.normalizeHigh(item.minutes, minM, maxM)
            } else {
                badCount += 1
                0.0
            }
            val gNorm = if (WeightMath.isFinite(item.grams)) {
                WeightMath.normalizeLow(item.grams, minG, maxG)
            } else {
                badCount += 1
                0.0
            }
            val score = WeightMath.scoreOf(mNorm, gNorm, scheme)
            val shares = WeightMath.shareOf(mNorm, gNorm, scheme, score)
            WeightRanked(
                rank = 0,
                id = item.id,
                name = item.name,
                minutes = item.minutes,
                grams = item.grams,
                score = score,
                minutesShare = shares.first,
                powderShare = shares.second
            )
        }

        // 同分按 id 字典序兜底，保证排序结果可复现；综合分降序为主键。
        val sorted = scored.sortedWith(
            compareByDescending<WeightRanked> { it.score }.thenBy { it.id }
        ).mapIndexed { index, r -> r.copy(rank = index + 1) }

        val k = when {
            topK <= 0 -> 0
            topK > sorted.size -> sorted.size
            else -> topK
        }
        val top = sorted.take(k)
        val note = if (badCount > 0) "含 $badCount 个非有限数据分量，已按最差归一" else "ok"

        return WeightResult(
            scheme = scheme,
            ranked = sorted,
            topK = top,
            totalItems = sorted.size,
            note = note
        )
    }

    /** 便捷重载：默认均衡方案取榜前五。 */
    fun rank(items: List<WeightItem>): WeightResult = rank(items, WeightScheme.BALANCED, 5)

    /** 省粉优先方案一键排序，便于上层切换工艺偏好。 */
    fun rankPowderSaving(items: List<WeightItem>, topK: Int): WeightResult =
        rank(items, WeightScheme.POWDER_SAVING, topK)

    /** 榜单首位：空列表返回 null 由调用方判空；此处只做查询，不构造兜底对象。 */
    fun first(result: WeightResult): WeightRanked? = result.topK.firstOrNull()

    /** 方案切换对照：同一批候选在两套方案下的榜首 id，供比较偏好差异。 */
    fun compareSchemes(items: List<WeightItem>): Pair<String?, String?> {
        val balanced = rank(items, WeightScheme.BALANCED, 1)
        val saving = rank(items, WeightScheme.POWDER_SAVING, 1)
        return balanced.topK.firstOrNull()?.id to saving.topK.firstOrNull()?.id
    }

    /** 单条评级：综合分落档，分数非有限值时归备选。 */
    fun bandOf(ranked: WeightRanked): RankBand =
        if (!ranked.score.isFinite()) RankBand.BACKUP else RankBand.of(ranked.score)

    /** 全量分档计数：按优选 / 可用 / 备选归集，份额分母为全量条目数。 */
    fun bandCounts(result: WeightResult): List<BandCount> {
        val total = result.ranked.size
        return RankBand.entries.map { band ->
            val count = result.ranked.count { bandOf(it) == band }
            val share = if (total == 0) 0.0 else count.toDouble() / total
            BandCount(band = band, count = count, share = share)
        }
    }

    /** 方案配置自检：权重和是否为 1，防止手改权重后量纲失衡。 */
    fun schemeValid(scheme: WeightScheme): Boolean = WeightMath.weightSumValid(scheme)

    /** 时长最优条目：燃时最长者；坏数据不参与，空列表返回 null。 */
    fun bestMinutes(result: WeightResult): WeightRanked? =
        result.ranked.filter { it.minutes.isFinite() }.maxByOrNull { it.minutes }

    /** 粉量最省条目：grams 最小者；坏数据不参与，空列表返回 null。 */
    fun bestPowder(result: WeightResult): WeightRanked? =
        result.ranked.filter { it.grams.isFinite() }.minByOrNull { it.grams }
}
