package io.legado.app.core.host.filamentdrawweight

/**
 * 双权重排序入口。
 *
 * 计算分三步：先对两个指标分别做批次内 min-max 归一化，再按方案权重合成
 * 总分，最后按总分降序、批次号升序并列兜底排序。归一化分母为零（全批指标
 * 相同）时取 0.5，表示该指标在批内无区分度，而不是除零崩溃。
 */
object FilamentDrawHost {

    /**
     * 主入口：先整批校验空批、非数值与负指标，再做批次内归一、加权合成与截 TopK；
     * 校验前置是为了让非法入参在取批次极值之前整批退回，避免 NaN 或负值污染归一化分母。
     * @param entries 批次指标列表。
     * @param scheme 权重方案；均衡或断头优先可切。
     * @param k TopK 截取名次；小于等于 0 返回空 TopK，大于批长按整批取。
     */
    fun rank(
        entries: List<FilamentDrawEntry>,
        scheme: FilamentDrawScheme,
        k: Int
    ): FilamentDrawStats {
        if (entries.isEmpty()) {
            return FilamentDrawStats.empty(
                FilamentDrawStats.ERR_EMPTY,
                "批次为空，没有可排序指标",
                scheme
            )
        }

        for (entry in entries) {
            if (entry.hasNonFinite()) {
                return FilamentDrawStats.empty(
                    FilamentDrawStats.ERR_NON_FINITE,
                    "含 NaN 或无穷指标，按非法入参退回",
                    scheme
                )
            }
            if (!entry.metricsNonNegative()) {
                return FilamentDrawStats.empty(
                    FilamentDrawStats.ERR_NEGATIVE_METRIC,
                    "出丝率或断头率为负，指标不能取负值",
                    scheme
                )
            }
        }

        val drawMin = entries.minOf { it.drawRate }
        val drawMax = entries.maxOf { it.drawRate }
        val breakMin = entries.minOf { it.breakRate }
        val breakMax = entries.maxOf { it.breakRate }

        val scored = entries.map { entry ->
            val nDraw = normalize(entry.drawRate, drawMin, drawMax)
            val nBreak = normalize(entry.breakRate, breakMin, breakMax)

            val drawPart = scheme.drawWeight * nDraw
            val breakPart = scheme.breakWeight * nBreak
            val score = drawPart - breakPart

            val (drawShare, breakShare) = decompose(drawPart, breakPart)
            RowBundle(entry.batchId, score, drawShare, breakShare)
        }

        // 并列兜底：总分相同按批次号升序，保证同一份输入多次排序结果一致（幂等）。
        val sorted = scored.sortedWith(
            compareByDescending<RowBundle> { it.score }
                .thenBy { it.batchId }
        )

        val size = sorted.size
        val rows = sorted.mapIndexed { index, bundle ->
            val rank = index + 1
            FilamentDrawRow(
                batchId = bundle.batchId,
                score = bundle.score,
                drawShare = bundle.drawShare,
                breakShare = bundle.breakShare,
                rank = rank,
                band = bandOf(rank, size)
            )
        }

        val topCount = clampK(k, rows.size)
        val topK = rows.take(topCount)

        val averageScore = rows.map { it.score }.average()
        val averageDraw = entries.map { it.drawRate }.average()
        val averageBreak = entries.map { it.breakRate }.average()
        val bandCounts = countByBand(rows)
        val topIds = topK.map { it.batchId }
        val scoreSpread = scoreSpread(rows)

        return FilamentDrawStats(
            rows = rows,
            topK = topK,
            schemeUsed = scheme,
            averageScore = averageScore,
            averageDraw = averageDraw,
            averageBreak = averageBreak,
            bestId = rows.firstOrNull()?.batchId ?: "",
            worstId = rows.lastOrNull()?.batchId ?: "",
            bandCounts = bandCounts,
            topIds = topIds,
            scoreSpread = scoreSpread,
            entryCount = rows.size,
            schemeWeightLabel = weightLabel(scheme),
            errorCode = FilamentDrawStats.OK,
            note = "双权重排序完成"
        )
    }

    /** 批次包装入口：与列表入口同口径，方案从包装内取。 */
    fun rank(batch: FilamentDrawBatch, k: Int): FilamentDrawStats =
        rank(batch.entries, batch.scheme, k)

    /** 统计各档位条数；档位固定优 / 中 / 次，缺档补 0。 */
    private fun countByBand(rows: List<FilamentDrawRow>): Map<String, Int> {
        val counts = mutableMapOf("优" to 0, "中" to 0, "次" to 0)
        rows.forEach { row -> counts[row.band] = (counts[row.band] ?: 0) + 1 }
        return counts
    }

