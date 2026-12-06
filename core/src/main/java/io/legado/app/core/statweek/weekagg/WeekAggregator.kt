package io.legado.app.core.statweek.weekagg

/**
 * 周统计聚合纯函数内核：在日级样本上算日均、中位、峰值；缺日不计入分母，零样本不除零。
 *
 * 为什么是纯对象：不读系统时钟、不持有全局状态；预期天数由入参给定，同一份输入两次调用
 * 结果完全一致，离线可重放、测试可固定断言。
 */
object WeekAggregator {

    /** 预期天数下界：至少 1 天，避免分母被钳成 0。 */
    const val MIN_EXPECTED_DAYS: Int = 1

    /** 预期天数上界：一个自然月最多 31 天，周报 / 月报共用此口径。 */
    const val MAX_EXPECTED_DAYS: Int = 31

    /** 剔除原因：样本值为负，先剔除，不计入分母与峰值。 */
    const val REASON_NEGATIVE_EXCLUDED: String = "负值剔除不计分母"

    /** 钳制原因：预期天数越界，已收到合法区间。 */
    const val REASON_DAYS_CLAMPED: String = "预期天数越界已钳制"

    /**
     * 聚合结果封闭集合。
     *
     * 为什么用 sealed 而不是抛异常 / 返回 null：空样本、聚合成功各自是显式分支；
     * 调用侧 `when` 穷尽检查后才允许渲染，杜绝空白态与静默降级。
     */
    sealed interface AggOutcome {

        /** 空样本态：输入列表为空，不产出聚合结果。 */
        data object NoSamples : AggOutcome

        /** 聚合成功态：聚合结果 + 剔除留痕。 */
        data class Aggregated(
            val aggregate: WeekAggregate,
            val traces: List<AggTrace>,
        ) : AggOutcome
    }

    /**
     * 聚合一批日级样本。
     *
     * 规则：负值样本剔除并留痕，不进分母；零值日是有效样本，计入分母与零值计数；
     * 缺日数 = 预期天数 − 有效天数（下限 0）；有效天数为 0 时均值 / 中位 / 峰值一律回 0，
     * 不做除法。
     *
     * @param samples 日级样本；空列表返回 [AggOutcome.NoSamples]
     * @param expectedDays 口径上预期的天数（周报默认 7）；越界钳到 1–31 并留痕
     */
    fun aggregate(samples: List<DayStat>, expectedDays: Int = 7): AggOutcome {
        val traces = mutableListOf<AggTrace>()

        // 预期天数先钳制：越界值会让缺日数失真，先收进合法区间再算分母。
        val expected = expectedDays.coerceIn(MIN_EXPECTED_DAYS, MAX_EXPECTED_DAYS)
        if (expected != expectedDays) {
            traces += AggTrace("", expectedDays.toLong(), REASON_DAYS_CLAMPED)
        }

        if (samples.isEmpty()) {
            return AggOutcome.NoSamples
        }

        val valid = mutableListOf<DayStat>()
        var negativeSkipped = 0
        for (sample in samples) {
            if (sample.valueMs < 0) {
                // 负值剔除：不进分母、不进峰值，原值进留痕，避免异常值拉低均值。
                traces += AggTrace(sample.dayKey, sample.valueMs, REASON_NEGATIVE_EXCLUDED)
                negativeSkipped += 1
            } else {
                valid += sample
            }
        }

        if (valid.isEmpty()) {
            // 样本非空但全部被判负：回零值聚合 + 留痕，显式区分「没记录」与「记录全废」。
            val empty = WeekAggregate(
                validDays = 0,
                missingDays = expected,
                totalMs = 0L,
                avgMs = 0.0,
                medianMs = 0.0,
                peakMs = 0L,
                peakDayKey = null,
                zeroValueDays = 0,
                negativeSkipped = negativeSkipped,
            )
            return AggOutcome.Aggregated(empty, traces)
        }

        val validDays = valid.size
        val totalMs = valid.sumOf { it.valueMs }
        // 分母已在上面判过非空，此处除法安全；缺日只报数，不分摊进均值。
        val avgMs = totalMs.toDouble() / validDays
        val sorted = valid.map { it.valueMs }.sorted()
        val medianMs = medianOf(sorted)
        // 峰值并列时保留输入顺序最先出现的一天：reduce 只在严格更大时替换。
        val peak = valid.reduce { a, b -> if (b.valueMs > a.valueMs) b else a }
        val zeroValueDays = valid.count { it.valueMs == 0L }
        val missingDays = (expected - validDays).coerceAtLeast(0)

        val aggregate = WeekAggregate(
            validDays = validDays,
            missingDays = missingDays,
            totalMs = totalMs,
            avgMs = avgMs,
            medianMs = medianMs,
            peakMs = peak.valueMs,
            peakDayKey = peak.dayKey,
            zeroValueDays = zeroValueDays,
            negativeSkipped = negativeSkipped,
        )
        return AggOutcome.Aggregated(aggregate, traces)
    }

    /** 有序样本中位数；偶数取两中值算术平均；空序列回 0.0 兜底不除零。 */
    private fun medianOf(sorted: List<Long>): Double {
        val n = sorted.size
        if (n == 0) return 0.0
        val mid = n / 2
        return if (n % 2 == 1) {
            sorted[mid].toDouble()
        } else {
            (sorted[mid - 1].toDouble() + sorted[mid].toDouble()) / 2.0
        }
    }
}
