package io.legado.app.core.readpace.pace

/**
 * 每千字耗时估计纯函数内核：先排脏样本，再按中位节奏带剔离群，样本不足回落默认值。
 *
 * 为什么是纯对象：不读系统时钟、不持有可变状态；同一份样本两次调用结果完全一致，
 * 离线可重放、测试可固定断言。与 `core.readingtime.pace.PaceEstimator` 的职责差异：
 * 既有件只做字 / 分钟汇总，本件额外负责离群剔除留痕与默认节奏兜底。
 */
object PaceThousandEstimator {

    /** 产出可信节奏所需的最少有效样本数；单条样本波动过大，不允许直接成速。 */
    const val MIN_SAMPLES: Int = 2

    /** 默认每千字耗时：5 分钟 / 千字；样本不足时的兜底口径，避免上层除零或展示假速度。 */
    const val DEFAULT_MS_PER_THOUSAND: Long = 300_000L

    /** 离群带下沿倍率：单样本千字耗时低于中位的该倍率视为异常偏快（疑似跳读 / 串段）。 */
    const val LOW_RATIO: Double = 0.25

    /** 离群带上沿倍率：单样本千字耗时高于中位的该倍率视为异常偏慢（疑似挂后台 / 误触）。 */
    const val HIGH_RATIO: Double = 4.0

    /** 剔除原因：字数非正（0 或负数），无法构成每千字口径。 */
    const val REASON_INVALID_WORDS: String = "words-non-positive"

    /** 剔除原因：时长非正（0 或负数），不进时长汇总。 */
    const val REASON_INVALID_DURATION: String = "duration-non-positive"

    /** 剔除原因：单样本节奏落在中位带之外，判离群剔除。 */
    const val REASON_OUTLIER: String = "outlier-removed"

    /** 回落原因：有效样本不足，耗时采用默认值。 */
    const val REASON_DEFAULT_FALLBACK: String = "default-fallback"

    /**
     * 由样本列表估算每千字耗时。
     *
     * 规则：字数 ≤ 0、时长 ≤ 0 的样本先排除并留痕；剩余样本按「毫秒 / 千字」单样本成本
     * 取中位，落在中位 × [LOW_RATIO, HIGH_RATIO] 之外的判离群剔除并留痕；剔除后不足
     * [MIN_SAMPLES] 条 → 回落 [DEFAULT_MS_PER_THOUSAND] 且状态 Insufficient；足够则按
     * 汇总时长 / 汇总字数重算每千字耗时，绝不做除以零运算。
     *
     * @param samples 效率样本列表；空列表归入样本不足分支
     */
    fun estimate(samples: List<PaceThousandSample>): PaceThousandResult {
        val traces = mutableListOf<PaceThousandTrace>()

        // 脏样本逐条排除：缺字数与零时长不进汇总，避免污染中位带与总时长。
        val valid = mutableListOf<PaceThousandSample>()
        for (sample in samples) {
            when {
                sample.words <= 0L -> traces += PaceThousandTrace(
                    reason = REASON_INVALID_WORDS,
                    sampleId = sample.sampleId,
                    detail = "字数 ${sample.words} 非正，排除",
                )

                sample.durationMs <= 0L -> traces += PaceThousandTrace(
                    reason = REASON_INVALID_DURATION,
                    sampleId = sample.sampleId,
                    detail = "时长 ${sample.durationMs}ms 非正，排除",
                )

                else -> valid += sample
            }
        }

        if (valid.size < MIN_SAMPLES) {
            // 样本不足：给汇总量供上层参考，耗时置默认值、状态标 Insufficient，不留假速度。
            traces += PaceThousandTrace(
                reason = REASON_DEFAULT_FALLBACK,
                sampleId = "",
                detail = "有效样本 ${valid.size} 条不足 ${MIN_SAMPLES} 条，回落默认每千字耗时",
            )
            return PaceThousandResult(
                msPerThousandWords = DEFAULT_MS_PER_THOUSAND,
                totalWords = valid.sumOf { it.words },
                totalMs = valid.sumOf { it.durationMs },
                sampleCount = valid.size,
                outlierCount = 0,
                status = PaceThousandStatus.Insufficient,
                traces = traces,
            )
        }

        // 单样本千字成本排序取中位；偶数样本取中间两条均值，避免单条极端值拽偏中位。
        val costs = valid.map { sample ->
            sample.durationMs.toDouble() * 1000.0 / sample.words.toDouble()
        }.sorted()
        val median = medianOf(costs)
        val lower = median * LOW_RATIO
        val upper = median * HIGH_RATIO

        val kept = mutableListOf<PaceThousandSample>()
        var outlierCount = 0
        for (sample in valid) {
            val cost = sample.durationMs.toDouble() * 1000.0 / sample.words.toDouble()
            if (cost < lower || cost > upper) {
                outlierCount += 1
                traces += PaceThousandTrace(
                    reason = REASON_OUTLIER,
                    sampleId = sample.sampleId,
                    detail = "千字成本 ${cost.toLong()}ms 落在中位带 [${lower.toLong()}, ${upper.toLong()}] 之外",
                )
            } else {
                kept += sample
            }
        }

        if (kept.size < MIN_SAMPLES) {
            // 离群剔完样本又不足：仍回落默认值，离群条数与留痕保留，供复盘。
            traces += PaceThousandTrace(
                reason = REASON_DEFAULT_FALLBACK,
                sampleId = "",
                detail = "剔离群后 ${kept.size} 条不足 ${MIN_SAMPLES} 条，回落默认每千字耗时",
            )
            return PaceThousandResult(
                msPerThousandWords = DEFAULT_MS_PER_THOUSAND,
                totalWords = kept.sumOf { it.words },
                totalMs = kept.sumOf { it.durationMs },
                sampleCount = kept.size,
                outlierCount = outlierCount,
                status = PaceThousandStatus.Insufficient,
                traces = traces,
            )
        }

        val totalWords = kept.sumOf { it.words }
        val totalMs = kept.sumOf { it.durationMs }
        // 汇总口径重算：分子分母任一为空都不做除法；正常路径 totalWords / totalMs 均 > 0。
        val msPerThousand = if (totalWords <= 0L || totalMs <= 0L) {
            DEFAULT_MS_PER_THOUSAND
        } else {
            val raw = totalMs.toDouble() * 1000.0 / totalWords.toDouble()
            raw.toLong().coerceAtLeast(0L)
        }

        return PaceThousandResult(
            msPerThousandWords = msPerThousand,
            totalWords = totalWords,
            totalMs = totalMs,
            sampleCount = kept.size,
            outlierCount = outlierCount,
            status = PaceThousandStatus.Enough,
            traces = traces,
        )
    }

    /** 中位值：奇数取正中，偶数取中间两条均值；入参已排序非空。 */
    private fun medianOf(sorted: List<Double>): Double {
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }
}
