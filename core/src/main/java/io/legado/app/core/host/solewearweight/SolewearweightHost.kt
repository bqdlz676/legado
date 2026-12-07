package io.legado.app.core.host.solewearweight

/**
 * 双权重排序 Host：归一化 → 加权 → TopK 截断 → 贡献分解。
 * 为什么不改动原列表：排序是只读核算，调用方后续还要复用原单，Host 内必须复制后再排。
 * 适用条件：无状态可并发；空批次与非法条目均返回确定结果，禁止抛异常。
 */
class SolewearweightHost {

    /**
     * 主入口：按指定方案对鞋品排序并截断 TopK。
     * 为什么先归一化再加权：耐穿与工时量纲不同，直接加权会让量纲大的一段压过另一段。
     * 适用条件：items 可为空；k 越界自动截断到 [1, 条目数]。
     */
    fun rank(items: List<SolewearweightItem>, scheme: WeightScheme, k: Int): RankResult {
        if (items.isEmpty()) {
            // 空批次返回空结果对象，entries 为空列表，避免下游判空。
            return RankResult(
                ok = true,
                scheme = scheme,
                requestedK = k,
                entries = emptyList(),
                note = "待排清单为空"
            )
        }
        // 复制原列表：后续排序不回写调用方集合。
        val copy = items.toList()
        // 工时极值只取合法值；非法工时在 workScore 中单独兜底，不污染归一区间。
        val validHours = copy.map { it.workHours }.filter { it.isFinite() && it >= 0.0 }
        val minHours = validHours.minOrNull() ?: 0.0
        val maxHours = validHours.maxOrNull() ?: 0.0
        val scored = copy.map { item ->
            val durScore = durabilityScore(item.durability)
            val workScore = workScore(item.workHours, minHours, maxHours)
            val composite = scheme.wDurability * durScore + scheme.wWork * workScore
            val shares = shareOf(scheme, durScore, workScore, composite)
            RankEntry(
                rank = 0,
                item = item,
                durabilityScore = durScore,
                workScore = workScore,
                composite = composite,
                durabilityShare = shares.first,
                workShare = shares.second
            )
        }
        // 综合分降序；同分按 id 升序兜底，保证同输入两次排序次序一致。
        val ordered = scored.sortedWith(compareByDescending<RankEntry> { it.composite }.thenBy { it.item.id })
        val limit = clampK(k, ordered.size)
        val top = ordered.take(limit).mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        return RankResult(
            ok = true,
            scheme = scheme,
            requestedK = k,
            entries = top,
            note = "按${scheme.label}方案排序，Top$limit"
        )
    }

    /**
     * 耐穿得分：钳到 [0,100]，非有限值兜底零分。
     * 为什么兜底零分：耐穿指数缺失按最不耐穿处理，不参与优选。
     */
    fun durabilityScore(durability: Double): Double {
        if (!durability.isFinite()) {
            return SolewearweightBounds.SCORE_ZERO
        }
        return durability.coerceIn(SolewearweightBounds.SCORE_ZERO, SolewearweightBounds.DURABILITY_MAX)
    }

    /**
     * 工时得分：批次内 min-max 归一，工时越少得分越高。
     * 为什么反向归一：工时是成本项，最优工时给满分、最差工时给零分。
     * 适用条件：全员工时相同时全部满分，避免除零；非法工时按最差工时兜底。
     */
    fun workScore(workHours: Double, minHours: Double, maxHours: Double): Double {
        if (!workHours.isFinite() || workHours < 0.0) {
            return SolewearweightBounds.SCORE_ZERO
        }
        if (maxHours == minHours) {
            // 工时无差别时不给零分：大家同耗工，工时段不形成区分。
            return SolewearweightBounds.SCORE_FULL
        }
        val ratio = (maxHours - workHours) / (maxHours - minHours)
        return SolewearweightBounds.SCORE_ZERO + ratio * SolewearweightBounds.SCORE_FULL
    }

    /**
     * 贡献占比：两段加权得分各占综合分的比例。
     * 为什么综合分为零时占比兜底 0：综合分零说明两段都没贡献，不能用零除零算出 NaN。
     */
    fun shareOf(scheme: WeightScheme, durScore: Double, workScore: Double, composite: Double): Pair<Double, Double> {
        if (composite <= 0.0) {
            return 0.0 to 0.0
        }
        val durShare = (scheme.wDurability * durScore) / composite
        val workShare = (scheme.wWork * workScore) / composite
        return durShare to workShare
    }

