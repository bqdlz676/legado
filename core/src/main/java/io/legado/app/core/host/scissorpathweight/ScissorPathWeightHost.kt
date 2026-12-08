package io.legado.app.core.host.scissorpathweight

/**
 * 双权重排序宿主：归一化 → 加权打分 → 贡献分解 → 降序排定 → TopK 切片。
 * 所有归一与除法先兜底分母为零；NaN 入参回退中性值，不抛异常、不产生 null。
 */
class ScissorPathWeightHost {

    /** 密度归一：夹到 [0,1]；NaN 或无穷大回退 0，避免缺失密度拖垮总分。 */
    private fun normalizeDensity(density: Double): Double {
        // 非有限值（NaN / ±Inf）单独排：密度缺失按零密度处理，不参与加权。
        if (!density.isFinite()) return 0.0
        // 负密度截零，超 1 截 1；保证归一结果落在闭区间。
        if (density <= 0.0) return 0.0
        if (density >= 1.0) return 1.0
        return density
    }

    /** 纸张利用分：耗用越少分越高；最大耗用为零或非正时给中性 0.5，避免除零与极端倾斜。 */
    private fun paperUtilization(paperUse: Double, maxUse: Double): Double {
        // 耗用 NaN 或无穷大按最省处理：记 0 耗用，对应利用分 1。
        if (!paperUse.isFinite()) return 1.0
        // 批次里没有正耗用，说明纸张口径缺失；给中性分 0.5，不偏不倚。
        if (maxUse <= 0.0) return 0.5
        // 按最大耗用归一：本条耗用占最大耗用的比例，取补数即利用分。
        val ratio = paperUse / maxUse
        // 归一结果再夹回 [0,1]，防止个别超耗样本把利用分压成负值。
        if (ratio <= 0.0) return 1.0
        if (ratio >= 1.0) return 0.0
        return 1.0 - ratio
    }

    /** 单条打分：返回总分与两段贡献原值；占比分解在组装条目时计算。 */
    private fun scoreItem(item: WeightItem, scheme: WeightScheme, maxUse: Double): Pair<Double, WeightContribution> {
        // 密度段：权重乘归一密度，反映纹样饱满度贡献。
        val densityNorm = normalizeDensity(item.density)
        val densityContrib = scheme.weightDensity * densityNorm
        // 纸张段：权重乘利用分，反映省纸贡献。
        val paperUtil = paperUtilization(item.paperUseMm2, maxUse)
        val paperContrib = scheme.weightPaper * paperUtil
        // 总分两段相加；权重和恒为 1，总分落在 [0,1]。
        val score = densityContrib + paperContrib
        // 占比先置零，下面按总分兜底再回填；零分条目占比不做除法。
        val contribution = WeightContribution(
            densityContrib = densityContrib,
            paperContrib = paperContrib,
            densityShare = 0.0,
            paperShare = 0.0
        )
        return score to contribution.copy(
            densityShare = shareOf(densityContrib, score),
            paperShare = shareOf(paperContrib, score)
        )
    }

    /** 段占比：段贡献除以总分；总分非正返 0，避免除零与负分母。 */
    private fun shareOf(contrib: Double, score: Double): Double {
        // 总分零值说明两段贡献都为零，占比无定义，兜底 0。
        if (score <= 0.0) return 0.0
        return contrib / score
    }

    /**
     * 主入口：对一批条目按指定方案排序并切 TopK。
     * K 收敛规则：K ≤ 0 返空 TopK；K 大于条目数时取全量；排序同分按密度降序、id 升序兜底。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, k: Int): WeightBoard {
        // 空批次直接返空看板；适用条件：尚未选入花样的空态页面。
        if (items.isEmpty()) {
            return WeightBoard(scheme, 0, emptyList(), emptyList())
        }
        // 批次最大耗用先算出来：纸张利用分归一的基准，整批共用一个基准才可比。
        val maxUse = items.maxOf { if (!it.paperUseMm2.isFinite()) 0.0 else it.paperUseMm2 }
        // 逐条打分并组装排序条目；名次稍后按排定顺序回填。
        val scored = items.map { item ->
            val (score, contribution) = scoreItem(item, scheme, maxUse)
            WeightRanked(
                id = item.id,
                density = item.density,
                paperUseMm2 = item.paperUseMm2,
                score = score,
                contribution = contribution,
                rank = 0
            )
        }
        // 排序：总分降序为主；同分先比密度降序，再比 id 升序，保证结果确定可复现。
        val ordered = scored.sortedWith(
            compareByDescending<WeightRanked> { it.score }
                .thenByDescending { it.density }
                .thenBy { it.id }
        )
        // 名次从 1 起回填；名次只反映排定位置，不改分值。
        val ranked = ordered.mapIndexed { index, entry -> entry.copy(rank = index + 1) }
        // TopK 切片：K 越界先收敛到合法条数；负 K 与零 K 都返空切片。
        val topN = clampK(k, ranked.size)
        val topK = if (topN <= 0) emptyList() else ranked.take(topN)
        // 看板一次组装；全量排序与 TopK 同源，不二次打分。
        return WeightBoard(scheme = scheme, total = ranked.size, ranked = ranked, topK = topK)
    }

    /** K 值收敛：返回落在 [0, size] 区间的条数；供 TopK 切片统一调用。 */
    private fun clampK(k: Int, size: Int): Int {
        // 负 K 视为不要 TopK；超条数则取全量。
        if (k <= 0) return 0
        if (k >= size) return size
        return k
    }

