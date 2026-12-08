package io.legado.app.core.host.dripweight


/**
 * 双权重排序入口。
 *
 * 评分口径：
 * 承泪段 = 承泪权重 × drip / (1 + drip)；耗锡段 = 耗锡权重 × 1 / (1 + tin)。
 * 两段都用饱和反比/正比压到 0–1 区间，避免单个大单把排序完全压垮；
 * 综合得分 = 两段之和，越高越靠前。
 *
 * 为什么耗锡取反比：耗锡越低越好，直接进加权会变成“锡越多分越高”，方向相反，
 * 故先取 1/(1+tin) 转为正向指标再加权。
 */
class DripweightHost {

    /**
     * 按指定方案给台次排序并输出 TopK。
     *
     * @param items 待排台次指标
     * @param scheme 权重方案：均衡 / 省锡优先
     * @param topK 截取前列条数；非正数返回空前列列表
     * @return 确定的 RankResult；非法指标剔出排序但计入 invalidCount，不抛异常。
     */
    fun rank(items: List<DripItem>, scheme: WeightScheme, topK: Int): RankResult {
        val scored = items.map { item -> scoreOne(item, scheme) }
        val valid = scored.filter { it.valid }
        val invalid = scored.size - valid.size

        // 排序：得分降序；同分时按标识升序兜底，保证重复运行顺序确定、幂等。
        val ordered = valid.sortedWith(
            compareByDescending<ScoredItem> { it.score }.thenBy { it.id }
        )

        // 名次从 1 起顺序回填；名次只对有效件有意义。
        val rankedWithRank = ordered.mapIndexed { index, item -> item.copy(rank = index + 1) }

        // 截取 TopK：K 非正给空列表；K 超出条数给全量，不截断报错。
        val limit = if (topK <= 0) 0 else topK
        val top = if (limit >= rankedWithRank.size) rankedWithRank else rankedWithRank.subList(0, limit)

        return RankResult(
            scheme = scheme,
            total = scored.size,
            invalidCount = invalid,
            ranked = rankedWithRank,
            topK = top
        )
    }

    /**
     * 筛出指标有效的台次。
     * 适用条件：上游只想要可排序清单；无效件仍可走 rank 留痕，两条入口互不影响。
     */
    fun validItems(items: List<DripItem>): List<DripItem> {
        return items.filter { isValid(it) }
    }

    /** 比较两件台次在指定方案下的先后；只比综合分，供上层自定义排序复用同一套口径。 */
    fun compare(a: DripItem, b: DripItem, scheme: WeightScheme): Int {
        val scoreA = scoreOne(a, scheme).score
        val scoreB = scoreOne(b, scheme).score
        return scoreB.compareTo(scoreA)
    }

    /** 取前列台次标识列表；只回名次标识不回分解，报告只看名次时不必再遍历得分条目。 */
    fun topIds(result: RankResult): List<String> {
        return result.topK.map { it.id }
    }

    /** 回查某台次名次；不在有效榜单时返回 0，不抛异常。 */
    fun rankOf(id: String, result: RankResult): Int {
        val hit = result.ranked.firstOrNull { it.id == id }
        return hit?.rank ?: 0
    }

    /**
     * 单件两段分值表：承泪段、耗锡段各一行。
     * 用途：台账核对得分来源；表内顺序固定，便于逐行对照。
     */
    fun segmentTable(item: ScoredItem): List<Pair<String, Double>> {
        return listOf(
            "承泪段" to item.dripSegment,
            "耗锡段" to item.tinSegment
        )
    }

    /** 全部可选权重方案，固定两套；供界面与报告枚举口径对齐。 */
    fun allSchemes(): List<WeightScheme> {
        return WeightScheme.values().toList()
    }

    /** 可选方案套数；固定两套，接口据此校验方案入参是否落在已知集合内。 */
    fun schemeCount(): Int {
        return allSchemes().size
    }

    /** 回查方案权重；与枚举保持同一口径，不另造一套系数。 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> {
        return scheme.dripWeight to scheme.tinWeight
    }

    /**
     * 方案理论得分区间：下限取两段饱和反比趋零，上限取两段饱和值之和。
     * 用途：校验实际得分是否落在合理带内；不参与单件排序。
     */
    fun theoreticalRange(scheme: WeightScheme): Pair<Double, Double> {
        val lower = ScoreRange.MIN_SHARE
        val upper = scheme.dripWeight + scheme.tinWeight
        return lower to upper
    }

