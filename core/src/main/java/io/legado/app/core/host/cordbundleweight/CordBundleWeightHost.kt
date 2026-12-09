package io.legado.app.core.host.cordbundleweight

import kotlin.math.round

/**
 * 双权重排序宿主。
 *
 * 口径：字数段先按本批最大字数归一到 0..1，再乘字数权重；
 * 保存段直接取状态因子乘保存权重；两段相加为总分。
 * 归一基准取本批最大值，是为了让同一批内可比；跨批不直接比总分。
 */
class CordBundleWeightHost {

    /** 小数保留四位：够排序分辨，又不堆尾差。 */
    private val scoreScale = 10000.0

    /**
     * 整批排序并取 TopK。
     *
     * 适用条件：items 可为空；k 非正返回空榜；k 大于藏品数则全量入榜。
     * 平分兜底：总分相同时按编号字典序升序，保证重复排序结果稳定。
     */
    fun rank(items: List<WeightItem>, k: Int, scheme: WeightScheme): WeightRanking {
        if (items.isEmpty() || k <= 0) {
            return WeightRanking(scheme = scheme, requestedK = k, scores = emptyList())
        }
        val maxChars = items.map { it.safeChars }.maxOrNull() ?: 0L
        val scored = items.map { item -> scoreOne(item, maxChars, scheme) }
        val ordered = scored.sortedWith(
            compareByDescending<WeightScore> { it.total }.thenBy { it.itemId }
        )
        val picked = ordered.take(k.coerceAtMost(ordered.size))
        val ranked = picked.mapIndexed { index, score -> score.copy(rank = index + 1) }
        return WeightRanking(scheme = scheme, requestedK = k, scores = ranked)
    }

    /** 两套方案各出一榜：便于对照字数优先与完藏优先的名次差异。 */
    fun rankBoth(items: List<WeightItem>, k: Int): Map<WeightScheme, WeightRanking> {
        return WeightScheme.values().associateWith { scheme -> rank(items, k, scheme) }
    }

    /**
     * 单件得分：字数贡献与保存贡献分开算，便于分解复核。
     *
     * 负字数按 0 计：缺录字数不应成为负贡献。
     */
    fun scoreOne(item: WeightItem, maxChars: Long, scheme: WeightScheme): WeightScore {
        val normalizedChars = normalize(item.safeChars, maxChars)
        val charPart = roundToScale(scheme.charWeight * normalizedChars)
        val preservePart = roundToScale(scheme.preserveWeight * item.preservation.factor)
        val total = roundToScale(charPart + preservePart)
        return WeightScore(
            itemId = item.id,
            charPart = charPart,
            preservePart = preservePart,
            total = total,
            rank = 0
        )
    }

    /** 批量打分：不落名次，只给单件分解，供自定义排序复用。 */
    fun scoreBatch(items: List<WeightItem>, scheme: WeightScheme): List<WeightScore> {
        if (items.isEmpty()) return emptyList()
        val maxChars = items.map { it.safeChars }.maxOrNull() ?: 0L
        return items.map { scoreOne(it, maxChars, scheme) }
    }

    /** 字数归一：最大字数非正时整批字数段记 0；超出 1 的归一值压回 1。 */
    private fun normalize(chars: Long, maxChars: Long): Double {
        if (maxChars <= 0L) return 0.0
        return (chars.toDouble() / maxChars.toDouble()).coerceIn(0.0, 1.0)
    }

    /** 四位小数取整，避免浮点尾差影响平分判定。 */
    private fun roundToScale(value: Double): Double {
        return round(value * scoreScale) / scoreScale
    }

    /** 榜首得分：空榜返回 null，由上层兜底。 */
    fun topScore(ranking: WeightRanking): WeightScore? {
        return ranking.scores.firstOrNull()
    }

    /** 榜末得分：空榜返回 null。 */
    fun bottomScore(ranking: WeightRanking): WeightScore? {
        return ranking.scores.lastOrNull()
    }

    /** 批次总分均值：空榜记 0，避免除零。 */
    fun averageTotal(ranking: WeightRanking): Double {
        if (ranking.scores.isEmpty()) return 0.0
        return ranking.scores.map { it.total }.average()
    }

    /** 方案切换：显式返回另一套方案，避免散落字面量。 */
    fun alternate(scheme: WeightScheme): WeightScheme {
        return if (scheme == WeightScheme.CHAR_FIRST) WeightScheme.PRESERVE_FIRST
        else WeightScheme.CHAR_FIRST
    }

    /** 编号清单：按榜单次序带出，供落表或对照。 */
    fun rankedIds(ranking: WeightRanking): List<String> {
        return ranking.scores.map { it.itemId }
    }

    /** 本批最大字数：空批或全零记 0，作为归一基准。 */
    fun maxChars(items: List<WeightItem>): Long {
        if (items.isEmpty()) return 0L
        return items.map { it.safeChars }.maxOrNull() ?: 0L
    }

    /** 按编号取单件得分：查不到返回 null。 */
    fun scoreForId(items: List<WeightItem>, id: String, scheme: WeightScheme): WeightScore? {
        val target = items.firstOrNull { it.id == id } ?: return null
        return scoreOne(target, maxChars(items), scheme)
    }

    /** 按保存状态筛藏品：供分层统计与对照阅读。 */
    fun filterByPreservation(items: List<WeightItem>, state: Preservation): List<WeightItem> {
        return items.filter { it.preservation == state }
    }

    /** 总分跨度：榜首减榜末；入榜不足两件记 0。 */
    fun scoreSpread(ranking: WeightRanking): Double {
        if (ranking.scores.size < 2) return 0.0
        val topTotal = ranking.scores.maxByOrNull { it.total }?.total ?: 0.0
        val bottomTotal = ranking.scores.minByOrNull { it.total }?.total ?: 0.0
        return topTotal - bottomTotal
    }

    /** 归一字数表：与藏品同序，空批返回空表。 */
    fun normalizedChars(items: List<WeightItem>): List<Double> {
        val max = maxChars(items)
        return items.map { normalize(it.safeChars, max) }
    }

    /** 两套方案名次是否一致：对照字数优先与完藏优先的排序稳定性。 */
    fun ordersAgree(items: List<WeightItem>, k: Int): Boolean {
        val both = rankBoth(items, k)
        val first = both[WeightScheme.CHAR_FIRST]?.scores?.map { it.itemId }
        val second = both[WeightScheme.PRESERVE_FIRST]?.scores?.map { it.itemId }
        return first == second
    }

    /** 指定编号是否榜首：空榜或编号不符返回 false。 */
    fun isTopItem(ranking: WeightRanking, id: String): Boolean {
        return ranking.topItemId == id
    }

    /** 入榜得分清单：按名次带出总分，供画榜或落表。 */
    fun rankedTotals(ranking: WeightRanking): List<Double> {
        return ranking.scores.map { it.total }
    }
}
