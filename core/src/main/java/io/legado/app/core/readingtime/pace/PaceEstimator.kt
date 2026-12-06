package io.legado.app.core.readingtime.pace

/**
 * 阅读效率估算纯函数内核：按有效样本汇总字数与时长，估算字数 / 分钟；缺字数或零分钟
 * 返 0 不除零，样本不足给 [PaceStatus.Insufficient] 标记而非假值。
 *
 * 为什么是纯对象：不读系统时钟、不持有可变状态；同一份样本两次调用结果完全一致，
 * 离线可重放、测试可固定断言。
 */
object PaceEstimator {

    /** 产出可信速率所需的最少有效样本数；单条样本波动过大，不允许直接成速。 */
    const val MIN_SAMPLES: Int = 2

    /** 一分钟毫秒数；集中定义避免换算处散落魔法数。 */
    const val MS_PER_MINUTE: Long = 60_000L

    /**
     * 由样本列表估算阅读效率。
     *
     * 规则：字数为负或缺字数、时长非正的样本先排除；有效样本不足 [MIN_SAMPLES] 条 →
     * [PaceStatus.Insufficient]，速率 0.0；样本足够但汇总字数为 0 或分钟数为 0 →
     * 速率返 0.0，绝不做除以零的运算。
     *
     * @param samples 效率样本列表；空列表归入样本不足分支
     */
    fun estimate(samples: List<PaceSample>): PaceResult {
        // 无效样本逐条排除：缺字数（负）与零时长（非正）不进汇总，避免污染总字数 / 总时长。
        val valid = samples.filter { it.words >= 0 && it.durationMs > 0 }
        val totalWords = valid.sumOf { it.words }
        val totalMs = valid.sumOf { it.durationMs }

        if (valid.size < MIN_SAMPLES) {
            // 样本不足：返回汇总量供上层参考，但速率置 0、状态标 Insufficient，不给假速度。
            return PaceResult(
                wordsPerMinute = 0.0,
                totalWords = totalWords,
                totalMs = totalMs,
                sampleCount = valid.size,
                status = PaceStatus.Insufficient,
            )
        }

        val minutes = totalMs / MS_PER_MINUTE.toDouble()
        if (minutes <= 0.0 || totalWords <= 0L) {
            // 分钟数为 0 或字数为 0：分子分母任一为空都不做除法，速率兜底 0.0。
            return PaceResult(
                wordsPerMinute = 0.0,
                totalWords = totalWords,
                totalMs = totalMs,
                sampleCount = valid.size,
                status = PaceStatus.Enough,
            )
        }

        val wordsPerMinute = totalWords / minutes
        return PaceResult(
            wordsPerMinute = wordsPerMinute,
            totalWords = totalWords,
            totalMs = totalMs,
            sampleCount = valid.size,
            status = PaceStatus.Enough,
        )
    }
}
