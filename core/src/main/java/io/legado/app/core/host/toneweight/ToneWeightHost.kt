package io.legado.app.core.host.toneweight


/**
 * 双权重排序入口（toneweight Host）。
 *
 * 合成口径：音色取正向归一，耗木取反向归一（越省料得分越高），两套方案可切。
 * 非法候选剔除到 rejected 名单，不抛异常；总分接近 0 时贡献占比按 0 兜底，防除零。
 */
class ToneWeightHost {

    /** 评分归一上限：亮度与耗木都按百分制录入。 */
    private val scoreScale = 100.0

    /**
     * 校验单条候选。
     *
     * 校验顺序：先查空标识，再查 NaN，最后查区间。
     * 为什么空标识先判：没有 id 的候选即使分数有效也无法回指实物，排进榜单会造成错配。
     * 返回 null 表示通过；返回字符串即剔除原因。
     */
    fun validate(candidate: ToneCandidate): String? {
        if (candidate.id.isBlank()) {
            return "候选标识为空"
        }
        if (candidate.brightness.isNaN() || candidate.woodCost.isNaN()) {
            return "评分含 NaN"
        }
        if (candidate.brightness < 0.0 || candidate.woodCost < 0.0) {
            return "评分不允许为负"
        }
        if (candidate.brightness > scoreScale || candidate.woodCost > scoreScale) {
            return "评分超出百分制上限"
        }
        return null
    }

    /** 音色归一：亮度除以百分制，落在 0..1。 */
    fun brightnessNorm(brightness: Double): Double {
        return (brightness / scoreScale).coerceIn(0.0, 1.0)
    }

    /** 耗木反向归一：1 - 耗木/百分制，越省料越接近 1。 */
    fun woodNorm(woodCost: Double): Double {
        return (1.0 - woodCost / scoreScale).coerceIn(0.0, 1.0)
    }

    /**
     * 合成总分。
     *
     * 公式：score = w亮·亮归一 + w木·木反向归一。
     * 为什么耗木要反向：耗木是成本项，成本越低越该排前，直接进加权会把费料候选排到前面。
     * 权重之和不必等于 1：方案内两权配合即可，总分仍落在 0..1。
     */
    fun composeScore(brightNorm: Double, woodNorm: Double, scheme: WeightScheme): Double {
        val brightPart = scheme.brightnessWeight * brightNorm
        val woodPart = scheme.woodWeight * woodNorm
        return (brightPart + woodPart).coerceIn(0.0, 1.0)
    }

    /**
     * 单条贡献分解。
     *
     * 占比 = 各段原始得分 / 总分。总分小于等于 0 时两段占比都记 0：
     * 为什么不按权重硬摊：零分候选本身不具备比较意义，硬摊会造出虚假贡献。
     */
    fun decompose(brightPart: Double, woodPart: Double, score: Double): Pair<Double, Double> {
        if (score <= 0.0) {
            return 0.0 to 0.0
        }
        val brightShare = (brightPart / score).coerceIn(0.0, 1.0)
        val woodShare = (woodPart / score).coerceIn(0.0, 1.0)
        return brightShare to woodShare
    }

    /**
     * 分数档位判语。
     *
     * 档位：≥0.75 优，0.50–0.75 良，<0.50 省木档以下。
     * 边界归属写死：0.75 归“良”而不是优，0.50 归“普通”而不是良；
     * 临界分数按偏低一档记注，避免榜单把临界候选高估成优选。
     */
    fun scoreBand(score: Double): String {
        return when {
            score >= 0.75 -> "优"
            score >= 0.50 -> "良"
            else -> "普通"
        }
    }

    /**
     * 贡献主导段判语。
     *
     * 比较音色段与耗木段占比：谁占比高谁主导；两者接近时记“均衡”。
     * 为什么要标主导段：选型时若音色主导，复核亮度；若耗木主导，复核省木余量。
     * 零分候选两段占比都为 0，记“无主导”。
     */
    fun dominanceLabel(entry: RankedEntry): String {
        if (entry.score <= 0.0) {
            return "无主导"
        }
        val diff = entry.brightnessShare - entry.woodShare
        // 临界差 0.10 归均衡；容差带宽远小于相邻判语间隔，避免 FP 抖动把等权候选推入主导档。
        val eps = 1e-9
        return when {
            diff > 0.10 + eps -> "音色主导"
            diff < -0.10 - eps -> "省木主导"
            else -> "均衡"
        }
    }

    /**
     * 榜首与次席分差。
     *
     * 分差用于判断榜首是否稳健：分差过小说明名次易被反超。
     * 榜单不足两条返回 0；分数均为 0 时分差也记 0，不出现负差。
     */
    fun topScoreGap(result: ToneWeightResult): Double {
        if (result.entries.size < 2) {
            return 0.0
        }
        val gap = result.entries[0].score - result.entries[1].score
        // 分差下限兜底 0：用 Double 成员 coerceAtLeast，不依赖 kotlin.math 标量函数。
        return gap.coerceAtLeast(0.0)
    }

    /**
     * 按剔除原因分组计数。
     *
     * 为什么分组统计：批量选型时能看出失败是评分越界还是标识缺失，
     * 便于针对性补录，而不是只看一个剔除总数。
     */
    fun rejectReasonCounts(result: ToneWeightResult): Map<String, Int> {
        val counts = linkedMapOf<String, Int>()
        for (rejected in result.rejected) {
            counts[rejected.reason] = (counts[rejected.reason] ?: 0) + 1
        }
        return counts
    }

    /**
     * 排序总入口。
     *
     * 流程：逐条校验 → 通过者算分段分与总分 → 按总分降序 → 取前 K。
     * K 小于 0 记 0，大于候选数记候选数，保证榜单长度确定。
     * 同分时按 id 字典序破并列，避免榜单次序随输入顺序漂移。
     */
    fun rank(
        candidates: List<ToneCandidate>,
        scheme: WeightScheme,
        topK: Int
    ): ToneWeightResult {
        val accepted = mutableListOf<RankedEntry>()
        val rejected = mutableListOf<RejectedCandidate>()

        for (candidate in candidates) {
            val problem = validate(candidate)
            if (problem != null) {
                rejected.add(RejectedCandidate(candidate.id, problem))
                continue
            }
            val brightNorm = brightnessNorm(candidate.brightness)
            val woodNorm = woodNorm(candidate.woodCost)
            val brightPart = scheme.brightnessWeight * brightNorm
            val woodPart = scheme.woodWeight * woodNorm
            val score = (brightPart + woodPart).coerceIn(0.0, 1.0)
            val shares = decompose(brightPart, woodPart, score)
            val entry = RankedEntry(
                id = candidate.id,
                score = score,
                brightnessShare = shares.first,
                woodShare = shares.second,
                rank = 0,
                scheme = scheme
            )
            entry.brightnessRaw = brightPart
            entry.woodRaw = woodPart
            accepted.add(entry)
        }

        val sorted = accepted.sortedWith(
            compareByDescending<RankedEntry> { it.score }.thenBy { it.id }
        )
        val limit = topK.coerceIn(0, sorted.size)
        val top = sorted.take(limit).mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }
        return ToneWeightResult(
            entries = top,
            rejected = rejected,
            scheme = scheme
        )
    }
}
