package io.legado.app.core.host.drillheadweight

/**
 * 双权重排序 Host。
 * 为什么这样算：成器率越高越好、工时越低越好，两段先各自 min-max 归一到
 * 0–1，工时段取反向（工时越低得分越高），再按方案权重加权求和。
 * 贡献分解：成器段占比与工时段占比为各段加权值占总分之比，便于复盘排序依据。
 * 适用条件：空列表返回空排序；NaN 与非正工时在归一前兜底，不抛异常、不除零。
 */
class DrillheadweightHost {

    /**
     * 对一批玉件排序并输出 TopK。
     * 归一化在全量样本上做；样本只有一件或指标全相同时，归一化值记 1.0，
     * 避免分母为零。并列分按 pieceId 升序破并列，保证重复调用结果确定。
     */
    fun rank(
        items: List<DrillheadweightItem>,
        scheme: WeightScheme,
        topK: Int
    ): DrillheadweightRanking {
        // 空态直接返回空排序，不访问样本极值
        if (items.isEmpty()) {
            return DrillheadweightRanking(scheme.label, 0, emptyList(), emptyList())
        }

        // 清洗入参：统一走 sanitize，规则只维护一处，避免与 bounds/scoreOf 漂移
        val cleaned = items.map { sanitize(it) }

        val minY = cleaned.minOf { it.yieldRate }
        val maxY = cleaned.maxOf { it.yieldRate }
        val minH = cleaned.minOf { it.workHours }
        val maxH = cleaned.maxOf { it.workHours }

        val scored = cleaned.map { item ->
            // 成器段归一：极差为零时全体记满分 1.0，否则线性拉伸到 0–1
            val normYield = if (maxY == minY) 1.0 else (item.yieldRate - minY) / (maxY - minY)
            // 工时段反向归一：工时越低越好；极差为零同样记 1.0
            val normHour = if (maxH == minH) 1.0 else (maxH - item.workHours) / (maxH - minH)

            val yieldPart = scheme.yieldWeight * normYield
            val hourPart = scheme.hourWeight * normHour
            val score = yieldPart + hourPart

            // 占比分母先判分是否为正；得分非正时两段记零，杜绝除零出 NaN
            val yieldShare = if (score > 0.0) yieldPart / score else 0.0
            val hourShare = if (score > 0.0) hourPart / score else 0.0

            DrillheadweightScore(
                pieceId = item.pieceId,
                score = score,
                yieldShare = yieldShare,
                hourShare = hourShare,
                normYield = normYield,
                normHourTerm = normHour,
                rank = 0
            )
        }

        // 排序：总分降序，并列按 pieceId 升序，结果可复现
        val ordered = scored.sortedWith(
            compareByDescending<DrillheadweightScore> { it.score }.thenBy { it.pieceId }
        ).mapIndexed { index, s -> s.copy(rank = index + 1) }

        // TopK 兜底：K 非正取空，K 超件数取全量，不抛越界异常
        val safeK = when {
            topK <= 0 -> 0
            topK > ordered.size -> ordered.size
            else -> topK
        }
        val top = ordered.take(safeK)

        return DrillheadweightRanking(
            scheme = scheme.label,
            total = ordered.size,
            topK = top,
            all = ordered
        )
    }

    /** 最差工时占位：清洗后非正工时按最差处理，取值远大于常规工时量级。 */
    private companion object {
        const val WORST_HOUR = 1.0e9
    }

    /**
     * 提取样本归一化区间：成器率与工时的最小最大值。
     * 为什么单独暴露：复核归一化口径时可直接查看极值，不必翻全量得分；
     * 清洗规则与 rank 保持一致，NaN 成器率记零、非正工时记最差占位。
     */
    fun bounds(items: List<DrillheadweightItem>): DrillheadweightBounds {
        if (items.isEmpty()) return DrillheadweightBounds(0.0, 0.0, 0.0, 0.0)
        val cleaned = items.map { sanitize(it) }
        return DrillheadweightBounds(
            minYield = cleaned.minOf { it.yieldRate },
            maxYield = cleaned.maxOf { it.yieldRate },
            minHours = cleaned.minOf { it.workHours },
            maxHours = cleaned.maxOf { it.workHours }
        )
    }

    /** 成器段归一：极差为零记满分 1.0，否则线性拉伸到 0–1；极差为零说明样本成器率无差别，不压成零分。 */
    fun normalizeYield(yieldRate: Double, bounds: DrillheadweightBounds): Double {
        if (bounds.maxYield == bounds.minYield) return 1.0
        return (yieldRate - bounds.minYield) / (bounds.maxYield - bounds.minYield)
    }

    /** 工时段反向归一：工时越低越好；极差为零记 1.0，工时无差别时不把样本压成零分。 */
    fun normalizeHour(workHours: Double, bounds: DrillheadweightBounds): Double {
        if (bounds.maxHours == bounds.minHours) return 1.0
        return (bounds.maxHours - workHours) / (bounds.maxHours - bounds.minHours)
    }

    /** 单看成器率排序：降序，并列按件号升序，供对照双权重结果。 */
    fun rankByYield(items: List<DrillheadweightItem>): List<DrillheadweightItem> =
        items.sortedWith(
            compareByDescending<DrillheadweightItem> { it.yieldRate }.thenBy { it.pieceId }
        )

    /** 单看工时排序：工时越低越靠前，并列按件号升序；与成器单列对照，可分离双权重里的工效贡献。 */
    fun rankByHours(items: List<DrillheadweightItem>): List<DrillheadweightItem> =
        items.sortedWith(
            compareBy<DrillheadweightItem> { it.workHours }.thenBy { it.pieceId }
        )

    /** 两件得分比较：返回正/负/零，供上层自定义排序复用。 */
    fun compare(a: DrillheadweightScore, b: DrillheadweightScore): Int =
        a.score.compareTo(b.score)

    /** 末位件：全量有序列表最后一名；空列表返回 null 由调用方兜底。 */
    fun worstItem(ranking: DrillheadweightRanking): DrillheadweightScore? =
        ranking.all.lastOrNull()

    /** 清洗单件：与 rank 内部规则一致，供 bounds 与归一化复用。 */
    private fun sanitize(item: DrillheadweightItem): DrillheadweightItem {
        val yield = if (!item.yieldRate.isFinite()) 0.0 else item.yieldRate
        val hours = if (!item.workHours.isFinite() || item.workHours <= 0.0) WORST_HOUR else item.workHours
        return item.copy(yieldRate = yield, workHours = hours)
    }

    /**
     * 单件按方案与给定区间算分：供复核某件得分来源，不重排全量。
     * 区间由 bounds 提供；归一化规则与 rank 一致，极差为零记满分。
     */
    fun scoreOf(
        item: DrillheadweightItem,
        scheme: WeightScheme,
        bounds: DrillheadweightBounds
    ): Double {
        val clean = sanitize(item)
        val normYield = normalizeYield(clean.yieldRate, bounds)
        val normHour = normalizeHour(clean.workHours, bounds)
        return scheme.yieldWeight * normYield + scheme.hourWeight * normHour
    }

    /** 可选方案标签列表；枚举标签集中导出，上层切换控件不另写文案，避免标签与方案漂移。 */
    fun schemeLabels(): List<String> = WeightScheme.entries.map { it.label }

    /** 取方案成器段权重：供复核加权口径，不另存副本。 */
    fun yieldWeight(scheme: WeightScheme): Double = scheme.yieldWeight

    /** 取方案工时段权重：与成器段权重互补，和为 1。 */
    fun hourWeight(scheme: WeightScheme): Double = scheme.hourWeight
}
