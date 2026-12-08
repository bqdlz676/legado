package io.legado.app.core.host.offeringweight

/**
 * 双权重排序宿主（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：条目合法当且仅当龛位非负、祭品量为有限非负数；非法条目得分归零排末位，不出 null。
 * 归一以批次内合法条目最大值为除数；最大值为 0 时归一值回 0，先判除零再相除。
 * 排序总分降序，同分按 id 升序，名次稳定可复算；nowMs 仅透传，不取系统时钟。
 */
class OfferingweightHost {

    /** 最近一次排序报告（不可变，外部只读）。 */
    var report: WeightReport = WeightReport(
        scheme = WeightScheme.TEMPLE_FIRST,
        topK = emptyList(),
        all = emptyList(),
        entryCount = 0,
        invalidCount = 0,
    )
        private set

    /** 宿主显式二态：Ready 已出报告；Empty 入批为空。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: OfferingweightStats = OfferingweightStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；复位与空批同样记账，观测口径不丢。 */
    fun dispatch(event: WeightEvent): WeightReport {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Rank -> onRank(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onRank(e: WeightEvent.Rank): WeightReport {
        val entries = e.entries
        val scheme = e.scheme

        // 批次为空：出空报告落 Empty，不造默认条目兜底；空批次单独记账，便于回看是否漏传数据。
        if (entries.isEmpty()) {
            stats = stats.copy(emptyBatchCount = stats.emptyBatchCount + 1)
            stage = WeightStage.Empty
            report = WeightReport(
                scheme = scheme,
                topK = emptyList(),
                all = emptyList(),
                entryCount = 0,
                invalidCount = 0,
                schemeLabel = scheme.describe(),
            )
            return report
        }

        val validEntries = entries.filter { reasonFor(it) == InvalidReason.VALID }
        val maxAlcove = validEntries.map { it.alcoveCount }.maxOrNull() ?: 0
        val maxOffering: Double = validEntries.maxOfOrNull { it.offeringAmount } ?: 0.0

        val rows = entries.map { entry ->
            val reason = reasonFor(entry)
            if (reason != InvalidReason.VALID) {
                // 非法条目：两段归一与贡献全 0，rank 留 0，归因落具体码，排在合法条目之后。
                WeightRow(
                    id = entry.id,
                    alcoveCount = entry.alcoveCount,
                    offeringAmount = entry.offeringAmount,
                    normAlcove = 0.0,
                    normOffering = 0.0,
                    alcoveContribution = 0.0,
                    offeringContribution = 0.0,
                    total = 0.0,
                    rank = 0,
                    valid = false,
                    invalidReason = reason,
                )
            } else {
                val normAlcove = if (maxAlcove > 0) entry.alcoveCount.toDouble() / maxAlcove else 0.0
                val normOffering = if (maxOffering > 0.0) entry.offeringAmount / maxOffering else 0.0
                val alcoveContribution = scheme.alcoveWeight * normAlcove
                val offeringContribution = scheme.offeringWeight * normOffering
                val total = alcoveContribution + offeringContribution
                // 段内占比：总分非零时两段贡献各除以总分；总分零（两段皆零）回 0，不做除零。
                val alcoveShare = if (total > 0.0) alcoveContribution / total else 0.0
                val offeringShare = if (total > 0.0) offeringContribution / total else 0.0
                WeightRow(
                    id = entry.id,
                    alcoveCount = entry.alcoveCount,
                    offeringAmount = entry.offeringAmount,
                    normAlcove = normAlcove,
                    normOffering = normOffering,
                    alcoveContribution = alcoveContribution,
                    offeringContribution = offeringContribution,
                    total = total,
                    rank = 0,
                    valid = true,
                    invalidReason = InvalidReason.VALID,
                    alcoveShare = alcoveShare,
                    offeringShare = offeringShare,
                )
            }
        }

        // 排序：合法条目按总分降序，同分按 id 升序；非法条目按 id 升序殿后。
        val validSorted = rows.filter { it.valid }
            .sortedWith(compareByDescending<WeightRow> { it.total }.thenBy { it.id })
        val invalidSorted = rows.filter { !it.valid }.sortedBy { it.id }
        val ranked = validSorted.mapIndexed { index, row -> row.copy(rank = index + 1) } + invalidSorted

        val topN = if (e.k <= 0) emptyList() else ranked.take(e.k)
        val invalidCount = invalidSorted.size

        // 批次聚合：均值与最大值只在合法条目上算；无合法条目各档回 0，避免除零出 NaN。
        val validCount = validSorted.size
        val avgTotal = if (validCount > 0) validSorted.sumOf { it.total } / validCount else 0.0
        val maxTotal = validSorted.maxByOrNull { it.total }?.total ?: 0.0
        val meanAlcove = if (validCount > 0) validSorted.sumOf { it.alcoveContribution } / validCount else 0.0
        val meanOffering = if (validCount > 0) validSorted.sumOf { it.offeringContribution } / validCount else 0.0

        stats = stats.copy(
            rankedCount = stats.rankedCount + 1,
            invalidCount = stats.invalidCount + invalidCount,
            schemeAUsed = stats.schemeAUsed + if (scheme == WeightScheme.TEMPLE_FIRST) 1 else 0,
            schemeBUsed = stats.schemeBUsed + if (scheme == WeightScheme.OFFERING_FIRST) 1 else 0,
            lastTopKSize = topN.size,
        )
        stage = WeightStage.Ready
        report = WeightReport(
            scheme = scheme,
            topK = topN,
            all = ranked,
            entryCount = entries.size,
            invalidCount = invalidCount,
            avgTotal = avgTotal,
            maxTotal = maxTotal,
            meanAlcoveContribution = meanAlcove,
            meanOfferingContribution = meanOffering,
            schemeLabel = scheme.describe(),
            rankedValidCount = validCount,
            topId = validSorted.firstOrNull()?.id ?: "",
        )
        return report
    }

    /** 逐条贡献分解：把一行的两段归一、贡献、占比摊成字典，供注记层回读总分来源。 */
    fun breakdown(row: WeightRow): Map<String, Double> = mapOf(
        "normAlcove" to row.normAlcove,
        "normOffering" to row.normOffering,
        "alcoveContribution" to row.alcoveContribution,
        "offeringContribution" to row.offeringContribution,
        "alcoveShare" to row.alcoveShare,
        "offeringShare" to row.offeringShare,
        "total" to row.total,
    )

    /** 对侧方案：回看两套方案排位差异时，取当前方案的互为对照方案。 */
    fun flippedScheme(): WeightScheme = report.scheme.opposite()

    /** 按标号取行：查不到回零值哨兵行，结论里不出 null。 */
    fun rowOf(id: String): WeightRow = report.all.firstOrNull { it.id == id }
        ?: WeightRow(
            id = id,
            alcoveCount = 0,
            offeringAmount = 0.0,
            normAlcove = 0.0,
            normOffering = 0.0,
            alcoveContribution = 0.0,
            offeringContribution = 0.0,
            total = 0.0,
            rank = 0,
            valid = false,
        )

    /** 按标号取名次；查不到回 0，与无效条目名次口径一致。 */
    fun rankOf(id: String): Int = rowOf(id).rank

    /** 头号条目标号；空批回空串。 */
    fun topEntryId(): String = report.topId

    /**
     * 条目合法性归因：按龛位、祭品次序逐档返回具体码。
     * NaN 与无穷大先于大小比较排除，否则 NaN 比较恒假会漏进合法分支。
     */
    private fun reasonFor(entry: WeightEntry): InvalidReason {
        if (entry.alcoveCount < 0) return InvalidReason.NEGATIVE_ALCOVE
        val offer = entry.offeringAmount
        if (offer.isNaN()) return InvalidReason.NAN_OFFERING
        if (offer.isInfinite()) return InvalidReason.INF_OFFERING
        if (offer < 0.0) return InvalidReason.NEGATIVE_OFFERING
        return InvalidReason.VALID
    }

    private fun onReset(): WeightReport {
        stage = WeightStage.Empty
        report = WeightReport(
            scheme = WeightScheme.TEMPLE_FIRST,
            topK = emptyList(),
            all = emptyList(),
            entryCount = 0,
            invalidCount = 0,
        )
        return report
    }
}
