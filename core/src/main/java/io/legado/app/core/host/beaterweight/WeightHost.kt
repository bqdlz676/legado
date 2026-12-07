package io.legado.app.core.host.beaterweight

/**
 * 排序结果包：校验码与榜单成对返回，榜单列表永远非 null。
 */
data class WeightResult(
    val code: WeightSpec.WeightCode,
    val ranked: List<WeightStats>
)

/**
 * 三方案对照记录：同一条规格在均衡/经重/纬重三套权重下的分值与倾向。
 *
 * 口径：[leanSide] 由经重分与纬重分的差值方向判定，
 * 差值过半档记经向或纬向，接近持平记均衡。
 */
data class SchemeCompare(
    val id: String,
    val balancedScore: Double,
    val warpScore: Double,
    val weftScore: Double,
    val leanSide: String
)

/**
 * 榜单汇总：一组规格在当前权重方案下的总体分布。
 *
 * 口径：
 * - [count] 参与排序的合法条数。
 * - [topScore] 榜首综合分，[averageScore] 全体平均综合分。
 * - [schemeLabel] 当前权重方案名称。
 * - [warpLeanCount] 原始经密占比过半的经向型条数。
 * - [weftLeanCount] 原始纬密占比过半的纬向型条数。
 */
data class WeightSummary(
    val count: Int,
    val topScore: Double,
    val averageScore: Double,
    val schemeLabel: String,
    val warpLeanCount: Int,
    val weftLeanCount: Int
)

/**
 * 规格排序 Host：按经密、纬密双权重合成综合分，输出 TopK 与贡献分解。
 *
 * 计算口径：
 * - 综合分 S = w经·经密 + w纬·纬密，权重由 [WeightSpec.WeightScheme] 决定，三套可切。
 * - 贡献分解：经贡献 = w经·经密，纬贡献 = w纬·纬密，占比 = 贡献 / S。
 * - 排序：综合分降序；同分按标识字典序升序，保证结果确定可复现。
 * - TopK：K 大于候选数时返回全部；K 非法返回空榜单与错误码。
 *
 * 本类为纯函数：无状态，同入参重复排序结果一致（幂等）。
 */
class WeightHost {

    /**
     * 主入口：校验清单与 TopK，合法则算分、排序、截断。
     *
     * 校验顺序：先空清单，再 K，再逐条密度；任一不合法即整体返回错误码，
     * 避免半张榜单进入界面层造成口径混乱。
     */
    fun rank(
        specs: List<WeightSpec>,
        scheme: WeightSpec.WeightScheme,
        topK: Int
    ): WeightResult {
        if (specs.isEmpty()) {
            return WeightResult(WeightSpec.WeightCode.EMPTY_SPECS, emptyList())
        }
        if (topK <= 0) {
            return WeightResult(WeightSpec.WeightCode.INVALID_K, emptyList())
        }
        for (spec in specs) {
            val code = spec.validate()
            if (code != WeightSpec.WeightCode.OK) {
                return WeightResult(code, emptyList())
            }
        }

        val entries = specs.map { spec ->
            val warpContrib = scheme.warpWeight * spec.warpDensity
            val weftContrib = scheme.weftWeight * spec.weftDensity
            val score = warpContrib + weftContrib
            val warpShare = if (score > 0.0) warpContrib / score else 0.0
            val weftShare = if (score > 0.0) weftContrib / score else 0.0
            WeightStats(
                rank = 0,
                id = spec.id,
                score = score,
                warpContrib = warpContrib,
                weftContrib = weftContrib,
                warpShare = warpShare,
                weftShare = weftShare,
                warpDensity = spec.warpDensity,
                weftDensity = spec.weftDensity,
                warpDensityShare = spec.warpShareOfDensity(),
                rankPct = 0.0,
                densityCategory = spec.densityCategory(),
                scoreBand = WeightStats.bandOf(score)
            )
        }

        val sorted = entries.sortedWith(
            compareByDescending<WeightStats> { it.score }.thenBy { it.id }
        )
        val clipped = if (topK < sorted.size) sorted.take(topK) else sorted
        val total = sorted.size.toDouble()
        val ranked = clipped.mapIndexed { index, stats ->
            stats.copy(rank = index + 1, rankPct = (index + 1) / total)
        }
        return WeightResult(WeightSpec.WeightCode.OK, ranked)
    }

