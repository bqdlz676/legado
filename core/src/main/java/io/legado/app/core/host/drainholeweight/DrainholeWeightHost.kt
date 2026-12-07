package io.legado.app.core.host.drainholeweight

/**
 * 双权重排序主机（drainholeweight）。
 * 先在批内把容积、透气面积各自归一到 [0,1]，再按方案权重加权求和；
 * 排序为纯计算，同批同方案必得同一名次序列。
 */
object DrainholeWeightHost {

    /** 把单项值归一到批内最大值；非有限、负值按 0 计，避免污染归一。 */
    private fun normalize(value: Double, batchMax: Double): Double = when {
        !value.isFinite() -> 0.0
        value < 0.0 -> 0.0
        batchMax > 0.0 -> value / batchMax
        else -> 0.0
    }

    /** 批内容积最大值；空批或全非正返回 0，归一函数据此整体落 0。 */
    private fun maxVolume(items: List<DrainholeWeightItem>): Double =
        items.map { it.volume }.filter { it.isFinite() && it > 0.0 }.maxOrNull() ?: 0.0

    /** 批内透气面积最大值。 */
    private fun maxHoleArea(items: List<DrainholeWeightItem>): Double =
        items.map { it.holeArea }.filter { it.isFinite() && it > 0.0 }.maxOrNull() ?: 0.0

    /**
     * 算单条评分与贡献分解。
     * 容积段占比 = 容积项 / 总分，透气段占比 = 透气项 / 总分；
     * 总分为 0 时两段占比都记 0，禁止除零。
     */
    fun scoreOf(
        item: DrainholeWeightItem,
        maxVolume: Double,
        maxHole: Double,
        scheme: WeightScheme
    ): DrainholeScoreRow {
        val normV = normalize(item.volume, maxVolume)
        val normA = normalize(item.holeArea, maxHole)
        val volTerm = scheme.volumeWeight * normV
        val ventTerm = scheme.ventWeight * normA
        val score = volTerm + ventTerm
        val volShare = if (score > 0.0) volTerm / score else 0.0
        val ventShare = if (score > 0.0) ventTerm / score else 0.0
        return DrainholeScoreRow(
            id = item.id,
            score = score,
            normVolume = normV,
            normVent = normA,
            volShare = volShare,
            ventShare = ventShare,
            scheme = scheme
        )
    }

    /** 整批评分并按总分降序；同分按 id 升序兜底，保证名次稳定可复现。 */
    fun rank(items: List<DrainholeWeightItem>, scheme: WeightScheme): List<DrainholeScoreRow> {
        val maxV = maxVolume(items)
        val maxA = maxHoleArea(items)
        return items.map { scoreOf(it, maxV, maxA, scheme) }
            .sortedWith(compareByDescending<DrainholeScoreRow> { it.score }.thenBy { it.id })
    }

    /**
     * 取前 K 名。K 小于等于 0 返回空表；K 大于批次长度返回全表，
     * 不截断也不抛越界。
     */
    fun topK(
        items: List<DrainholeWeightItem>,
        scheme: WeightScheme,
        k: Int
    ): List<DrainholeScoreRow> {
        if (k <= 0) return emptyList()
        return rank(items, scheme).take(k)
    }

    /** 头名评分行；空批次返回 null。 */
    fun top1(items: List<DrainholeWeightItem>, scheme: WeightScheme): DrainholeScoreRow? =
        rank(items, scheme).firstOrNull()

    /** 相邻名次分差序列：第 i 名与第 i+1 名的总分差。 */
    fun rankGaps(rows: List<DrainholeScoreRow>): List<RankGap> {
        if (rows.size < 2) return emptyList()
        return rows.zipWithNext { upper, lower ->
            RankGap(upper.id, lower.id, upper.score - lower.score)
        }
    }

    /** 头名领先第二名的幅度；不足两名返回 0。 */
    fun leadMargin(rows: List<DrainholeScoreRow>): Double {
        if (rows.size < 2) return 0.0
        return rows[0].score - rows[1].score
    }

    /**
     * 两套方案头名是否一致。
     * 一致说明排序对权重不敏感；不一致说明选型偏好会左右头名结论。
     */
    fun winnerStable(items: List<DrainholeWeightItem>): Boolean {
        val balanced = top1(items, WeightScheme.BALANCED)?.id
        val volumeFirst = top1(items, WeightScheme.VOLUME_FIRST)?.id
        return balanced != null && balanced == volumeFirst
    }

