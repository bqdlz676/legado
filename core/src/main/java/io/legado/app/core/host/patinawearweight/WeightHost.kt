package io.legado.app.core.host.patinawearweight

// 双权重排序编排层：批次校验 → 极值归一 → 合成打分 → 稳定排序 → 截取 TopK。
// 坏批次返回确定空列表信封，不抛异常；排序结果可复现。

/** 双权重排序入口；无内部状态，同一批次同一方案重复排序结果一致（幂等）。 */
class WeightHost {

    /** 主入口：按指定方案给整批竹刻件排序，返回 TopK 与全量分解。
     *  校验顺序：先空批次，再逐条有限值，最后 K 值；
     *  空批次不进入极值计算，避免对空集取 min/max。 */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, k: Int): WeightResult {
        if (items.isEmpty()) {
            return fail(WeightCode.ERR_EMPTY_BATCH, "批次为空，无可排条目", scheme)
        }
        val nonFinite = items.firstOrNull { !it.area.isFinite() || !it.depth.isFinite() }
        if (nonFinite != null) {
            return fail(
                WeightCode.ERR_ITEM_NON_FINITE,
                "条目 ${nonFinite.id} 的面积或刻深为 NaN/无穷大",
                scheme
            )
        }
        if (k <= 0) {
            return fail(WeightCode.ERR_K_NON_POSITIVE, "TopK 数量必须为正整数", scheme)
        }

        val minArea = items.minOf { it.area }
        val maxArea = items.maxOf { it.area }
        val minDepth = items.minOf { it.depth }
        val maxDepth = items.maxOf { it.depth }

        val ranked = items.map { item ->
            val areaNorm = WeightStats.normalize(item.area, minArea, maxArea)
            val depthNorm = WeightStats.normalize(item.depth, minDepth, maxDepth)
            val contribution = WeightStats.contribution(areaNorm, depthNorm, scheme)
            WeightRanked(
                id = item.id,
                score = WeightStats.totalScore(contribution),
                rank = 0,
                contribution = contribution
            )
        }

        // 稳定排序：总分降序；并列时编号升序，保证同批次多次运行名次一致。
        val sorted = ranked.sortedWith(
            compareByDescending<WeightRanked> { it.score }.thenBy { it.id }
        )
        val withRank = sorted.mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        val topN = WeightStats.clampK(k, withRank.size)
        val topK = withRank.take(topN)
        return WeightResult(
            code = WeightCode.OK,
            message = "按${scheme.label}方案排出 ${withRank.size} 件，Top${topN}",
            scheme = scheme,
            topK = topK,
            all = withRank
        )
    }

    /** 便捷重载：默认均衡方案，供快速横评使用。 */
    fun rank(items: List<WeightItem>, k: Int): WeightResult =
        rank(items, WeightScheme.BALANCED, k)

    /** 双方案对照：同一批次分别用均衡与面积优先各排一次，供复盘名次漂移。 */
    fun compareSchemes(items: List<WeightItem>, k: Int): Map<WeightScheme, WeightResult> =
        mapOf(
            WeightScheme.BALANCED to rank(items, WeightScheme.BALANCED, k),
            WeightScheme.AREA_FIRST to rank(items, WeightScheme.AREA_FIRST, k)
        )

    /** 只读查询：批次最高分条目；坏批次回落空条目，不抛异常。 */
    fun topOne(items: List<WeightItem>, scheme: WeightScheme): WeightRanked {
        val result = rank(items, scheme, 1)
        return result.topK.firstOrNull() ?: WeightStats.zeroRanked()
    }

    /** 批次汇总：排序通过后统计平均分、头名编号与两维均值。
     *  坏批次回落全零汇总，头名为空串；汇总复用 rank 的校验结果，不另判 NaN。 */
    fun summarize(items: List<WeightItem>, scheme: WeightScheme, k: Int): WeightBatchSummary {
        val result = rank(items, scheme, k)
        if (result.code != WeightCode.OK) {
            return WeightBatchSummary(
                total = items.size,
                accepted = 0,
                rejected = items.size,
                averageScore = 0.0,
                topId = "",
                averageArea = WeightStats.averageArea(items),
                averageDepth = WeightStats.averageDepth(items),
                scheme = scheme
            )
        }
        val scores = result.all.map { it.score }
        val topId = result.all.firstOrNull()?.id ?: ""
        return WeightBatchSummary(
            total = items.size,
            accepted = result.all.size,
            rejected = 0,
            averageScore = WeightStats.average(scores),
            topId = topId,
            averageArea = WeightStats.averageArea(items),
            averageDepth = WeightStats.averageDepth(items),
            scheme = scheme
        )
    }

    /** TopK 编号列表只读查询；坏批次回落空列表。 */
    fun topIds(items: List<WeightItem>, scheme: WeightScheme, k: Int): List<String> =
        rank(items, scheme, k).topK.map { it.id }

    /** 末位条目只读查询；坏批次回落零条目，不抛异常。 */
    fun worstItem(items: List<WeightItem>, scheme: WeightScheme): WeightRanked {
        val result = rank(items, scheme, 1)
        return result.all.lastOrNull() ?: WeightStats.zeroRanked()
    }

    /** 高于得分阈值的条目数只读查询；坏批次记 0。 */
    fun countAbove(items: List<WeightItem>, scheme: WeightScheme, threshold: Double): Int {
        val result = rank(items, scheme, items.size)
        return WeightStats.countAbove(result.all, threshold)
    }

    /** 方案标签反查透传：供外部按中文标签切方案，未命中回落均衡。 */
    fun schemeByLabel(label: String): WeightScheme = WeightStats.schemeByLabel(label)

    /** 结果描述串：头名编号、得分与贡献占比，供日志同源展示。 */
    fun describe(result: WeightResult): String {
        if (result.code != WeightCode.OK) return result.message
        val top = result.topK.firstOrNull() ?: return "无可展示条目"
        return "${top.id} 得分 ${"%.2f".format(top.score)}，" + WeightStats.shareText(top.contribution)
    }

    /** 全量名次编号列表只读查询；坏批次回落空列表。 */
    fun rankedIds(items: List<WeightItem>, scheme: WeightScheme): List<String> =
        rank(items, scheme, items.size).all.map { it.id }

    /** 两套方案名称只读列表：供方案切换控件同源取标签。 */
    fun schemeNames(): List<String> = WeightScheme.values().map { it.label }

    /** 单条主导维度只读查询；查不到或坏批次记持平。 */
    fun dominantOf(id: String, items: List<WeightItem>, scheme: WeightScheme): String {
        val result = rank(items, scheme, items.size)
        val entry = result.all.firstOrNull { it.id == id } ?: return "持平"
        return WeightStats.dominantDimension(entry)
    }

    /** 并列条目对数只读查询：相邻条目得分相同即计一对。
     *  供复盘排序稳定性，并列多时说明批次区分度不足。 */
    fun tieCount(items: List<WeightItem>, scheme: WeightScheme): Int {
        val ranked = rank(items, scheme, items.size).all
        var ties = 0
        for (index in 1 until ranked.size) {
            if (WeightStats.isTie(ranked[index - 1], ranked[index])) ties += 1
        }
        return ties
    }

    /** 统一失败信封：topK 与 all 均为空列表，scheme 保留请求值便于复盘。 */
    private fun fail(code: Int, message: String, scheme: WeightScheme): WeightResult =
        WeightResult(
            code = code,
            message = message,
            scheme = scheme,
            topK = emptyList(),
            all = emptyList()
        )
}