    /**
     * TopK 边界截断：k 小于 1 取 1，大于条目数取条目数。
     * 为什么不抛异常：调用方传错 K 属常见误操作，截断比中断排序更稳妥。
     */
    fun clampK(k: Int, size: Int): Int {
        if (size == 0) {
            return 0
        }
        return k.coerceIn(1, size)
    }

    /**
     * 单条综合分：供复核与批量回算，不经过排序截断。
     * 为什么单独暴露：验收要逐条核对综合分公式，不能只能从 TopK 结果反推。
     */
    fun compositeOf(item: SolewearweightItem, scheme: WeightScheme): Double {
        val durScore = durabilityScore(item.durability)
        // 单件孤立核算时无批次可归一，工时按满分记，非法工时记零分。
        val workScore = if (item.workHours.isFinite() && item.workHours >= 0.0) 100.0 else 0.0
        return scheme.wDurability * durScore + scheme.wWork * workScore
    }

    /**
     * 只按耐穿指数降序：作为双权重排序的对照基线。
     * 为什么给单维基线：双权重若与单维基线偏差过大，便于排查权重是否失效。
     */
    fun durabilityOnlyRank(items: List<SolewearweightItem>): List<String> =
        items.sortedWith(compareByDescending<SolewearweightItem> { it.durability }.thenBy { it.id })
            .map { it.id }

    /**
     * 只按工时升序：省工优先的单维基线。
     */
    fun workEfficientRank(items: List<SolewearweightItem>): List<String> =
        items.sortedWith(compareBy<SolewearweightItem> { it.workHours }.thenBy { it.id })
            .map { it.id }

    /**
     * 榜首条目：空批次返回 null，供统计层安全取首条。
     */
    fun topEntry(result: RankResult): RankEntry? = result.entries.firstOrNull()

    /**
     * 两套方案综合分差值：同一鞋品在耐穿优先下相对均衡下的分差。
     * 为什么算差值：调权重时要看哪类鞋品获益最大，差值比绝对值更直观。
     */
    fun schemeDelta(item: SolewearweightItem): Double {
        val balanced = compositeOf(item, WeightScheme.BALANCED)
        val durable = compositeOf(item, WeightScheme.DURABILITY_FIRST)
        return durable - balanced
    }

    /**
     * 耐穿达标清单：耐穿指数不低于阈值的条目，供挑主力耐穿鞋款。
     * 为什么按阈值过滤：双权重排序看综合，单维达标清单另作备货参考。
     */
    fun durableThresholdItems(items: List<SolewearweightItem>, minDurability: Double): List<SolewearweightItem> =
        items.filter { it.durability >= minDurability }

    /**
     * 工时极值：返回最省工与最费工工时，空清单返回 0 对。
     * 为什么单独取极值：归一化基线与排产预估都要用到工时上下界。
     */
    fun workHourExtremes(items: List<SolewearweightItem>): Pair<Double, Double> {
        val valid = items.map { it.workHours }.filter { it.isFinite() && it >= 0.0 }
        if (valid.isEmpty()) {
            return 0.0 to 0.0
        }
        return (valid.minOrNull() ?: 0.0) to (valid.maxOrNull() ?: 0.0)
    }

    /**
     * 完整得分表：不截断 TopK，返回全部条目得分供逐条复核。
     * 为什么给全表：验收要核对每条贡献分解，TopK 之外的条目不能成为盲区。
     */
    fun scoreTable(items: List<SolewearweightItem>, scheme: WeightScheme): List<RankEntry> =
        rank(items, scheme, items.size).entries

    /**
     * 榜首与榜尾综合分差：拉开差距说明排序区分度足够。
     * 为什么看分差：分差过小说明权重没拉开档位，需复核归一化是否失效。
     */
    fun compositeGap(result: RankResult): Double {
        if (result.entries.size < 2) {
            return 0.0
        }
        val top = result.entries.first().composite
        val bottom = result.entries.last().composite
        return top - bottom
    }

    /**
     * 耐穿占比最高条目 id：看综合分最靠耐穿支撑的是哪一款。
     */
    fun mostDurabilityDriven(result: RankResult): String =
        result.entries.maxByOrNull { it.durabilityShare }?.item?.id ?: ""
}
