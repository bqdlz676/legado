package io.legado.app.core.host.anvilblockweight

/**
 * 工位双权重排序器（纯 JVM：不读时钟、不做 IO、不持线程）。
 *
 * 口径：
 * 1. 条目逐条校验，坏参与重复标识分码记非法，不进正式名次；
 * 2. 熔量、锤次分别按批次最大值归一化，再乘方案权重得到两侧贡献段；
 * 3. 总分降序，同分按工位标识升序兜底，保证并列时结果确定可重放；
 * 4. TopK 钳在 [0, 合法条数] 内，非法条目只留在全量回执里。
 */
class AnvilblockweightHost {

    /** 最近一次排序回执；初始为空批次快照，字段永不为 null。 */
    private var lastResult: WeightRankResult = emptyResult()

    /** 当前快照只读出口；只暴露不可变回执，外部拿不到引用去改写内部 lastResult。 */
    val state: WeightRankResult
        get() = lastResult

    /**
     * 主入口：批量工位打分排序。
     * 同参重复调用结果一致：归一化、排序、取顶全部为纯函数，幂等可重放。
     */
    fun rank(
        inputs: List<StationInput>,
        k: Int,
        scheme: WeightScheme = WeightScheme.BALANCED
    ): WeightRankResult {
        if (inputs.isEmpty()) {
            val empty = emptyResult(scheme)
            lastResult = empty
            return empty
        }
        val seen = mutableSetOf<String>()
        val valid = mutableListOf<Scored>()
        val invalid = mutableListOf<StationScore>()
        for (entry in inputs) {
            val code = validate(entry, seen)
            if (code == WeightErrorCode.OK) {
                seen.add(entry.stationId)
                valid.add(Scored(entry, 0.0, 0.0, 0.0))
            } else {
                invalid.add(StationScore(entry.stationId, 0.0, 0.0, 0.0, 0, code))
            }
        }
        val maxMelt = valid.maxOfOrNull { it.input.meltKg } ?: 0.0
        val maxHammer = valid.maxOfOrNull { it.input.hammerCount } ?: 0
        val scored = valid.map { scored ->
            val meltNorm = normalize(scored.input.meltKg, maxMelt)
            val hammerNorm = normalize(scored.input.hammerCount.toDouble(), maxHammer.toDouble())
            val meltSegment = scheme.meltWeight * meltNorm
            val hammerSegment = scheme.hammerWeight * hammerNorm
            scored.copy(
                meltSegment = meltSegment,
                hammerSegment = hammerSegment,
                totalScore = meltSegment + hammerSegment
            )
        }
        val ordered = scored.sortedWith(
            compareByDescending<Scored> { it.totalScore }.thenBy { it.input.stationId }
        )
        val ranked = ordered.mapIndexed { index, item ->
            StationScore(
                stationId = item.input.stationId,
                totalScore = item.totalScore,
                meltSegment = item.meltSegment,
                hammerSegment = item.hammerSegment,
                rank = index + 1,
                errorCode = WeightErrorCode.OK
            )
        }
        val limit = k.coerceIn(0, ranked.size)
        val top = ranked.take(limit)
        val result = WeightRankResult(
            topK = top,
            all = ranked + invalid,
            scheme = scheme,
            requestedK = k,
            validCount = ranked.size,
            invalidCount = invalid.size,
            errorCode = WeightErrorCode.OK,
            message = if (ranked.isEmpty()) "批次条目均非法" else "排序完成"
        )
        lastResult = result
        return result
    }

    /**
     * 条目校验：标识、熔量、锤次、重复依次过闸。
     * 为什么先判空白标识：标识是空时后续去重无意义，先拦下来避免空 id 互相判重。
     */
    private fun validate(entry: StationInput, seen: Set<String>): WeightErrorCode {
        if (entry.stationId.trim().isEmpty()) return WeightErrorCode.BLANK_ID
        if (!entry.meltKg.isFinite()) return WeightErrorCode.MELT_NAN
        if (entry.meltKg < 0.0) return WeightErrorCode.MELT_NEGATIVE
        if (entry.hammerCount < 0) return WeightErrorCode.HAMMER_NEGATIVE
        if (seen.contains(entry.stationId)) return WeightErrorCode.DUPLICATE_ID
        return WeightErrorCode.OK
    }

    /**
     * 归一化：条目值 / 批次最大值。
     * 为什么最大值为零时回退 0：整批同值时分母为零，此时没有相对高低可言，份额统一记 0 不做除零。
     */
    private fun normalize(value: Double, max: Double): Double {
        if (max <= 0.0) return 0.0
        return value / max
    }

    /** 内部记分载体：排序过程中暂存输入与三段得分，出回执时拆成 [StationScore]。 */
    private data class Scored(
        val input: StationInput,
        val totalScore: Double,
        val meltSegment: Double,
        val hammerSegment: Double
    )

    /**
     * 判定单条得分的主导侧：两侧差值在 1e-9 内视为持平。
     * 为什么留容差：归一化浮点有尾数误差，严格相等会把近似持平误判成一侧主导。
     */
    fun dominantSide(score: StationScore): DominantSide {
        val diff = score.meltSegment - score.hammerSegment
        return when {
            diff > 1e-9 -> DominantSide.MELT
            diff < -1e-9 -> DominantSide.HAMMER
            else -> DominantSide.BALANCED_TIE
        }
    }

    /**
     * 批次得分区间：只统计合法条目；无合法条目时三段都回退 0.0。
     * 分差 = 最高分 − 最低分，用于判断工位产能分化程度。
     */
    fun scoreRange(result: WeightRankResult): ScoreRange {
        val valid = result.all.filter { it.errorCode == WeightErrorCode.OK }
        if (valid.isEmpty()) return ScoreRange(0.0, 0.0, 0.0)
        val top = valid.maxOf { it.totalScore }
        val bottom = valid.minOf { it.totalScore }
        return ScoreRange(topScore = top, bottomScore = bottom, spread = top - bottom)
    }

    /**
     * 头名工位：取 TopK 首条；批次为空时返回零分占位条目，不返回 null。
     * 为什么占位而不是可空：上层取头名展示不必再判空，占位条目标识为空、名次为 0。
     */
    fun leadingStation(result: WeightRankResult): StationScore = result.topK.firstOrNull()
        ?: StationScore("", 0.0, 0.0, 0.0, 0, WeightErrorCode.EMPTY_BATCH)

    /** 空批次快照：列表为空、计数为零，错误码标 EMPTY_BATCH。 */
    private fun emptyResult(scheme: WeightScheme = WeightScheme.BALANCED): WeightRankResult = WeightRankResult(
        topK = emptyList(),
        all = emptyList(),
        scheme = scheme,
        requestedK = 0,
        validCount = 0,
        invalidCount = 0,
        errorCode = WeightErrorCode.EMPTY_BATCH,
        message = "批次为空"
    )
}
