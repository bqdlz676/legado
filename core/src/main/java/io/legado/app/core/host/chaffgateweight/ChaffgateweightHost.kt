package io.legado.app.core.host.chaffgateweight

// 宿主：双权重打分、贡献占比分解、降序排名、TopK 截取；无效车次占位留档，空表也返回确定报告
class ChaffgateweightHost {

    private var report: WeightReport = emptyReport()
    private var rankCount: Int = 0
    private var validTotal: Int = 0
    private var invalidTotal: Int = 0
    private var bestScore: Double = 0.0
    private var scoreTotal: Double = 0.0
    private var balancedCount: Int = 0
    private var priorityCount: Int = 0

    fun report(): WeightReport = report

    fun stats(): ChaffgateweightStats = report.toStats(
        rankCount = rankCount,
        validTotal = validTotal,
        invalidTotal = invalidTotal,
        bestScore = bestScore,
        scoreTotal = scoreTotal,
        balancedCount = balancedCount,
        priorityCount = priorityCount,
    )

    // 当前方案注记：标签与两段权重直接取自报告所用方案，不复制权重数值到别处
    fun schemeMeta(): SchemeMeta = SchemeMeta(
        schemeLabel = report.scheme.label,
        grainWeight = report.scheme.grainWeight,
        effortWeight = report.scheme.effortWeight,
    )

    // TopK 摘要：逐条映射成轻量名次条目，占比与合计分沿用报告分解，不在此重复打分
    fun topKSummary(): List<ScoreSummary> = report.topK.map { score ->
        ScoreSummary(
            itemId = score.itemId,
            rank = score.rank,
            totalScore = score.totalScore,
            grainShare = score.grainShare,
            effortShare = score.effortShare,
        )
    }

    // 事件入口：Rank 提交一次打分排名，Reset 清空累计计数；统一收口分派，外部不直接改内部榜单，权重方案与占位口径只此一处
    fun dispatch(action: ChaffgateweightAction): WeightReport = when (action) {
        is ChaffgateweightAction.Rank -> rank(action.spec)
        ChaffgateweightAction.Reset -> reset()
    }

    // 主入口：逐车打分 → 有效车降序排名 → 截 TopK；无效车不删，留在全量分解里占位
    fun rank(spec: WeightSpec): WeightReport {
        rankCount += 1
        if (spec.items.isEmpty()) {
            val empty = WeightReport(
                scheme = spec.scheme,
                topK = emptyList(),
                allScores = emptyList(),
                count = 0,
                validCount = 0,
                invalidCount = 0,
                error = WeightError.EMPTY_LIST,
            )
            report = empty
            return empty
        }
        val scored = spec.items.map { scoreItem(it, spec.scheme) }
        val validItems = scored.filter { it.valid }
        // 降序按合计分；同分时保持入参先后，名次不依赖哈希顺序，保证复测一致
        val ordered = validItems.sortedByDescending { it.totalScore }
        val ranked = ordered.mapIndexed { index, item ->
            item.copy(rank = index + 1)
        }
        val keep = spec.topK.coerceAtLeast(1)
        val topK = ranked.take(keep)
        val allScores = ranked + scored.filter { !it.valid }
        val next = WeightReport(
            scheme = spec.scheme,
            topK = topK,
            allScores = allScores,
            count = spec.items.size,
            validCount = ranked.size,
            invalidCount = scored.count { !it.valid },
            error = WeightError.OK,
        )
        validTotal += ranked.size
        invalidTotal += next.invalidCount
        // 按方案分别计数：便于注记两套权重各被用过几次，切换口径有据可查
        when (spec.scheme) {
            WeightScheme.BALANCED -> balancedCount += 1
            WeightScheme.PRIORITY_GRAIN -> priorityCount += 1
        }
        bestScore = ranked.firstOrNull()?.totalScore ?: 0.0
        scoreTotal += ranked.sumOf { it.totalScore }
        report = next
        return next
    }

    // 单车打分：先判两项入参是否有效，无效直接占位；有效则两段各自折算到 0–1 再加权
    private fun scoreItem(item: TripItem, scheme: WeightScheme): TripScore {
        val rateOk = item.grainRate.isFinite() && item.grainRate in 0.0..1.0
        val effortOk = item.effort.isFinite() && item.effort >= 0.0
        if (!rateOk || !effortOk) {
            return TripScore(
                itemId = item.id,
                grainScore = 0.0,
                effortScore = 0.0,
                grainShare = 0.0,
                effortShare = 0.0,
                totalScore = 0.0,
                rank = 0,
                valid = false,
            )
        }
        // 净谷段得分直接取净谷率：指标本身已是 0–1，无需再归一
        val grainScore = item.grainRate
        // 耗力段得分取 1/(1+effort)：耗力为非负，分母恒不小于 1，不会除零；耗力越大分越低，落于 (0,1]
        val effortScore = 1.0 / (1.0 + item.effort)
        // 两段加权得分：净谷段贡献与耗力段贡献分开记，合计由两段相加，便于逐条回溯
        val grainPart = scheme.grainWeight * grainScore
        val effortPart = scheme.effortWeight * effortScore
        val total = grainPart + effortPart
        // 贡献占比：各段加权分占合计分的比例；合计为零时两段占比回退 0.0，避免除零
        val grainShare = if (total > 0.0) grainPart / total else 0.0
        val effortShare = if (total > 0.0) effortPart / total else 0.0
        return TripScore(
            itemId = item.id,
            grainScore = grainScore,
            effortScore = effortScore,
            grainShare = grainShare,
            effortShare = effortShare,
            totalScore = total,
            rank = 0,
            valid = true,
        )
    }

    private fun reset(): WeightReport {
        report = emptyReport()
        rankCount = 0
        validTotal = 0
        invalidTotal = 0
        bestScore = 0.0
        scoreTotal = 0.0
        balancedCount = 0
        priorityCount = 0
        return report
    }

    // 空态报告：方案取均衡占位，各表为空，错误码 EMPTY_LIST；统计件据此给出 valid=false
    private fun emptyReport(): WeightReport = WeightReport(
        scheme = WeightScheme.BALANCED,
        topK = emptyList(),
        allScores = emptyList(),
        count = 0,
        validCount = 0,
        invalidCount = 0,
        error = WeightError.EMPTY_LIST,
    )
}
