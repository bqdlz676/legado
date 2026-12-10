package io.legado.app.core.host.griphandleweight

/**
 * 双权重排序 Host：校验批次 → 分项 min-max 归一化 → 按方案加权打分 → 品级归档 → 排名截断 TopK。
 * 排名先按分数降序，并列时按 id 升序兜底，保证同批次重复排序结果一致（幂等）。
 */
object GriphandleWeightHost {

    /**
     * 排序主入口：先校验批次再归一化加权，校验收口在入口避免坏数据进入打分。
     * @param items 批次条目；@param scheme 权重方案；@param k 榜长，自动夹到 1..条目数。
     */
    fun rank(
        items: List<GriphandleWeightItem>,
        scheme: GriphandleWeightScheme,
        k: Int
    ): GriphandleWeightResult {
        val badCode = validate(items)
        if (badCode != null) {
            return GriphandleWeightResult(
                code = badCode,
                scheme = scheme.label,
                topK = emptyList(),
                total = items.size,
                message = explain(badCode)
            )
        }
        val loads = items.map { it.safetyLoadN }
        val hours = items.map { it.laborHours }
        val loadMin = loads.minOrNull() ?: 0.0
        val loadMax = loads.maxOrNull() ?: 0.0
        val hourMin = hours.minOrNull() ?: 0.0
        val hourMax = hours.maxOrNull() ?: 0.0

        val ranked = items.map { item ->
            val nLoad = normalize(item.safetyLoadN, loadMin, loadMax)
            // 工时为成本项：归一化后取补，工时越短，工时段得分越高；
            // 批次内工时全同（极差为零）时不构成区分度，工时段同样回满分。
            val nHourGood = if (hourMax <= hourMin) 1.0 else 1.0 - normalize(item.laborHours, hourMin, hourMax)
            val loadPart = scheme.weightLoad * nLoad
            val hourPart = scheme.weightHour * nHourGood
            val score = loadPart + hourPart
            // 贡献分解：两段各占总分多少；总分零（理论上只在全零批次出现）时两段回 0，不除零。
            val loadShare = if (score > 0.0) loadPart / score else 0.0
            val hourShare = if (score > 0.0) hourPart / score else 0.0
            val band = GriphandleBand.of(score)
            val weak = item.safetyLoadN < GriphandleWeightLimits.WEAK_LOAD_N
            GriphandleWeightEntry(
                rank = 0,
                id = item.id,
                score = score,
                loadShare = loadShare,
                hourShare = hourShare,
                bandLabel = band.label,
                weakFlag = weak
            )
        }.sortedWith(compareByDescending<GriphandleWeightEntry> { it.score }.thenBy { it.id })

        val safeK = when {
            k <= 0 -> 1
            k > ranked.size -> ranked.size
            else -> k
        }
        val top = ranked.take(safeK).mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }
        return GriphandleWeightResult(
            code = GriphandleWeightCodes.OK,
            scheme = scheme.label,
            topK = top,
            total = ranked.size,
            message = "按${scheme.label}方案排出 ${top.size} 件榜内杖品，贡献占比已逐条分解。"
        )
    }

    /** 全量名次表：id → 1 起步名次，供两套方案比对位次变化；错误批次回空表。 */
    fun rankMap(
        items: List<GriphandleWeightItem>,
        scheme: GriphandleWeightScheme
    ): Map<String, Int> {
        if (validate(items) != null) return emptyMap()
        val result = rank(items, scheme, items.size)
        return result.topK.associate { it.id to it.rank }
    }

    /** 两套方案的平均位次移动：只取两表共有条目，位次差绝对值平均；
     *  数值越大说明排序结论对权重选择越敏感，定稿前需复核口径。空交集回 0，不除零。 */
    fun averageRankShift(
        first: Map<String, Int>,
        second: Map<String, Int>
    ): Double {
        val common = first.keys.intersect(second.keys)
        if (common.isEmpty()) return 0.0
        val sum = common.sumOf { kotlin.math.abs((first[it] ?: 0) - (second[it] ?: 0)) }
        return sum.toDouble() / common.size
    }

    /** 两套方案并排比对：名次一致数、平均位次移动与两方案全量顺序一并返回；
     *  校验失败回空比对，不抛异常。 */
    fun compareSchemes(items: List<GriphandleWeightItem>): GriphandleSchemeComparison {
        if (validate(items) != null) {
            return GriphandleSchemeComparison(0, 0.0, emptyList(), emptyList())
        }
        val balancedMap = rankMap(items, GriphandleWeightScheme.BALANCED)
        val loadFirstMap = rankMap(items, GriphandleWeightScheme.LOAD_FIRST)
        val agreement = balancedMap.keys.intersect(loadFirstMap.keys)
            .count { balancedMap[it] == loadFirstMap[it] }
        val shift = averageRankShift(balancedMap, loadFirstMap)
        val balancedTop = rank(items, GriphandleWeightScheme.BALANCED, items.size)
            .topK.map { it.id }
        val loadFirstTop = rank(items, GriphandleWeightScheme.LOAD_FIRST, items.size)
            .topK.map { it.id }
        return GriphandleSchemeComparison(agreement, shift, balancedTop, loadFirstTop)
    }

    /** 可用权重方案标签清单：供界面或注记枚举可切换方案，与枚举顺序保持一致。 */
    fun schemeLabels(): List<String> = GriphandleWeightScheme.values().map { it.label }

    /** 承重弱线条目：安全承重低于弱线阈值的杖品编号，供复检清单直接取用。 */
    fun weakItemIds(items: List<GriphandleWeightItem>): List<String> {
        if (validate(items) != null) return emptyList()
        return items.filter { it.safetyLoadN < GriphandleWeightLimits.WEAK_LOAD_N }.map { it.id }
    }

    /** 校验：空批次先拦；再逐件查非有限值与负值。非有限必须先于大小比较判断，避免比较失真。 */
    private fun validate(items: List<GriphandleWeightItem>): String? {
        if (items.isEmpty()) return GriphandleWeightCodes.ERR_EMPTY
        for (item in items) {
            if (!item.safetyLoadN.isFinite() || !item.laborHours.isFinite()) {
                return GriphandleWeightCodes.ERR_NAN
            }
            if (item.safetyLoadN < 0.0 || item.laborHours < 0.0) {
                return GriphandleWeightCodes.ERR_NON_POSITIVE
            }
        }
        return null
    }

    /** min-max 归一化到 0..1；极差为零（批次内该项全同）时一律回 1.0，
     *  理由：全同口径不构成区分度，给满分可避免该项在加权时被静默清零；除零已由极差判断兜住。 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max <= min) return 1.0
        return (value - min) / (max - min)
    }

    private fun explain(code: String): String = when (code) {
        GriphandleWeightCodes.ERR_EMPTY -> "批次为空，无可排序杖品。"
        GriphandleWeightCodes.ERR_NAN -> "承重或工时含 NaN，数据不完整，需补测后再排。"
        GriphandleWeightCodes.ERR_NON_POSITIVE -> "承重或工时为负，口径不成立，不能参与排序。"
        else -> "未知错误。"
    }
}
