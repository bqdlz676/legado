package io.legado.app.core.host.resistfoldweight

/**
 * 双权重排序 Host：归一化 → 双线性加权 → 贡献分解 → TopK 截取。
 * 适用条件：深度与耗靛均为非负相对值；同值批次按批次号升序兜底，保证排序确定可复现。
 *
 * 收口取舍：非法条目先剔出归一化样本，脏值不拉偏 min/max；耗靛先归一化再取反作为省靛效率，低耗靛才高分；退化区间取中位 FLAT_NORM 不除零；TopK 钳到 [1, 合法条数]，K 小于 1 取一、超量取全；得分下限保护不出现负分；同分按批次号升序兜底，两次排序顺序确定。
 */
class ResistfoldweightHost {

    /** 主入口：按指定方案给批次排序，返回 TopK 条目与剔除数 */
    fun rank(batches: List<DyeBatch>, scheme: WeightScheme, topK: Int): RankResult {
        // 先分合法/非法：非法条目不进归一化样本，避免脏值拉偏 min/max
        val valid = mutableListOf<DyeBatch>()
        var dropped = 0
        for (batch in batches) {
            if (isValid(batch)) {
                valid.add(batch)
            } else {
                dropped++
            }
        }

        // 无合法条目时返回空排序，不除零、不抛异常
        if (valid.isEmpty()) {
            return RankResult(scheme = scheme, ranked = emptyList(), dropped = dropped)
        }

        val minDepth = valid.minOf { it.depth }
        val maxDepth = valid.maxOf { it.depth }
        val minIndigo = valid.minOf { it.indigo }
        val maxIndigo = valid.maxOf { it.indigo }

        val scored = valid.map { batch ->
            val depthNorm = normalize(batch.depth, minDepth, maxDepth)
            // 耗靛越低越好：先归一化再取反，得到省靛效率
            val consNorm = normalize(batch.indigo, minIndigo, maxIndigo)
            val efficiency = 1.0 - consNorm

            val depthPart = scheme.depthWeight * depthNorm
            val consPart = scheme.consWeight * efficiency
            val score = depthPart + consPart

            val shares = decompose(score, depthPart, consPart)
            RankedBatch(
                rank = 0,
                id = batch.id,
                score = score,
                depthShare = shares.first,
                consShare = shares.second,
                valid = true
            )
        }

        // 得分降序；同分得按批次号升序，杜绝两次排序顺序漂移
        val ordered = scored.sortedWith(
            compareByDescending<RankedBatch> { it.score }.thenBy { it.id }
        )

        // TopK 边界兜底：K 小于 1 取 1，超过合法条数取全部
        val k = topK.coerceIn(1, ordered.size)
        val top = ordered.take(k).mapIndexed { index, item ->
            item.copy(rank = index + 1)
        }

        return RankResult(scheme = scheme, ranked = top, dropped = dropped)
    }

    /** 方案重载：默认走均衡方案，少传一个参数 */
    fun rank(batches: List<DyeBatch>, topK: Int): RankResult {
        return rank(batches, WeightScheme.BALANCED, topK)
    }

    /** 合法性判定：脏值先于负值拦，负值再标码；条目恒不抛异常 */
    private fun isValid(batch: DyeBatch): Boolean {
        if (batch.depth.isNaN() || batch.indigo.isNaN()) return false
        if (!batch.depth.isFinite() || !batch.indigo.isFinite()) return false
        if (batch.depth < 0.0 || batch.indigo < 0.0) return false
        return true
    }