    /** 裸值便捷入口：按标识、双密度组装候选后排序。 */
    fun rankRaw(
        items: List<Triple<String, Double, Double>>,
        scheme: WeightSpec.WeightScheme,
        topK: Int
    ): WeightResult {
        val specs = items.map { WeightSpec(it.first, it.second, it.third) }
        return rank(specs, scheme, topK)
    }

    /**
     * 单条综合分速算：供对照两套权重下同规格的分值差。
     *
     * 适用条件：密度已通过校验；未校验时 NaN 会原样透传到分值。
     */
    fun scoreOf(spec: WeightSpec, scheme: WeightSpec.WeightScheme): Double =
        scheme.warpWeight * spec.warpDensity + scheme.weftWeight * spec.weftDensity

    /**
     * 方案倾向差：经重分减纬重分，正值偏经向，负值偏纬向。
     *
     * 用途：同一规格在两套极端权重下的摆幅，摆幅越大越依赖权重选择。
     */
    fun schemeGap(spec: WeightSpec): Double =
        scoreOf(spec, WeightSpec.WeightScheme.WARP_LEAN) -
            scoreOf(spec, WeightSpec.WeightScheme.WEFT_LEAN)

    /**
     * 逐条查首条非法候选：返回首个错误码，全合法返回 OK。
     *
     * 供上游在排序前先定位脏数据条目，避免拿到空榜单再反推原因。
     */
    fun findInvalid(specs: List<WeightSpec>): WeightSpec.WeightCode {
        for (spec in specs) {
            val code = spec.validate()
            if (code != WeightSpec.WeightCode.OK) return code
        }
        return WeightSpec.WeightCode.OK
    }

    /**
     * 三方案对照：逐条算三套权重分值并判定倾向侧。
     *
     * 倾向判定：经重分高出纬重分一成以上记经向，反之为纬向，差距不大记均衡；
     * 对照只做分值换算，不改变原排序，非法条目按其原始密度参与会得到偏差分，
     * 调用前应先过 [findInvalid]。
     */
    fun compareAll(specs: List<WeightSpec>): List<SchemeCompare> =
        specs.map { spec ->
            val balanced = scoreOf(spec, WeightSpec.WeightScheme.BALANCED)
            val warp = scoreOf(spec, WeightSpec.WeightScheme.WARP_LEAN)
            val weft = scoreOf(spec, WeightSpec.WeightScheme.WEFT_LEAN)
            val gap = warp - weft
            val lean = when {
                gap > balanced * 0.1 -> "经向"
                gap < -balanced * 0.1 -> "纬向"
                else -> "均衡"
            }
            SchemeCompare(spec.id, balanced, warp, weft, lean)
        }

    /**
     * TopK 钳制：K 落到 [1, 候选数] 区间，防止零值或越界截断。
     *
     * 候选为空时下界取 1，由 [rank] 的空清单校验先行拦截。
     */
    fun clampedTopK(specs: List<WeightSpec>, topK: Int): Int =
        topK.coerceIn(1, specs.size.coerceAtLeast(1))

    /**
     * 榜单汇总：在完整排序结果上统计疏密与倾向分布。
     *
     * 汇总基于全部合法候选而非截断后的 TopK，避免只看榜首造成分布偏差；
     * 非法候选由 [rank] 先返回错误码，本方法收到空榜单时给出零值汇总。
     */
    fun summarize(
        specs: List<WeightSpec>,
        scheme: WeightSpec.WeightScheme
    ): WeightSummary {
        val result = rank(specs, scheme, specs.size.coerceAtLeast(1))
        if (result.code != WeightSpec.WeightCode.OK || result.ranked.isEmpty()) {
            return WeightSummary(0, 0.0, 0.0, scheme.label, 0, 0)
        }
        val ranked = result.ranked
        val topScore = ranked.first().score
        val averageScore = ranked.map { it.score }.average()
        val warpLean = ranked.count { it.warpDensityShare > 0.5 }
        val weftLean = ranked.count { it.warpDensityShare < 0.5 }
        return WeightSummary(
            count = ranked.size,
            topScore = topScore,
            averageScore = averageScore,
            schemeLabel = scheme.label,
            warpLeanCount = warpLean,
            weftLeanCount = weftLean
        )
    }
}
