package io.legado.app.core.host.gristflowweight

import kotlin.math.min

/**
 * 双权重排序宿主：纯函数排序，无平台依赖、无随机、无系统钟。
 * 二阶影响：榜单只做注记对照，不回写磨坊条目，也不跨包联动。
 */
class GristflowweightHost(private val nowMs: Long) {

    private var state: WeightState = WeightState.Idle
    private var lastStats: WeightStats = WeightStats.Empty

    /** 当前状态只读出口；外部拿不到可变引用。 */
    fun state(): WeightState = state

    /** 最近一次统计快照；空态返回 WeightStats.Empty，不造 null。 */
    fun stats(): WeightStats = lastStats.snapshot()

    /** 动作入口：Ranking 出榜，Inspect 回看，Reset 回空态；两条语句以上必须带花括号。 */
    fun apply(action: WeightAction): WeightState {
        when (action) {
            is WeightAction.Ranking -> {
                rank(action.entries, action.scheme, action.topK)
            }
            WeightAction.Inspect -> {
                // 回看不改状态，保证动作幂等。
            }
            WeightAction.Reset -> reset()
        }
        return state
    }

    /** 重置：状态回 Idle，统计回 Empty；幂等。 */
    fun reset() {
        state = WeightState.Idle
        lastStats = WeightStats.Empty
    }

    /**
     * 主入口：条目 + 方案 + TopK → 榜单。
     * 空列表走 Empty；脏数值清洗为 0 并计数；排序稳定，并列按标识升序，保证可复算。
     */
    fun rank(entries: List<MillEntry>, scheme: Scheme, topK: Int): WeightResult {
        if (entries.isEmpty()) {
            val note = "没有可排序的磨坊条目"
            state = WeightState.Empty(note)
            lastStats = WeightStats.Empty
            return WeightResult.Empty(note)
        }

        val cleaned = ArrayList<MillEntry>(entries.size)
        var cleanedCount = 0
        for (entry in entries) {
            val safeFlour = sanitize(entry.flourKg)
            val safeWater = sanitize(entry.waterM3)
            if (safeFlour != entry.flourKg || safeWater != entry.waterM3) cleanedCount += 1
            cleaned.add(MillEntry(entry.id, safeFlour, safeWater))
        }

        val normFlour = normalize(cleaned) { it.flourKg }
        val normWater = normalize(cleaned) { it.waterM3 }

        val scored = ArrayList<RankedItem>(cleaned.size)
        for (index in cleaned.indices) {
            val entry = cleaned[index]
            val nFlour = normFlour[index]
            val nWater = normWater[index]
            val score = scheme.flourWeight * nFlour - scheme.waterWeight * nWater
            val shares = contribution(scheme, nFlour, nWater)
            scored.add(
                RankedItem(
                    rank = 0,
                    id = entry.id,
                    flourKg = entry.flourKg,
                    waterM3 = entry.waterM3,
                    score = score,
                    flourShare = shares.first,
                    waterShare = shares.second
                )
            )
        }

        scored.sortWith(compareByDescending<RankedItem> { it.score }.thenBy { it.id })
        val k = clampTopK(topK, cleaned.size)
        val items = ArrayList<RankedItem>(k)
        for (index in 0 until k) {
            val ranked = scored[index].copy(rank = index + 1)
            items.add(ranked)
        }

        lastStats = WeightStats.fromRanked(items, scheme)
        state = if (cleanedCount > 0) {
            WeightState.Degraded(items, scheme, cleanedCount)
        } else {
            WeightState.Ready(items, scheme)
        }
        return WeightResult.Ranked(items, scheme, k)
    }

    /** 两套方案各出一榜：便于对照均衡与产量优先的名次差；不互相改写。 */
    fun rankBoth(entries: List<MillEntry>, topK: Int): Pair<WeightResult, WeightResult> {
        val balanced = rank(entries, Scheme.Balanced, topK)
        val outputFirst = rank(entries, Scheme.OutputFirst, topK)
        return balanced to outputFirst
    }

    /** 分数对照：1 左高 / -1 右高 / 0 持平。 */
    fun compareScore(left: RankedItem, right: RankedItem): Int {
        return when {
            left.score > right.score -> 1
            left.score < right.score -> -1
            else -> 0
        }
    }

