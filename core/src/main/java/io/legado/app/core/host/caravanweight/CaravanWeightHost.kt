package io.legado.app.core.host.caravanweight

// 宿主件：只出排序回执与分解行，不持可变全局；同批同方案两次排序结果一致。
// 适用条件：纯 JVM 口径，无 IO、无线程、无系统钟；外部数据一律由上层入参带入。

object CaravanWeightHost {

    // 均衡方案系数：茶量与马匹当量各占一半，两维并列，不偏废任一互市维度。
    const val BALANCED_TEA: Double = 0.5
    const val BALANCED_HORSE: Double = 0.5

    // 茶量优先方案系数：茶量占七成，马匹当量占三成；辅维只起微调作用。
    const val TEA_FIRST_TEA: Double = 0.7
    const val TEA_FIRST_HORSE: Double = 0.3

    // 方案系数表：两套方案在此单点定义，调参不改排序内核。
    fun schemeSpec(scheme: WeightScheme): SchemeSpec = when (scheme) {
        WeightScheme.BALANCED -> SchemeSpec(scheme, BALANCED_TEA, BALANCED_HORSE)
        WeightScheme.TEA_FIRST -> SchemeSpec(scheme, TEA_FIRST_TEA, TEA_FIRST_HORSE)
    }

    // 方案中文标签：固定两称，新增方案只扩枚举与本映射。
    fun schemeLabel(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "均衡"
        WeightScheme.TEA_FIRST -> "茶量优先"
    }

    // 批次有效性：两维都须为非负有限值；NaN、无穷大、负值一律剔除出排序。
    fun isValidBatch(batch: TradeBatch): Boolean =
        batch.tea.isFinite() && batch.horse.isFinite() && batch.tea >= 0.0 && batch.horse >= 0.0

    // 过滤有效批：返回有效列表与剔除条数；无效批次只计数，不进归一化分母。
    fun filterValid(batches: List<TradeBatch>): Pair<List<TradeBatch>, Int> {
        val kept = mutableListOf<TradeBatch>()
        var dropped = 0
        for (batch in batches) {
            if (isValidBatch(batch)) {
                kept.add(batch)
            } else {
                dropped += 1
            }
        }
        return kept to dropped
    }

    // 茶量合计：只汇总有效批；空列表合计回 0，供归一化收口。
    fun sumTea(batches: List<TradeBatch>): Double {
        var total = 0.0
        for (batch in batches) {
            total += batch.tea
        }
        return total
    }

    // 马匹当量合计：口径与茶量合计对称，两维分母各自独立。
    fun sumHorse(batches: List<TradeBatch>): Double {
        var total = 0.0
        for (batch in batches) {
            total += batch.horse
        }
        return total
    }

    // 归一化：单维除以该维合计；合计不大于 0 时回 0，避免除零与负分母。
    private fun normalize(value: Double, total: Double): Double =
        if (total > 0.0) value / total else 0.0

    // 单批得分：两段归一化分量乘各自权重相加；分量为占比口径，不随批次绝对量漂移。
    fun scoreBatch(batch: TradeBatch, sumTea: Double, sumHorse: Double, scheme: WeightScheme): BatchScore {
        val spec = schemeSpec(scheme)
        val teaNorm = normalize(batch.tea, sumTea)
        val horseNorm = normalize(batch.horse, sumHorse)
        val teaPart = spec.teaWeight * teaNorm
        val horsePart = spec.horseWeight * horseNorm
        val score = teaPart + horsePart
        // 贡献分解：各段分量占总分的比例；总分 0 时两段占比回 0，不做 0/0。
        val teaShare = if (score > 0.0) teaPart / score else 0.0
        val horseShare = if (score > 0.0) horsePart / score else 0.0
        return BatchScore(batch.id, batch.tea, batch.horse, score, teaShare, horseShare, scheme)
    }

    // 分解行：把归一化分量与占比一并带出，供上层拆解分值来源，不回写得分。
    fun shareRow(score: BatchScore, sumTea: Double, sumHorse: Double): ShareRow {
        val teaNorm = normalize(score.tea, sumTea)
        val horseNorm = normalize(score.horse, sumHorse)
        return ShareRow(score.id, teaNorm, horseNorm, score.teaShare, score.horseShare)
    }

    // 主排序：先过滤无效批，再算两维合计与得分，按总分降序、编号升序并列打破平票。
    fun rank(batches: List<TradeBatch>, scheme: WeightScheme, k: Int): WeightReport {
        val (valid, dropped) = filterValid(batches)
        val totalTea = sumTea(valid)
        val totalHorse = sumHorse(valid)
        // 空列表标 EMPTY（未录入批次）；有录入但全被剔除标 INVALID（全批不可用）；
        // 两维合计皆 0 属录了零量，也按 EMPTY 空态收口。
        val mark = when {
            valid.isEmpty() && dropped == 0 -> WeightMark.EMPTY
            valid.isEmpty() -> WeightMark.INVALID
            totalTea <= 0.0 && totalHorse <= 0.0 -> WeightMark.EMPTY
            else -> WeightMark.PLAIN
        }
        val scored = valid.map { scoreBatch(it, totalTea, totalHorse, scheme) }
        val sorted = scored.sortedWith(
            compareByDescending<BatchScore> { it.score }.thenBy { it.id }
        )
        // TopK：k 不大于 0 取空列；k 超过批数取全部；不做负值截断。
        val topK = when {
            k <= 0 -> emptyList()
            k >= sorted.size -> sorted
            else -> sorted.subList(0, k)
        }
        return WeightReport(
            top = topK,
            scheme = scheme,
            totalTea = totalTea,
            totalHorse = totalHorse,
            validCount = valid.size,
            invalidCount = dropped,
            mark = mark,
        )
    }