    /**
     * 生成单件得分分解说明。
     * 为什么单独提供：台账需要人读摘要，数值分解仍在 ScoredItem 里供机器取用，
     * 文字不参与排序计算，避免两套口径漂移。
     */
    fun explain(item: ScoredItem): String {
        if (!item.valid) {
            return "${item.id}：指标无效，未参与排序"
        }
        return "${item.id}：得分${round2(item.score)}，" +
            "承泪占比${shareText(item.dripShare)}，耗锡占比${shareText(item.tinShare)}"
    }

    /** 全量有效台次的说明文字列表，按名次顺序；与 idsOf 同序，报告逐行念榜时标识与文字可对位。 */
    fun explainAll(result: RankResult): List<String> {
        return result.ranked.map { explain(it) }
    }

    /** 全量有效台次标识列表，按名次顺序；与 explainAll 同序，便于标识列与说明列并排对照。 */
    fun idsOf(result: RankResult): List<String> {
        return result.ranked.map { it.id }
    }

    /** 判断单件得分主要来自承泪段；占比相等时按耗锡侧计，不偏置。 */
    fun dominatesDrip(item: ScoredItem): Boolean {
        return item.dripShare > item.tinShare
    }

    /** 单件两段占比表：承泪占比、耗锡占比各一行；两行合计应为 1.0，供台账逐行核对分解闭合。 */
    fun shareTable(item: ScoredItem): List<Pair<String, Double>> {
        return listOf(
            "承泪占比" to item.dripShare,
            "耗锡占比" to item.tinShare
        )
    }

    /** 算单件两段分值、总分与占比；指标非法时返回零值无效对象。 */
    private fun scoreOne(item: DripItem, scheme: WeightScheme): ScoredItem {
        // 非法判定：任一指标非有限或为负，整件不进排序。
        if (!isValid(item)) {
            return ScoredItem(
                id = item.id,
                drip = item.drip,
                tin = item.tin,
                score = 0.0,
                dripSegment = 0.0,
                tinSegment = 0.0,
                dripShare = 0.0,
                tinShare = 0.0,
                valid = false,
                rank = 0
            )
        }

        // 承泪段：饱和正比，承泪越多分越高。
        val dripSegment = scheme.dripWeight * item.drip / (ScoreAssumption.SATURATION_OFFSET + item.drip)
        // 耗锡段：饱和反比，耗锡越少分越高。
        val tinSegment = scheme.tinWeight / (ScoreAssumption.SATURATION_OFFSET + item.tin)
        // 全零输入得零分（Host.kt:179 注记口径）；非零同值仍回中性 0.5
        val allZero = item.drip == 0.0 && item.tin == 0.0
        val finalDripSegment = if (allZero) 0.0 else dripSegment
        val finalTinSegment = if (allZero) 0.0 else tinSegment
        val score = finalDripSegment + finalTinSegment

        // 占比分解：两段分值占总分的比例；总分贴零（理论上仅输入全零时）保护除零。
        var dripShare = 0.0
        var tinShare = 0.0
        if (score > ScoreAssumption.EPS) {
            dripShare = finalDripSegment / score
            tinShare = finalTinSegment / score
        }

        return ScoredItem(
            id = item.id,
            drip = item.drip,
            tin = item.tin,
            score = score,
            dripSegment = finalDripSegment,
            tinSegment = finalTinSegment,
            dripShare = dripShare,
            tinShare = tinShare,
            valid = true,
            rank = 0
        )
    }

    /** 指标有效性：有限且非负；空标识不在此处拦截，留给展示层。 */
    private fun isValid(item: DripItem): Boolean {
        return isFinite(item.drip) && isFinite(item.tin) && item.drip >= 0.0 && item.tin >= 0.0
    }

    /** 保留两位小数的展示口径；不参与推算，只影响 explain 文字。 */
    private fun round2(value: Double): Double {
        return Math.round(value * 100.0) / 100.0
    }

    /** 占比转百分比文字，保留一位小数。 */
    private fun shareText(share: Double): String {
        val percent = Math.round(share * 1000.0) / 10.0
        return "${percent}%"
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