    /** 分数段归类：总分 ≥ 0.7 为 TOP，≥ 0.4 为 MIDDLE，其余 LOW。 */
    fun scoreBand(row: DrainholeScoreRow): ScoreBand = when {
        row.score >= 0.7 -> ScoreBand.TOP
        row.score >= 0.4 -> ScoreBand.MIDDLE
        else -> ScoreBand.LOW
    }

    /** 批次内平均分；空批返回 0。 */
    fun averageScore(rows: List<DrainholeScoreRow>): Double =
        if (rows.isEmpty()) 0.0 else rows.map { it.score }.average()

    /** 达到给定总分阈值的盆品种数。 */
    fun countAbove(rows: List<DrainholeScoreRow>, threshold: Double): Int =
        rows.count { it.score >= threshold }

    /** 容积段平均贡献占比；空批返回 0。 */
    fun averageVolShare(rows: List<DrainholeScoreRow>): Double =
        if (rows.isEmpty()) 0.0 else rows.map { it.volShare }.average()

    /** 透气段平均贡献占比；空批返回 0。 */
    fun averageVentShare(rows: List<DrainholeScoreRow>): Double =
        if (rows.isEmpty()) 0.0 else rows.map { it.ventShare }.average()

    /** 方案权重对：先容积权重后透气权重，便于外显对照。 */
    fun weightPair(scheme: WeightScheme): Pair<Double, Double> =
        scheme.volumeWeight to scheme.ventWeight

    /** 容积最大的原盆品；空批返回 null。 */
    fun topVolumeItem(items: List<DrainholeWeightItem>): DrainholeWeightItem? =
        items.filter { it.volume.isFinite() && it.volume > 0.0 }.maxByOrNull { it.volume }

    /** 透气面积最大的原盆品；空批返回 null。 */
    fun topVentItem(items: List<DrainholeWeightItem>): DrainholeWeightItem? =
        items.filter { it.holeArea.isFinite() && it.holeArea > 0.0 }.maxByOrNull { it.holeArea }

    /** 单条评分文字小结：头名与两段占比一眼可读。 */
    fun scoreText(row: DrainholeScoreRow): String =
        "${row.id} 总分 ${round3(row.score)}，容积占比 ${round2(row.volShare)}"

    /** 保留三位小数，供文字小结使用。 */
    private fun round3(value: Double): Double = kotlin.math.round(value * 1000.0) / 1000.0

    /** 保留两位小数，供占比小结使用。 */
    private fun round2(value: Double): Double = kotlin.math.round(value * 100.0) / 100.0

    /** 是否存在同分并列；有并列说明名次靠 id 兜底。 */
    fun hasTie(rows: List<DrainholeScoreRow>): Boolean {
        val scores = rows.map { it.score }
        return scores.size != scores.distinct().size
    }

    /** 单条归一化总分是否达标；阈值默认 0.5。 */
    fun qualifies(row: DrainholeScoreRow, threshold: Double = 0.5): Boolean =
        row.score >= threshold

    /** 方案中文名，供外显对照。 */
    fun schemeName(scheme: WeightScheme): String = when (scheme) {
        WeightScheme.BALANCED -> "均衡"
        WeightScheme.VOLUME_FIRST -> "容积优先"
    }

    /** 批次是否为空；空批不参与归一与排序。 */
    fun isEmpty(items: List<DrainholeWeightItem>): Boolean = items.isEmpty()

    /** 头名评分文字小结；空批返回空串。 */
    fun top1Text(items: List<DrainholeWeightItem>, scheme: WeightScheme): String {
        val top = top1(items, scheme) ?: return ""
        return scoreText(top)
    }

    /** 两条评分行的名次先后：正为前者靠前，负为靠后，零为并列。 */
    fun compare(a: DrainholeScoreRow, b: DrainholeScoreRow): Int =
        when {
            a.score > b.score -> 1
            a.score < b.score -> -1
            else -> a.id.compareTo(b.id)
        }

    /** 归一化后容积段加权贡献；未评分子返回 0。 */
    fun volumeTerm(normV: Double, scheme: WeightScheme): Double =
        scheme.volumeWeight * normV

    /** 归一化后透气段加权贡献；未评分子返回 0。 */
    fun ventTerm(normA: Double, scheme: WeightScheme): Double =
        scheme.ventWeight * normA

    /** 可选权重方案总数；新增方案时此处自动跟随枚举。 */
    fun schemeCount(): Int = WeightScheme.values().size
}