    // 批数口径：TopK 条数与有效批数分别回传，供上层判断是否截断。
    fun topSize(report: WeightReport): Int = report.top.size

    // 是否截断：TopK 条数小于有效批数即被 k 截断；空方案不算截断。
    fun isTruncated(report: WeightReport): Boolean = report.top.size < report.validCount

    // 描述串：编号、总分与双段占比固定两位小数，供注记横向对账。
    fun describe(score: BatchScore): String {
        val s = "%.4f".format(score.score)
        val tea = "%.2f".format(score.teaShare)
        val horse = "%.2f".format(score.horseShare)
        return "${score.id}｜总分 $s｜茶量段 $tea｜马匹段 $horse｜${schemeLabel(score.scheme)}"
    }

    // 回执摘要：方案、有效 / 无效批数与两维合计，固定分段落纸。
    fun summarize(report: WeightReport): String =
        "${schemeLabel(report.scheme)}｜有效 ${report.validCount}｜剔除 ${report.invalidCount}｜" +
            "茶量 %.2f｜当量 %.2f".format(report.totalTea, report.totalHorse)

    // 方案系数直取：Pair 两段为茶量权重与马匹权重，供快速对账而不拆数据对象。
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> {
        val spec = schemeSpec(scheme)
        return spec.teaWeight to spec.horseWeight
    }

    // 有效批直取：过滤后的列表副本，上层只需合法批次时不必再判维度。
    fun validBatches(batches: List<TradeBatch>): List<TradeBatch> = filterValid(batches).first

    // 带名次条目：名次从 1 起按排序结果编号；空榜名次列表也为空，不补占位名次。
    fun rankedEntries(report: WeightReport): List<BatchRankEntry> =
        report.top.mapIndexed { index, score -> BatchRankEntry(index + 1, score) }

    // 分解行全表：TopK 各批的归一化分量与占比，供拆解每一段分值来源。
    fun shareRows(report: WeightReport): List<ShareRow> =
        report.top.map { shareRow(it, report.totalTea, report.totalHorse) }

    // 最高得分：空榜回 0，不返 null；得分取自已排序首条。
    fun topScore(report: WeightReport): Double = report.top.firstOrNull()?.score ?: 0.0

    // 榜内均分：TopK 得分算术平均；空榜回 0，避免除零。
    fun averageScore(report: WeightReport): Double {
        if (report.top.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (score in report.top) {
            sum += score.score
        }
        return sum / report.top.size.toDouble()
    }

    // 名次查找：按编号在榜内定位名次，未中回 -1；编号不参与排序只作查询键。
    fun rankOf(id: String, report: WeightReport): Int {
        val index = report.top.indexOfFirst { it.id == id }
        return if (index >= 0) index + 1 else -1
    }

    // 两方案对照：各取居首批次，编号不同即判换位；榜空时居首记空串。
    fun compareSchemes(batches: List<TradeBatch>, k: Int): SchemeComparison {
        val a = rank(batches, WeightScheme.BALANCED, k)
        val b = rank(batches, WeightScheme.TEA_FIRST, k)
        val headA = a.top.firstOrNull()?.id ?: ""
        val headB = b.top.firstOrNull()?.id ?: ""
        return SchemeComparison(
            schemeA = WeightScheme.BALANCED,
            schemeB = WeightScheme.TEA_FIRST,
            headA = headA,
            headB = headB,
            swapped = headA != headB,
        )
    }

    // 分解行描述：归一化分量与占比并列，固定两位小数，供注记对账。
    fun describeRow(row: ShareRow): String =
        "${row.id}｜茶量归一 %.2f｜当量归一 %.2f｜茶量段 %.2f｜马匹段 %.2f".format(
            row.teaNorm, row.horseNorm, row.teaShare, row.horseShare
        )

    // 方案总数：枚举长度直取，供上层遍历方案时固定边界，不硬编码数字。
    fun schemeCount(): Int = WeightScheme.values().size

    // 空榜判定：TopK 为空即空榜；与状态位 EMPTY 口径互补，供展示层分别处理。
    fun isEmptyReport(report: WeightReport): Boolean = report.top.isEmpty()

    // 居首编号：空榜记空串，不返 null，供对照与陈列直接使用。
    fun leadingId(report: WeightReport): String = report.top.firstOrNull()?.id ?: ""

    // 方案标签全表：供上层陈列两套方案名称，顺序与枚举一致，不另维护文案表。
    fun schemeLabels(): List<String> = WeightScheme.values().map { schemeLabel(it) }
}
