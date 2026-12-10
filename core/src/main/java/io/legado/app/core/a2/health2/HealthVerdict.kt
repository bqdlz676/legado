package io.legado.app.core.a2.health2

/** 健康分级：正常 / 提示 / 降级 / 严重；逐级加重。 */
enum class HealthLevel {
    HEALTHY,
    NOTICE,
    DEGRADED,
    CRITICAL,
}

/**
 * 单次健康裁决回执。
 *
 * @param level 分级结论
 * @param reasons 触发分级的原因列表，逐条留痕供上层展示
 * @param suggestion 对应分级的处置建议文案
 * @param tag 三态标记，供上层统计消费
 */
data class HealthVerdict(
    val level: HealthLevel,
    val reasons: List<String>,
    val suggestion: String,
    val tag: EntryTag,
) {

    /**
     * 健康分级裁决：综合内存占比、卡顿窗口与慢帧条数给出分级与建议。
     *
     * 为什么分级阈值收在本件而不是调用方：内存压力与卡顿的组合口径需要统一，
     * 散在各调用方会出现同一工况不同分级；阈值作为常量内联，便于后续调参对账。
     */
    companion object {

        /** 内存占比达到该值判严重。 */
        private const val CRITICAL_MEMORY = 0.9

        /** 内存占比达到该值判降级。 */
        private const val DEGRADED_MEMORY = 0.75

        /** 内存占比达到该值判提示。 */
        private const val NOTICE_MEMORY = 0.5

        /** 卡顿判严重所需慢帧条数。 */
        private const val STUCK_SLOW_FRAMES = 3

        /**
         * 综合裁决。
         *
         * @param memoryRatio 已钳制到 0..1 的内存占比
         * @param stuck 是否存在卡顿窗口
         * @param slowFrames 慢帧条数
         * @param memoryValid 内存样本是否合法；false 时内存视角按非法收口
         */
        fun judge(
            memoryRatio: Double,
            stuck: Boolean,
            slowFrames: Int,
            memoryValid: Boolean,
        ): HealthVerdict {
            val reasons = mutableListOf<String>()
            val ratio = HealthCheck.clampRatio(memoryRatio)
            val tag = when {
                !memoryValid -> EntryTag.INVALID
                ratio != memoryRatio -> EntryTag.CLAMPED
                else -> EntryTag.ASSUMED
            }

            if (memoryValid && ratio >= CRITICAL_MEMORY) reasons += "内存占比 ${format(ratio)} 达严重线"
            if (stuck) reasons += "存在连续慢帧卡顿窗口"
            if (memoryValid && ratio >= DEGRADED_MEMORY && ratio < CRITICAL_MEMORY) {
                reasons += "内存占比 ${format(ratio)} 达降级线"
            }
            if (slowFrames > 0) reasons += "慢帧 $slowFrames 条"

            val level = when {
                !memoryValid -> HealthLevel.NOTICE
                ratio >= CRITICAL_MEMORY || (stuck && slowFrames >= STUCK_SLOW_FRAMES) -> HealthLevel.CRITICAL
                stuck || ratio >= DEGRADED_MEMORY -> HealthLevel.DEGRADED
                slowFrames > 0 || ratio >= NOTICE_MEMORY -> HealthLevel.NOTICE
                else -> HealthLevel.HEALTHY
            }
            return HealthVerdict(level, reasons, suggestionFor(level), tag)
        }

        /** 分级对应处置建议；严重档提示减负与回收，降级档提示关重特效。 */
        private fun suggestionFor(level: HealthLevel): String = when (level) {
            HealthLevel.HEALTHY -> "工况正常，保持当前负载"
            HealthLevel.NOTICE -> "关注慢帧与内存曲线，暂不调整"
            HealthLevel.DEGRADED -> "建议关闭重特效、降低动画复杂度"
            HealthLevel.CRITICAL -> "建议减负、回收缓存并检查内存泄漏"
        }

        private fun format(ratio: Double): String = "${(ratio * 100).toInt()}%"
    }
}
