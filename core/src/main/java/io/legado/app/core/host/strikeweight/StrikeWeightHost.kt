package io.legado.app.core.host.strikeweight

import kotlin.math.minOf

/**
 * 双权重排序 Host。
 * 设计原则：纯函数、无平台依赖；非法条目剔除留档，空列表返回空结果，不抛异常、不除零。
 * 适用条件：响度 0–100 分、耗铜克数非负；省铜度按批次内 min-max 归一，料越省得分越高。
 */
object StrikeWeightHost {

    /** 条目合法性：标识非空、响度在区间内、耗铜非负且均非 NaN；任一不满足即剔除。 */
    fun isValidItem(item: StrikeWeightItem): Boolean {
        if (item.id.isBlank()) {
            return false
        }
        if (item.loudness.isNaN() || item.copperG.isNaN()) {
            return false
        }
        if (item.loudness < LOUD_MIN || item.loudness > LOUD_MAX) {
            return false
        }
        if (item.copperG < 0.0) {
            return false
        }
        return true
    }

    /** 响度归一：除以满分 100 落到 0–1；非法响度回 0，不向外抛。 */
    fun normalizeLoud(loudness: Double): Double {
        if (loudness.isNaN() || loudness < LOUD_MIN || loudness > LOUD_MAX) {
            return 0.0
        }
        return loudness / LOUD_MAX
    }

    /**
     * 省铜度归一：批次内耗铜 min-max，最省铜记 1，最费铜记 0。
     * 除零防护：全批耗铜相等时无区分度，统一记 1，避免除以零。
     */
    fun copperScores(valid: List<StrikeWeightItem>): Map<String, Double> {
        if (valid.isEmpty()) {
            return emptyMap()
        }
        val min = valid.minOf { it.copperG }
        val max = valid.maxOf { it.copperG }
        val range = max - min
        val result = mutableMapOf<String, Double>()
        for (item in valid) {
            result[item.id] = if (range <= 0.0) 1.0 else (max - item.copperG) / range
        }
        return result
    }

    /** 综合得分：响度归一 × 响度权重 + 省铜度 × 耗铜权重；权重和为 1，得分落 0–1。 */
    fun score(loudNorm: Double, copperScore: Double, scheme: WeightScheme): Double {
        return scheme.loudWeight * loudNorm + scheme.copperWeight * copperScore
    }

    /**
     * 贡献分解：响度段占比与耗铜段占比。
     * 除零防护：得分为 0 时两段占比均记 0，不做除法；占比之和应闭合到 1。
     */
    fun shares(score: Double, loudNorm: Double, copperScore: Double, scheme: WeightScheme): Pair<Double, Double> {
        if (score <= 0.0) {
            return 0.0 to 0.0
        }
        val loudShare = scheme.loudWeight * loudNorm / score
        val copperShare = scheme.copperWeight * copperScore / score
        return loudShare to copperShare
    }

    /**
     * 主排序入口：剔除非法条目 → 归一 → 打分 → 降序（同分按标识升序，保证结果确定）
     * → 编排名次 → 截取 TopK。TopK 非正时回空列表。
     */
    fun rank(items: List<StrikeWeightItem>, scheme: WeightScheme, topK: Int): StrikeWeightResult {
        val valid = items.filter { isValidItem(it) }
        val excluded = items.filter { !isValidItem(it) }.map { it.id }
        if (valid.isEmpty()) {
            return StrikeWeightResult(
                scheme = scheme,
                entries = emptyList(),
                topK = emptyList(),
                totalItems = items.size,
                excluded = excluded,
                note = "无合法条目"
            )
        }
        val copperMap = copperScores(valid)
        val raw = valid.map { item ->
            val loudNorm = normalizeLoud(item.loudness)
            val copperScore = copperMap[item.id] ?: 0.0
            val s = score(loudNorm, copperScore, scheme)
            val (loudShare, copperShare) = shares(s, loudNorm, copperScore, scheme)
            StrikeWeightEntry(item.id, loudNorm, copperScore, item.copperG, s, loudShare, copperShare, 0)
        }
        // 排序：得分降序；同分按标识字典序升序，避免同分时结果随输入顺序漂移。
        val sorted = raw.sortedWith(compareByDescending<StrikeWeightEntry> { it.score }.thenBy { it.itemId })
        val entries = sorted.mapIndexed { index, e -> e.copy(rank = index + 1) }
        val k = if (topK <= 0) 0 else minOf(topK, entries.size)
        val top = entries.take(k)
        return StrikeWeightResult(
            scheme = scheme,
            entries = entries,
            topK = top,
            totalItems = items.size,
            excluded = excluded,
            note = "方案：${scheme.label}，合法 ${valid.size} 条，剔除 ${excluded.size} 条"
        )
    }

    /** 双方案对照：同一批条目分别按均衡与省铜优先排序，供选型会比对取向。 */
    fun compare(items: List<StrikeWeightItem>, topK: Int): Pair<StrikeWeightResult, StrikeWeightResult> {
        val balanced = rank(items, WeightScheme.BALANCED, topK)
        val saving = rank(items, WeightScheme.SAVE_COPPER, topK)
        return balanced to saving
    }

    /** 占比闭合自检：两段占比之和与 1 的偏差在容差内为真；得分 0 条目两段皆 0 也算闭合。 */
    fun sharesClosed(entry: StrikeWeightEntry): Boolean {
        if (entry.score <= 0.0) {
            return entry.loudShare == 0.0 && entry.copperShare == 0.0
        }
        val sum = entry.loudShare + entry.copperShare
        return kotlin.math.abs(sum - 1.0) <= SHARE_EPS
    }

    /** 批次耗铜合计（克）：仅计合法条目；非法条目已剔除，不计入用料核算。 */
    fun copperTotal(items: List<StrikeWeightItem>): Double {
        return items.filter { isValidItem(it) }.sumOf { it.copperG }
    }

    /** 批次平均响度（0–100）：空列表回 0，禁止除零。 */
    fun avgLoudness(items: List<StrikeWeightItem>): Double {
        val valid = items.filter { isValidItem(it) }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.sumOf { it.loudness } / valid.size
    }

    /** TopK 标识列表：供两方案对照与台账留档。 */
    fun topIds(result: StrikeWeightResult): List<String> {
        return result.topK.map { it.itemId }
    }

    /** 按标识查名次：未上榜或条目不存在回 -1，避免调用方拿到空名次。 */
    fun rankOf(result: StrikeWeightResult, id: String): Int {
        return result.entries.firstOrNull { it.itemId == id }?.rank ?: -1
    }

    /** 单件耗铜占批次比：单件耗铜 / 合法合计；合计为零回 0，禁止除零。 */
    fun copperShareOf(item: StrikeWeightItem, items: List<StrikeWeightItem>): Double {
        val total = copperTotal(items)
        if (total <= 0.0) {
            return 0.0
        }
        return item.copperG / total
    }

    /** 响度段平均贡献：各条目响度权重×归一响度的均值，供权重取向复核。 */
    fun avgLoudContribution(result: StrikeWeightResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (e in result.entries) {
            sum += e.loudShare * e.score
        }
        return sum / result.entries.size
    }

    /** 耗铜段平均贡献：各条目耗铜权重×省铜度的均值，与响度段对照看权重去向。 */
    fun avgCopperContribution(result: StrikeWeightResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (e in result.entries) {
            sum += e.copperShare * e.score
        }
        return sum / result.entries.size
    }
}
