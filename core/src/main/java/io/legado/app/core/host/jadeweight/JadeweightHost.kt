package io.legado.app.core.host.jadeweight

/**
 * jadeweight 评级宿主：双权重合成重要度分，输出全榜、TopK 与贡献分解。
 * 适用条件：铭文数非负整数，纹饰密度落在 [0,1]；方案由枚举显式指定。
 * 设计约束：空列表与非法入参返回带错误码的空榜结果，不抛异常；并列按 id 升序兜底。
 */
class JadeweightHost {

    /** 主入口：先校验列表与逐条合法性，再算分、排序、截 TopK，一趟完成。 */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): WeightResult {
        if (items.isEmpty()) {
            return emptyResult(scheme, WeightError.EMPTY_LIST)
        }
        for (item in items) {
            val itemError = validateItem(item)
            if (itemError != WeightError.OK) {
                return emptyResult(scheme, itemError)
            }
        }
        val scored = items.map { item ->
            WeightRanked(
                item = item,
                contribution = scoreItem(item, scheme),
                rank = 0
            )
        }
        val sorted = scored.sortedWith(
            compareByDescending<WeightRanked> { it.contribution.total }
                .thenBy { it.item.id }
        )
        val numbered = sorted.mapIndexed { index, ranked ->
            ranked.copy(rank = index + 1)
        }
        val k = if (topK <= 0) 0 else topK
        val top = if (k >= numbered.size) numbered else numbered.take(k)
        val note = if (k == 0) {
            WeightError.BAD_TOPK.message
        } else {
            "按${scheme.label}排出 ${numbered.size} 件，TopK 取 ${top.size} 件"
        }
        return WeightResult(
            scheme = scheme,
            ranked = numbered,
            topK = top,
            error = if (k == 0) WeightError.BAD_TOPK else WeightError.OK,
            note = note
        )
    }

    /** 单条评分：铭文归一到基准字数，密度直接取用，分项加权后合计。 */
    fun scoreItem(item: WeightItem, scheme: WeightScheme): WeightContribution {
        val charNorm = normalizeChars(item.inscriptionChars)
        val rawDensity = item.ornamentDensity
        // 夹紧对 NaN/±Inf 的比较恒为 false，非有限值会被原样透传；先判有限，非有限归中性下限，不把脏值带进份额与排序。
        val density = if (rawDensity.isFinite()) {
            rawDensity.coerceIn(WEIGHT_DENSITY_MIN, WEIGHT_DENSITY_MAX)
        } else {
            WEIGHT_DENSITY_MIN
        }
        val charPart = scheme.charWeight * charNorm
        val densityPart = scheme.densityWeight * density
        val total = charPart + densityPart
        val charShare = if (total > 0.0) charPart / total else 0.0
        val densityShare = if (total > 0.0) densityPart / total else 0.0
        return WeightContribution(
            charPart = charPart,
            densityPart = densityPart,
            total = total,
            charShare = charShare,
            densityShare = densityShare
        )
    }

    /** 铭文归一：负值与缺失在入口已拦，这里把超长铭文钳到基准字数，保证分项有上界。 */
    private fun normalizeChars(chars: Int): Double {
        if (chars <= 0) {
            return 0.0
        }
        val capped = if (chars > WEIGHT_CHARS_BASELINE) WEIGHT_CHARS_BASELINE else chars
        return capped.toDouble() / WEIGHT_CHARS_BASELINE
    }

    /** 单件份额文本：返回铭文与纹饰贡献占比的可读说明，供卡片分解展示。 */
    fun shareText(item: WeightItem, scheme: WeightScheme): String {
        val contribution = scoreItem(item, scheme)
        val charPercent = "%.0f".format(contribution.charShare * 100)
        val densityPercent = "%.0f".format(contribution.densityShare * 100)
        return "铭文占 $charPercent%，纹饰占 $densityPercent%"
    }

    /** 两件器物比较：总分高者在前，并列再按 id 升序，保证排序可复现。 */
    fun compare(a: WeightRanked, b: WeightRanked): Int {
        val byTotal = b.contribution.total.compareTo(a.contribution.total)
        if (byTotal != 0) {
            return byTotal
        }
        return a.item.id.compareTo(b.item.id)
    }

    /** 名次分档：榜首按比例取，剩余名次对半分入中坚与末流，空榜归末流。 */
    fun rankBand(entry: WeightRanked, total: Int): RankBand {
        if (total <= 0) {
            return RankBand.BOTTOM
        }
        val topCount = (total * WEIGHT_TOP_RATIO).toInt().coerceAtLeast(1)
        return when {
            entry.rank <= topCount -> RankBand.TOP
            entry.rank <= (total + topCount) / 2 -> RankBand.MIDDLE
            else -> RankBand.BOTTOM
        }
    }

    /** 双方案差值：同一器物在铭文偏重与均衡下的总分之差，正值表示铭文偏重更有利。 */
    fun schemeDelta(item: WeightItem): Double {
        val balanced = scoreItem(item, WeightScheme.BALANCED).total
        val inscribed = scoreItem(item, WeightScheme.INSCRIPTION_FIRST).total
        return inscribed - balanced
    }

    /** 逐条校验：铭文负数成铭文错误码，密度越界成密度错误码，先错先返。 */
    private fun validateItem(item: WeightItem): WeightError {
        if (item.inscriptionChars < 0) {
            return WeightError.ILLEGAL_CHARS
        }
        val density = item.ornamentDensity
        if (density.isNaN() || density < WEIGHT_DENSITY_MIN || density > WEIGHT_DENSITY_MAX) {
            return WeightError.ILLEGAL_DENSITY
        }
        return WeightError.OK
    }

    /** 空榜兜底：方案与错误码保留，两榜为空列表，调用方无需判空。 */
    private fun emptyResult(scheme: WeightScheme, error: WeightError): WeightResult {
        return WeightResult(
            scheme = scheme,
            ranked = emptyList(),
            topK = emptyList(),
            error = error,
            note = error.message
        )
    }
}
