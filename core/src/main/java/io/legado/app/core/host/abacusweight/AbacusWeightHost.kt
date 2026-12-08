package io.legado.app.core.host.abacusweight

/**
 * 双权重排序 Host：按量程分与精度分合成总分，输出 TopK 与贡献分解。
 *
 * 规则：
 * - 校验先于合成：空榜、非法 K、空标识、非法浮点分别收口为错误码；
 * - 排序总分降序，平分按 id 字典序升序兜底，保证榜单可复现；
 * - 贡献分解 = 权重 × 单项分，两项之和等于总分。
 */
class AbacusWeightHost {

    /** 主入口：对一批器具做双权重排序。
     *  适用条件：items 非空、topK 为正整数、id 非空、分数有限。 */
    fun rank(items: List<AbacusWeightItem>, config: AbacusWeightConfig): AbacusWeightResult {
        // 第一步：空榜拦截。空表谈不上排序，直接回落空榜单错误对象。
        if (items.isEmpty()) {
            return AbacusWeightResult.error(AbacusWeightCode.ERR_EMPTY, config.scheme, config.topK)
        }

        // 第二步：TopK 校验。K 为零或负时无法切榜，先于分数校验拦截。
        if (config.topK <= 0) {
            return AbacusWeightResult.error(AbacusWeightCode.ERR_TOPK_INVALID, config.scheme, config.topK)
        }

        // 第三步：标识校验。空 id 会让平分兜底与回源都失效。
        val blankId = items.firstOrNull { it.id.isBlank() }
        if (blankId != null) {
            return AbacusWeightResult.error(AbacusWeightCode.ERR_ID_BLANK, config.scheme, config.topK)
        }

        // 第四步：分数合法性校验。NaN/Inf 参与排序会把比较结果吞掉。
        val nanItem = items.firstOrNull {
            !it.rangeScore.isFinite() || !it.precisionScore.isFinite()
        }
        if (nanItem != null) {
            return AbacusWeightResult.error(AbacusWeightCode.ERR_SCORE_NAN, config.scheme, config.topK)
        }

        // 合成贡献并排序：先逐条算总分与分解，再一次性排序。
        val scheme = config.scheme
        val scored = items.map { item -> scoreOne(item, scheme) }
        val sorted = sortDeterministic(scored)
        val ranked = sorted.mapIndexed { index, ranked ->
            ranked.copy(rank = index + 1)
        }

        // TopK 切片：K 超过条目数时截断为全部条目，不补空位。
        val k = config.topK.coerceAtMost(ranked.size)
        val topK = ranked.take(k)

        return AbacusWeightResult.success(scheme, config.topK, ranked, topK)
    }

    /** 单条贡献分解：量程贡献与精度贡献分别算出，总分取两项之和。
     *  适用条件：分数已校验为有限值。 */
    private fun scoreOne(item: AbacusWeightItem, scheme: AbacusWeightScheme): AbacusWeightRanked {
        val rangeContrib = scheme.rangeWeight * item.rangeScore
        val precisionContrib = scheme.precisionWeight * item.precisionScore
        val total = rangeContrib + precisionContrib
        return AbacusWeightRanked(
            id = item.id,
            rank = 0,
            total = total,
            rangeContrib = rangeContrib,
            precisionContrib = precisionContrib
        )
    }

    /** 确定性排序：总分降序；平分按 id 字典序升序。
     *  为什么加 id 兜底：同分时若不固定次序，集合遍历顺序变化会导致榜单漂移。 */
    private fun sortDeterministic(scored: List<AbacusWeightRanked>): List<AbacusWeightRanked> {
        val byTotal = compareByDescending<AbacusWeightRanked> { it.total }
        val idOrder = if (AbacusWeightConstants.TIE_BREAK_ASC_ID) {
            byTotal.thenBy { it.id }
        } else {
            byTotal.thenByDescending { it.id }
        }
        return scored.sortedWith(idOrder)
    }

    /** 方案切换重算：同一批器具换一套权重再排一次，便于对比两种口径。
     *  适用条件：原条目保持不变，只换方案与 K。 */
    fun reswitch(
        items: List<AbacusWeightItem>,
        original: AbacusWeightResult,
        newScheme: AbacusWeightScheme
    ): AbacusWeightResult {
        val config = AbacusWeightConfig(newScheme, original.requestedK)
        return rank(items, config)
    }

    /** 幂等自检：同一输入排两次，榜单 id 序列与总分必须一致。 */
    fun sameInputTwice(items: List<AbacusWeightItem>, config: AbacusWeightConfig): Boolean {
        val first = rank(items, config)
        val second = rank(items, config)
        if (first.ok != second.ok || first.allRanked.size != second.allRanked.size) return false
        return first.allRanked.map { it.id } == second.allRanked.map { it.id } &&
            first.allRanked.map { it.total } == second.allRanked.map { it.total }
    }

    /** 榜首依赖项：返回榜首主要靠量程还是精度。
     *  适用条件：成功榜单；错误或空榜回落“无”。 */
    fun leadingContributor(result: AbacusWeightResult): String {
        if (!result.ok || result.allRanked.isEmpty()) return "无"
        val top = result.allRanked.first()
        return if (top.rangeContrib >= top.precisionContrib) "量程" else "精度"
    }

    /** 方案权重校验：枚举内两套权重之和恒为 1，供测试层回归口径。 */
    fun schemeWeightSum(scheme: AbacusWeightScheme): Double {
        return scheme.rangeWeight + scheme.precisionWeight
    }
}