    /** 按方案名取方案：未知名回均衡；不抛异常，保证展示层总能拿到方案。 */
    fun schemeByLabel(label: String): Scheme {
        return when (label) {
            Scheme.OutputFirst.label -> Scheme.OutputFirst
            else -> Scheme.Balanced
        }
    }

    /** 榜首与次名分差：只有一条时差记 0；供注记层看榜单拉开程度。 */
    fun scoreGap(items: List<RankedItem>): Double {
        if (items.size < 2) return 0.0
        return items[0].score - items[1].score
    }

    /** 单条贡献注记：把磨面段与耗水段份额拼成一句话，只展示不参与排序。 */
    fun explain(item: RankedItem): String {
        val flourPct = (item.flourShare * 100).toInt()
        val waterPct = (item.waterShare * 100).toInt()
        return "${item.id}：磨面段 ${flourPct}%，耗水段 ${waterPct}%"
    }

    /** 磨面量区间：取自清洗后条目，空列表回 0 到 0。 */
    fun flourRange(entries: List<MillEntry>): MetricRange {
        val (min, max) = minMax(entries) { it.flourKg }
        return MetricRange("磨面量", min, max)
    }

    /** 耗水量区间：取自清洗后条目，空列表回 0 到 0。 */
    fun waterRange(entries: List<MillEntry>): MetricRange {
        val (min, max) = minMax(entries) { it.waterM3 }
        return MetricRange("耗水量", min, max)
    }

    /** 方案到中文注记：只给展示用文字，不参与权重分支。 */
    fun schemeLabel(scheme: Scheme): String = scheme.label

    /** 区间注记：把指标名与上下限拼成一句话；空区间数值为 0，不报错。 */
    fun describeRange(range: MetricRange): String {
        return "${range.label}：${range.min}–${range.max}"
    }

    /** 权重和：两套方案权重都应凑成 1；单列出来便于核对权重配置没有走偏。 */
    fun weightSum(scheme: Scheme): Double = scheme.flourWeight + scheme.waterWeight

    /** 是否均衡方案：按枚举 identity 判断，与标签字符串口径互为复核。 */
    fun isBalancedScheme(scheme: Scheme): Boolean = scheme == Scheme.Balanced

    /** 清洗：NaN、无穷、负值一律记 0；适用条件是入参可能来自网络或文本换算。 */
    private fun sanitize(value: Double): Double {
        if (value.isNaN() || value.isInfinite() || value < 0.0) return 0.0
        return value
    }

    /**
     * 极差归一化：(v − min) / (max − min)。
     * 区间宽度为 0（全相等）时记 0.5：既防除零，又让并列条目处于中性位置。
     */
    private fun normalize(entries: List<MillEntry>, selector: (MillEntry) -> Double): List<Double> {
        val (min, max) = minMax(entries, selector)
        val spread = max - min
        return entries.map { entry ->
            val value = selector(entry)
            if (spread <= 0.0) 0.5 else (value - min) / spread
        }
    }

    /** 取条目某项的最小、最大值；空列表回 0 到 0，避免无穷参与归一。 */
    private fun minMax(entries: List<MillEntry>, selector: (MillEntry) -> Double): Pair<Double, Double> {
        if (entries.isEmpty()) return 0.0 to 0.0
        var min = Double.POSITIVE_INFINITY
        var max = Double.NEGATIVE_INFINITY
        for (entry in entries) {
            val value = selector(entry)
            if (value < min) min = value
            if (value > max) max = value
        }
        return min to max
    }

    /**
     * 贡献分解：磨面段 = 权重·磨面归一值 / 两段加权和；耗水段同理。
     * 加权和为 0 时两段各记 0.5，避免 0/0；份额只做注记，不反推分数。
     */
    private fun contribution(scheme: Scheme, nFlour: Double, nWater: Double): Pair<Double, Double> {
        val flourPart = scheme.flourWeight * nFlour
        val waterPart = scheme.waterWeight * nWater
        val denom = flourPart + waterPart
        if (denom <= 0.0) return 0.5 to 0.5
        return flourPart / denom to waterPart / denom
    }

    /** TopK 收口：K ≤ 0 取全量，K 超条目数取条目数；保证榜单不空不越界。 */
    private fun clampTopK(topK: Int, size: Int): Int {
        if (topK <= 0) return size
        return min(topK, size)
    }
}