    /** 分数极差：最高减最低；空表记 0。 */
    private fun scoreSpread(rows: List<FilamentDrawRow>): Double {
        if (rows.isEmpty()) return 0.0
        val high = rows.maxOf { it.score }
        val low = rows.minOf { it.score }
        return high - low
    }

    /** 指定档位的条目列表；档位名非法返回空表。 */
    fun rowsByBand(stats: FilamentDrawStats, band: String): List<FilamentDrawRow> =
        stats.rows.filter { it.band == band }

    /** 方案口径说明：权重拼成一句话，供设置页展示。 */
    fun schemeDescription(scheme: FilamentDrawScheme): String =
        "${scheme.label}方案：出丝权重 ${scheme.drawWeight}，断头权重 ${scheme.breakWeight}"

    /** 权重口径短文案：出丝 / 断头两段数值并列。 */
    private fun weightLabel(scheme: FilamentDrawScheme): String =
        "出丝 ${scheme.drawWeight} / 断头 ${scheme.breakWeight}"

    /** 按批次号取结果行；查不到返回 null 由上层判空。 */
    fun entryById(stats: FilamentDrawStats, batchId: String): FilamentDrawRow? =
        stats.rows.firstOrNull { it.batchId == batchId }

    /** 名次序列：批次号按名次升序排列。 */
    fun rankedIds(stats: FilamentDrawStats): List<String> =
        stats.rows.map { it.batchId }

    /** 批次指标注记：逐条拼成一行，供日志追溯。 */
    fun describeEntries(entries: List<FilamentDrawEntry>): String =
        entries.joinToString("；") { it.describe() }

    /** 两套方案清单：供设置页枚举可选项。 */
    fun availableSchemes(): List<FilamentDrawScheme> =
        FilamentDrawScheme.values().toList()

    /** 方案名清单：与方案清单同序，供下拉框直接取用。 */
    fun schemeLabels(): List<String> =
        availableSchemes().map { it.label }

    /** 条目总数；空批返回 0。 */
    fun entryCount(entries: List<FilamentDrawEntry>): Int = entries.size

    /** 指定档位的批次号列表；档位名非法返回空表。 */
    fun idsByBand(stats: FilamentDrawStats, band: String): List<String> =
        rowsByBand(stats, band).map { it.batchId }

    /** 排序结果注记：名次、批次号、总分拼成一行。 */
    fun describeRows(stats: FilamentDrawStats): String =
        stats.rows.joinToString("；") { "${it.rank}.${it.batchId}(${it.score})" }

    /**
     * min-max 归一化。
     * 分母为零返回 0.5：全批该指标相同，没有相对高低可分，取中性值避免
     * 除以零；这与"指标缺失"不同，缺失由上层非数值拦截处理。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max - min == 0.0) return 0.5
        return (value - min) / (max - min)
    }

    /**
     * 两段贡献分解：出丝段与断头段各占非负总量的份额。
     * 总量为零（两段归一化后都取到零）时各记 0.5，保证份额之和恒为 1.0。
     */
    private fun decompose(drawPart: Double, breakPart: Double): Pair<Double, Double> {
        val total = drawPart + breakPart
        if (total == 0.0) return 0.5 to 0.5
        return drawPart / total to breakPart / total
    }

    /**
     * 档位三分：前三分之一为优，中三分之一为中，末三分之一为次。
     * 为什么按名次而不是按分数切：分数分布在不同批次间不可比，名次三分位
     * 在批内口径稳定，小批量也能给出一致档位。
     */
    private fun bandOf(rank: Int, size: Int): String {
        if (size <= 0) return "次"
        val topCut = Math.ceil(size / 3.0).toInt()
        val midCut = Math.ceil(size * 2.0 / 3.0).toInt()
        return when {
            rank <= topCut -> "优"
            rank <= midCut -> "中"
            else -> "次"
        }
    }

    /** K 值收口：负 K 与零取空，超过批长按整批取；不在入口抛异常。 */
    private fun clampK(k: Int, size: Int): Int =
        when {
            k <= 0 -> 0
            k >= size -> size
            else -> k
        }

    /** 内部打包用：避免排序过程中反复构造结果行。 */
    private data class RowBundle(
        val batchId: String,
        val score: Double,
        val drawShare: Double,
        val breakShare: Double
    )
}