    /** 归一化：区间同值时取中位 FLAT_NORM，避免零区间除零 */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max - min <= 0.0) return FLAT_NORM
        return (value - min) / (max - min)
    }

    /** 贡献分解：两条线占比按得分分摊；得分退化为 0 时占比回 0，不除零 */
    private fun decompose(score: Double, depthPart: Double, consPart: Double): Pair<Double, Double> {
        if (score <= 0.0) return Pair(0.0, 0.0)
        return Pair(depthPart / score, consPart / score)
    }

    /** 方案权重反查：返回某方案两条线权重，供台账对照 */
    fun weightsOf(scheme: WeightScheme): Pair<Double, Double> {
        return Pair(scheme.depthWeight, scheme.consWeight)
    }

    /** 归一化反查：区间同值回中位，供外部复核单条目归一化口径 */
    fun normalized(value: Double, min: Double, max: Double): Double {
        return normalize(value, min, max)
    }

    /** 省靛效率反查：耗靛归一化取反，耗靛越低效率越高 */
    fun efficiency(consNorm: Double): Double = 1.0 - consNorm

    /** 单条目打分明细：返回两条线分量与合计，得分不低于下限保护 */
    fun scoreBatch(
        depthNorm: Double,
        consNorm: Double,
        scheme: WeightScheme
    ): BatchScore {
        val eff = efficiency(consNorm)
        val depthPart = scheme.depthWeight * depthNorm
        val consPart = scheme.consWeight * eff
        val score = (depthPart + consPart).coerceAtLeast(SCORE_FLOOR)
        return BatchScore(depthNorm, consNorm, eff, depthPart, consPart, score)
    }

    /** 条目合法性码：0 合法，3 负值，4 脏值，供表单逐字段提示 */
    fun batchCode(batch: DyeBatch): Int {
        if (batch.depth.isNaN() || batch.indigo.isNaN()) return RankCode.DIRTY_FLOAT
        if (!batch.depth.isFinite() || !batch.indigo.isFinite()) return RankCode.DIRTY_FLOAT
        if (batch.depth < 0.0 || batch.indigo < 0.0) return RankCode.NEGATIVE
        return RankCode.VALID
    }

    /** TopK 编号清单：只取批次号，供简表渲染 */
    fun topIds(result: RankResult): List<String> = result.ranked.map { it.id }

    /** 末位条目：排序结果最后一名；空列表回 null 由调用方兜底 */
    fun lastBatch(result: RankResult): RankedBatch? = result.ranked.lastOrNull()

    /** 方案权重和校验：两方案权重和均为 1，切换不改变得分量纲 */
    fun isWeightBalanced(scheme: WeightScheme): Boolean {
        return kotlin.math.abs(scheme.depthWeight + scheme.consWeight - 1.0) < 1e-9
    }

    /** 方案总数：可供切换的方案个数，供界面枚举用 */
    fun schemeCount(): Int = WeightTable.all().size

    /** 耗靛效率直算：给定耗靛值在样本中归一化取反，省靛越高效率越高 */
    fun efficiencyOf(indigo: Double, min: Double, max: Double): Double {
        return efficiency(normalize(indigo, min, max))
    }

    /** 方案说明反查：直取 WeightTable 文案，不在 Host 重复拼描述 */
    fun describeScheme(scheme: WeightScheme): String = WeightTable.description(scheme)

    /** 方案清单反查：供切换控件枚举 */
    fun schemeList(): List<WeightScheme> = WeightTable.all()

    /** 剔除占比：剔除数 ÷ 传入总数；总数 0 回 0 */
    fun droppedRatio(result: RankResult, inputCount: Int): Double {
        if (inputCount <= 0) return 0.0
        return result.dropped.toDouble() / inputCount
    }

    /** 概览组装：从排序结果取榜首与计数，生成卡片头部概览 */
    fun overview(result: RankResult): RankOverview {
        val top = result.ranked.firstOrNull()?.id ?: FALLBACK_TOP_ID
        return RankOverview(
            schemeLabel = result.scheme.label,
            topId = top,
            rankedCount = result.ranked.size,
            dropped = result.dropped
        )
    }

    /** 归一化区间校验：最大不小于最小；退化区间由 normalize 回中位处理 */
    fun rangeValid(min: Double, max: Double): Boolean = max >= min

    /** 传入批次总数反查：供剔除占比分母用，空列表为 0 */
    fun inputCount(batches: List<DyeBatch>): Int = batches.size

    /** 方案权重差反查：深度权重减省靛权重，正值表示方案偏向深染 */
    fun weightGap(scheme: WeightScheme): Double {
        return scheme.depthWeight - scheme.consWeight
    }
}
