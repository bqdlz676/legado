package io.legado.app.core.host.sieveweight

/**
 * 双权重排序 Host：打分、分解、TopK 排行。
 * 打分纯函数化；非法入参截断到 [0,100]，NaN 按 0 处理，不抛异常。
 */
class SieveWeightHost {

    /** 入参归一：非有限值按 0，超出百分制截断；适用净度与损失率两类百分数。 */
    private fun normalize(pct: Double): Double {
        val safe = if (pct.isNaN() || pct.isInfinite()) 0.0 else pct
        return safe.coerceIn(0.0, 100.0)
    }

    /**
     * 打分与分解：净度段正贡献，损失段负贡献。
     * 为什么净度取正、损失取负：排序目标是又净又省，净度高加分、损失高扣分；
     * 两段分别落库，外层可单独复盘是净度拖后腿还是损失拖后腿。
     * 适用条件：净度与损失率同为百分制；跨品种比较前需先归一到同一量纲。
     */
    fun score(record: BatchRecord, scheme: WeightScheme): ScoreBreakdown {
        val purity = normalize(record.purityPct) / 100.0
        val loss = normalize(record.lossRatePct) / 100.0
        val purityContrib = scheme.purityWeight * purity
        val lossContrib = -scheme.lossWeight * loss
        return ScoreBreakdown(
            purityContrib = purityContrib,
            lossContrib = lossContrib,
            total = purityContrib + lossContrib
        )
    }

    /** 两套方案对照：同一条记录分别出分解，便于观察权重切换带来的名次变化。 */
    fun scoreBoth(record: BatchRecord): Pair<ScoreBreakdown, ScoreBreakdown> {
        return score(record, WeightScheme.BALANCED) to score(record, WeightScheme.PURITY_FIRST)
    }

    /**
     * 排行：总分降序，并列时按批次 id 升序兜底，保证同批输入多次排行结果一致。
     * 名次从 1 起编；k 小于等于 0 返回空榜，k 超过条目数返回全榜。
     */
    fun rank(records: List<BatchRecord>, scheme: WeightScheme, k: Int): List<RankEntry> {
        if (records.isEmpty() || k <= 0) return emptyList()
        val scored = records.map { record ->
            val breakdown = score(record, scheme)
            record to breakdown
        }.sortedWith(
            compareByDescending<Pair<BatchRecord, ScoreBreakdown>> { it.second.total }
                .thenBy { it.first.id }
        )
        val limit = if (k >= scored.size) scored.size else k
        return scored.take(limit).mapIndexed { index, (record, breakdown) ->
            RankEntry(record = record, breakdown = breakdown, rank = index + 1)
        }
    }

    /** 全量排行便捷入口：k 取条目数，输出不截断的完整榜单。 */
    fun rankAll(records: List<BatchRecord>, scheme: WeightScheme): List<RankEntry> {
        return rank(records, scheme, records.size)
    }

    /** 名次查询：返回某批次在给定方案下的名次；不在榜中返回 null，由外层决定兜底。 */
    fun rankOf(records: List<BatchRecord>, scheme: WeightScheme, targetId: String): Int? {
        return rankAll(records, scheme).firstOrNull { it.record.id == targetId }?.rank
    }

    /** 方案差值：净度优先方案总分减均衡方案总分；差值为正表示该记录更吃净度权重。 */
    fun schemeGap(record: BatchRecord): Double {
        val (balanced, purityFirst) = scoreBoth(record)
        return purityFirst.total - balanced.total
    }

    /**
     * 合格判定：净度达下限且损失在上限内才算合格。
     * 为什么双门槛：单看净度会放进高损耗批次，单看损失会放进混杂批次，两条同时卡才入选候选。
     * 适用条件：净度与损失率均为百分制；门槛值取 QualifyRule 常量。
     */
    fun qualify(record: BatchRecord): QualifiedRecord {
        val purity = normalize(record.purityPct)
        val loss = normalize(record.lossRatePct)
        return when {
            purity < QualifyRule.PURITY_FLOOR -> QualifiedRecord(record, false, "purity_below_floor")
            loss > QualifyRule.LOSS_CEILING -> QualifiedRecord(record, false, "loss_above_ceiling")
            else -> QualifiedRecord(record, true, "qualified")
        }
    }

    /** 批量合格判定：逐条独立判定，返回带原因的列表供筛表分组。 */
    fun qualifyAll(records: List<BatchRecord>): List<QualifiedRecord> {
        return records.map { qualify(it) }
    }

    /** 两条对照：给定方案下总分高者胜，并列按 id 升序；返回 1 表示 a 胜。 */
    fun headToHead(a: BatchRecord, b: BatchRecord, scheme: WeightScheme): Int {
        val sa = score(a, scheme).total
        val sb = score(b, scheme).total
        if (sa != sb) return sa.compareTo(sb)
        return a.id.compareTo(b.id)
    }

    /** 方案对照条目：两套总分、差值与占优方案；差值为 0 时记均衡方案为持平归属。 */
    fun compareSchemes(record: BatchRecord): SchemeComparison {
        val (balanced, purityFirst) = scoreBoth(record)
        val gap = purityFirst.total - balanced.total
        val leader = if (gap >= 0.0) WeightScheme.PURITY_FIRST else WeightScheme.BALANCED
        return SchemeComparison(
            id = record.id,
            balancedTotal = balanced.total,
            purityFirstTotal = purityFirst.total,
            gap = gap,
            leader = leader
        )
    }

    /** 分数理论区间：净度段上限为 purityWeight，损失段下限为 -lossWeight；供报表刻度标注。 */
    fun scoreBounds(scheme: WeightScheme): Pair<Double, Double> {
        return -scheme.lossWeight to scheme.purityWeight
    }

    /** 榜首 id：给定方案下排行第一的批次编号；空列表返回 null。 */
    fun leaderId(records: List<BatchRecord>, scheme: WeightScheme): String? {
        return rankAll(records, scheme).firstOrNull()?.record?.id
    }

    /** 合格编号列表：通过双门槛的批次 id，供入库候选清单直接取用。 */
    fun qualifiedIds(records: List<BatchRecord>): List<String> {
        return qualifyAll(records).filter { it.qualified }.map { it.record.id }
    }

    /** 方案对照矩阵：逐条输出编号与两套方案总分，供并排柱状图与差值表使用。 */
    fun scoreMatrix(records: List<BatchRecord>): List<Triple<String, Double, Double>> {
        return records.map { record ->
            val (balanced, purityFirst) = scoreBoth(record)
            Triple(record.id, balanced.total, purityFirst.total)
        }
    }

    /** 高分判定：总分达到 0.5 记为高分档；阈值与 Stats 分档口径一致。 */
    fun isHighScore(breakdown: ScoreBreakdown): Boolean {
        return breakdown.total >= 0.5
    }

    /** 编号归一：去空白后为空则回退到顺序占位，保证榜单键非空且可复现。 */
    fun normalizeId(raw: String, index: Int): String {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty()) "batch_$index" else trimmed
    }

    /** 分数线判定：总分达到给定阈值记为通过；阈值由外层按榜单要求设定。 */
    fun thresholdPassed(breakdown: ScoreBreakdown, threshold: Double): Boolean {
        return breakdown.total >= threshold
    }
}