    /** 便捷重载：不传 K 时返回全量排序，TopK 与全量一致。 */
    fun rankAll(items: List<WeightItem>, scheme: WeightScheme): WeightBoard {
        // 复用 rank 主入口，K 取条目总数；避免两套排序逻辑分叉。
        return rank(items, scheme, items.size)
    }

    /** 单条总分出口：供测试与外部快速核对某条目在某方案下的得分。 */
    fun scoreOf(item: WeightItem, scheme: WeightScheme, maxUse: Double): Double {
        // 复用内部打分；maxUse 由调用方按批次口径传入。
        return scoreItem(item, scheme, maxUse).first
    }

    /** 方案权重出口：返回某方案的密度段与纸张段权重，供 Stats 留档。 */
    fun schemeWeights(scheme: WeightScheme): Pair<Double, Double> {
        // 权重取自枚举定义；不允许在运行时改动。
        return scheme.weightDensity to scheme.weightPaper
    }

    /** 双方案对照：同一批条目分别走均衡与密度优先，返回两张看板供稳定性比对。 */
    fun compareSchemes(items: List<WeightItem>): Pair<WeightBoard, WeightBoard> {
        // 两张看板各自独立打分排序；条目原始值不被任一方改动。
        val balanced = rankAll(items, WeightScheme.BALANCED)
        val densityFirst = rankAll(items, WeightScheme.DENSITY_FIRST)
        return balanced to densityFirst
    }

    /** 名次 id 序列出口：全量排序的 id 列表，供上游按名次回写台账。 */
    fun rankIds(board: WeightBoard): List<String> {
        // 直接映射 ranked 列表；空看板返空表，不造哨兵 id。
        return board.ranked.map { it.id }
    }

    /** 条目分解注记：把单条总分与两段占比拼成一句工艺注记，供台账随名次展示。 */
    fun entryText(entry: WeightRanked): String {
        // 文案含总分、花样占比、纸张占比；数值固定两位小数口径由调用方展示。
        return "${entry.id} 总分 ${entry.score}：花样段 ${entry.contribution.densityShare}，纸张段 ${entry.contribution.paperShare}"
    }

    /** 方案清单出口：返回两套方案中文名，供界面方案切换枚举留档。 */
    fun availableSchemes(): List<String> {
        // 枚举顺序即方案顺序；不允许运行时增删方案。
        return WeightScheme.values().map { it.zh }
    }

    /** 最高分出口：全量排序榜首总分；空看板返分值下界哨兵。 */
    fun maxScore(board: WeightBoard): Double {
        // 首条即最高分；空表返 WeightLimit.SCORE_MIN，避免解包风险。
        return board.ranked.firstOrNull()?.score ?: WeightLimit.SCORE_MIN
    }

    /** 最低分出口：全量排序榜尾总分；空看板返分值下界哨兵。 */
    fun minScore(board: WeightBoard): Double {
        // 末条即最低分；与 maxScore 对称，空表返下界。
        return board.ranked.lastOrNull()?.score ?: WeightLimit.SCORE_MIN
    }

    /** 指定名次条目出口：名次从 1 起；越界名次返 null 由调用方兜底，本方法不造哨兵条目。 */
    fun atRank(board: WeightBoard, rank: Int): WeightRanked? {
        // 名次转下标；越界（≤0 或超总数）返 null，命中返回对应条目。
        if (rank <= 0 || rank > board.ranked.size) return null
        return board.ranked[rank - 1]
    }

    /** 亚军出口：返回第二名条目；不足两条返 null，由调用方兜底。 */
    fun runnerUp(board: WeightBoard): WeightRanked? {
        // 名次 2 对应下标 1；复用 atRank 出口，不另写越界判断。
        return atRank(board, 2)
    }

    /** 方案标签出口：返回当前方案英文名，供机器可读的口径留档。 */
    fun schemeTag(scheme: WeightScheme): String {
        // 英文名与枚举 name 一致；中文名走 scheme.zh，两者不混用。
        return scheme.name
    }

    /** 幂等入口：同一批次与方案连排两次，首条 id 与总分序列一致。 */
    fun rankTwice(items: List<WeightItem>, scheme: WeightScheme): Pair<WeightBoard, WeightBoard> {
        // 两次各排一遍；Host 无缓存无随机，排序结果同源同值。
        val first = rankAll(items, scheme)
        val second = rankAll(items, scheme)
        return first to second
    }
}
