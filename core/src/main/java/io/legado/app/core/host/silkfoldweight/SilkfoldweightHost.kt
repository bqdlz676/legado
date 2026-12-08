package io.legado.app.core.host.silkfoldweight

/**
 * 双权重排序宿主：批次内归一后加权求和；
 * 非有限、非正的分量按零处理，归一分母为零回零，全程不抛异常。
 */
class SilkfoldweightHost {

    /**
     * 入口：按指定方案排出全量榜单，并截出 TopK。
     * topK 小于等于 0 时回空 Top；大于批次大小时取全量。
     */
    fun rank(
        items: List<SilkfoldItem>,
        scheme: WeightScheme,
        topK: Int = SILK_DEFAULT_TOP_K,
    ): SilkfoldBoard {
        val areaMax = maxOfUsable(items.map { it.areaSqMm })
        val hourMax = maxOfUsable(items.map { it.workHours })

        val scored = items.map { item ->
            val areaNorm = normalize(sanitize(item.areaSqMm), areaMax)
            val hourNorm = normalize(sanitize(item.workHours), hourMax)
            val areaPart = scheme.areaWeight * areaNorm
            val hourPart = scheme.hourWeight * hourNorm
            val score = areaPart + hourPart
            val areaShare: Double
            val hourShare: Double
            if (score > 0.0) {
                areaShare = areaPart / score
                hourShare = hourPart / score
            } else {
                areaShare = 0.0
                hourShare = 0.0
            }
            SilkfoldRanked(
                rank = 0,
                item = item,
                score = score,
                areaNorm = areaNorm,
                hourNorm = hourNorm,
                areaShare = areaShare,
                hourShare = hourShare,
                schemeCode = scheme.code,
            )
        }

        val sorted = scored.sortedWith(
            compareByDescending<SilkfoldRanked> { it.score }
                .thenBy { it.item.id },
        )
        val ranked = sorted.mapIndexed { index, r -> r.copy(rank = index + 1) }
        val k = clampTopK(topK, ranked.size)
        val top = ranked.take(k)
        return SilkfoldBoard(scheme.code, ranked.size, top, ranked)
    }

    /** 两套方案并排出榜：便于对照均衡与面积优先的名次差异。 */
    fun rankBoth(items: List<SilkfoldItem>, topK: Int = SILK_DEFAULT_TOP_K):
        Map<WeightScheme, SilkfoldBoard> {
        return mapOf(
            WeightScheme.BALANCED to rank(items, WeightScheme.BALANCED, topK),
            WeightScheme.AREA_FIRST to rank(items, WeightScheme.AREA_FIRST, topK),
        )
    }

    /** 归一：值除以批次最大值；最大值非正回零，禁止除零。 */
    internal fun normalize(value: Double, max: Double): Double {
        if (max <= 0.0) return 0.0
        return value / max
    }

    /** 分量清洗：非有限或非正一律回零，保证不把 NaN 带进得分。 */
    internal fun sanitize(value: Double): Double {
        if (!value.isFinite() || value <= 0.0) return 0.0
        return value
    }

    /** 批次最大值：只取可参与计算的非正清洗后值；空批次回零。 */
    private fun maxOfUsable(values: List<Double>): Double {
        val cleaned = values.map { sanitize(it) }
        if (cleaned.isEmpty()) return 0.0
        return cleaned.maxOrNull() ?: 0.0
    }

    /** TopK 收口：小于 0 回 0，大于榜单长度回榜单长度。 */
    private fun clampTopK(topK: Int, total: Int): Int {
        if (topK <= 0) return 0
        if (topK > total) return total
        return topK
    }

    /** 单件得分估算：供单条复算；入参为批次归一后的最大值。 */
    fun scoreOne(
        item: SilkfoldItem,
        areaMax: Double,
        hourMax: Double,
        scheme: WeightScheme,
    ): Double {
        val areaNorm = normalize(sanitize(item.areaSqMm), areaMax)
        val hourNorm = normalize(sanitize(item.workHours), hourMax)
        return scheme.areaWeight * areaNorm + scheme.hourWeight * hourNorm
    }

    /** 方案按键名取回：落账字符串回枚举；识别不出回均衡方案。 */
    fun schemeOf(code: String): WeightScheme {
        return when (code) {
            WeightScheme.AREA_FIRST.code -> WeightScheme.AREA_FIRST
            else -> WeightScheme.BALANCED
        }
    }

    /**
     * 单条得分分解：返回两段绝对分量，不只给占比。
     * 分量为权重乘归一值；总分即两段之和，便于逐条复盘来源。
     */
    fun breakdown(
        item: SilkfoldItem,
        areaMax: Double,
        hourMax: Double,
        scheme: WeightScheme,
    ): ScoreBreakdown {
        val areaNorm = normalize(sanitize(item.areaSqMm), areaMax)
        val hourNorm = normalize(sanitize(item.workHours), hourMax)
        val areaPart = scheme.areaWeight * areaNorm
        val hourPart = scheme.hourWeight * hourNorm
        return ScoreBreakdown(
            item = item,
            areaNorm = areaNorm,
            hourNorm = hourNorm,
            areaPart = areaPart,
            hourPart = hourPart,
            score = areaPart + hourPart,
        )
    }

    /** 方案权重校验：两段权重和应为 1；偏离视为口径漂移。 */
    fun weightSum(scheme: WeightScheme): Double {
        return scheme.areaWeight + scheme.hourWeight
    }

    /** 清洗后的条目清单：把非有限非正分量归零，供归一与复算共用。 */
    fun cleanedItems(items: List<SilkfoldItem>): List<SilkfoldItem> {
        return items.map {
            SilkfoldItem(
                id = it.id,
                areaSqMm = sanitize(it.areaSqMm),
                workHours = sanitize(it.workHours),
            )
        }
    }

    /**
     * 两套方案名次挪动对照：from 为原榜单，to 为对照榜单。
     * delta = fromRank - toRank，正数为上升；缺名次回 0 并记 0 差值。
     */
    fun movement(
        from: SilkfoldBoard,
        to: SilkfoldBoard,
    ): List<RankMovement> {
        val toRankMap = to.all.associate { it.item.id to it.rank }
        return from.all.map { r ->
            val toRank = toRankMap[r.item.id]
            // 缺名次按哨兵 0 占位展示，但不把 0 当真实名次相减：缺席记 0 差值，避免全榜垫底被误读成最大挪动。
            RankMovement(
                id = r.item.id,
                fromRank = r.rank,
                toRank = toRank ?: 0,
                delta = if (toRank == null) 0 else r.rank - toRank,
            )
        }
    }
}
