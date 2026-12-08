package io.legado.app.core.host.dryingrackweight

/**
 * 双权重排序宿主：纯函数打分，不持状态、不读时钟、不打日志。
 * 打分口径：株数与含水率先在本批内做 min-max 归一化，再按方案权重加权求和；
 * 得分越高排越前，同分按批次 id 字典序兜底，保证排序结果确定可复现。
 */
class DryingrackweightHost {

    /** 主入口：对一批批次按指定方案排序并给出 TopK；非法批次先剔出单列，不参与归一化，避免污染值拉偏 min/max。 */
    fun rank(batches: List<WeightBatch>, scheme: WeightScheme, topK: Int): WeightRankState {
        val valid = mutableListOf<WeightBatch>()
        val invalidIds = mutableListOf<String>()
        for (batch in batches) {
            if (isValid(batch)) {
                valid.add(batch)
            } else {
                invalidIds.add(batch.id.ifBlank { "<空批次>" })
            }
        }
        // 无合法批次时回落空态：排名表与 TopK 均为空，不抛异常、不除零。
        if (valid.isEmpty()) {
            return WeightRankState.empty(scheme, batches.size, invalidIds, topK)
        }

        val countMin = valid.minOf { it.plantCount }.toDouble()
        val countMax = valid.maxOf { it.plantCount }.toDouble()
        val moistMin = valid.minOf { it.moisture }
        val moistMax = valid.maxOf { it.moisture }

        val items = valid.map { batch ->
            val countNorm = normalize(batch.plantCount.toDouble(), countMin, countMax)
            val moistNorm = normalize(batch.moisture, moistMin, moistMax)
            val countShare = scheme.countWeight * countNorm
            val moistShare = scheme.moistWeight * moistNorm
            val score = countShare + moistShare
            val ratios = segmentRatios(countShare, moistShare, score)
            WeightRankedItem(
                id = batch.id,
                rank = 0,
                score = score,
                countNorm = countNorm,
                moistNorm = moistNorm,
                countShare = countShare,
                moistShare = moistShare,
                countSegmentRatio = ratios.first,
                moistSegmentRatio = ratios.second,
            )
        }

        // 排序：得分降序，同分按 id 升序；rank 在排序后从 1 开始回填。
        val sorted = items.sortedWith(
            compareByDescending<WeightRankedItem> { it.score }.thenBy { it.id }
        )
        val ranked = sorted.mapIndexed { index, item -> item.copy(rank = index + 1) }
        val k = topK.coerceIn(0, ranked.size)
        val top = ranked.take(k)

        return WeightRankState(
            ok = true,
            schemeCode = scheme.code,
            schemeLabel = scheme.label,
            totalBatches = batches.size,
            validCount = valid.size,
            invalidCount = invalidIds.size,
            invalidIds = invalidIds,
            topK = k,
            ranked = ranked,
            topItems = top,
        )
    }

    /**
     * 合法性判定：id 非空、株数非负、含水率落在 [0,100] 且为有限值。
     * 适用条件：进入归一化之前先过滤，避免污染值把 min/max 拉偏。
     */
    private fun isValid(batch: WeightBatch): Boolean = validate(batch) == null

    /** 逐条校验：返回首个命中的非法问题；合法时回落 null，不抛异常。 */
    fun validate(batch: WeightBatch): WeightIssue? {
        if (batch.id.isBlank()) {
            return WeightIssue(batch.id, WeightErr.ERR_BLANK_ID, "批次 id 为空")
        }
        if (batch.plantCount < 0L) {
            return WeightIssue(batch.id, WeightErr.ERR_NEGATIVE_COUNT, "株数为负")
        }
        if (!batch.moisture.isFinite()) {
            return WeightIssue(batch.id, WeightErr.ERR_NAN_MOISTURE, "含水率为非有限值")
        }
        if (batch.moisture < MOISTURE_LOW || batch.moisture > MOISTURE_HIGH) {
            return WeightIssue(batch.id, WeightErr.ERR_MOISTURE_RANGE, "含水率超出 [0,100]")
        }
        return null
    }

    /** 取方案权重快照：纯数据拆分，统计与展示不直接读枚举字段。 */
    fun weightsOf(scheme: WeightScheme): SchemeWeights =
        SchemeWeights(scheme.countWeight, scheme.moistWeight)

    /** 从已有排名里重新切 TopK：k 越界时按 [0, 排名条数] 截断，不改变原排名。 */
    fun sliceTop(state: WeightRankState, k: Int): List<WeightRankedItem> {
        val safeK = k.coerceIn(0, state.ranked.size)
        return state.ranked.take(safeK)
    }

    /** 动作入口：消费 sealed 动作并回排序状态；上层意图封成动作传入，宿主只回状态、不反向回调。 */
    fun apply(action: WeightAction): WeightRankState = when (action) {
        is WeightAction.Rank -> rank(action.batches, action.scheme, action.topK)
        WeightAction.Reset -> WeightRankState.empty(WeightScheme.BALANCED, 0, emptyList(), 0)
    }

    /** 合法性预检入口：供上层在打分前批量过滤，返回布尔而不是问题对象。 */
    fun isValidBatch(batch: WeightBatch): Boolean = validate(batch) == null

    /** 名次映射：批次 id → 名次；非法批次不在表内，回落时按未上榜处理。 */
    fun rankMap(state: WeightRankState): Map<String, Int> =
        state.ranked.associate { it.id to it.rank }

    /** 得分极差：最高分减最低分，衡量批次间拉开的差距；无合法批次回落 0.0。 */
    fun scoreSpread(state: WeightRankState): Double {
        if (state.ranked.isEmpty()) return 0.0
        return state.ranked.maxOf { it.score } - state.ranked.minOf { it.score }
    }

    /** 方案标签直取：统计与展示统一从这里取中文名，避免各处硬编码方案文案。 */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /** 精选批次 id 列表：按名次顺序返回；榜单渲染只取编号列，不必再遍历分解字段。 */
    fun topIds(state: WeightRankState): List<String> =
        state.topItems.map { it.id }

    /** 是否满编排名：合法批次全部进排名表时为 true；供上层发现是否有被剔出的条目需要回查。 */
    fun isFullRanked(state: WeightRankState): Boolean =
        state.validCount == state.ranked.size

    /** 精选列表是否非空；上层据此决定是否展示榜首区，空态不渲染空榜单卡片。 */
    fun hasTop(state: WeightRankState): Boolean = state.topItems.isNotEmpty()

    /**
     * min-max 归一化：同值批次 max == min 时回落 0.5，避免除零；结果截断到 [0,1]。
     * 理由：所有批次株数（或含水率）相同时，该维度不区分先后，给中位分量最中性。
     */
    private fun normalize(value: Double, min: Double, max: Double): Double {
        if (max == min) return 0.5
        return ((value - min) / (max - min)).coerceIn(0.0, 1.0)
    }

    /** 段内占比：得分非零时按两段贡献拆分；得分全零时均分 0.5/0.5，避免零除。 */
    private fun segmentRatios(countShare: Double, moistShare: Double, score: Double): Pair<Double, Double> {
        if (score <= 0.0) return 0.5 to 0.5
        return (countShare / score) to (moistShare / score)
    }
}
