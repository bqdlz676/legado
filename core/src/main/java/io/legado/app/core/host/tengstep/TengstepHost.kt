package io.legado.app.core.host.tengstep

/**
 * 落阶结果：合法时携带墨阶，非法时 tier 为空并给出错误码。
 * 为什么 tier 可空：非法浓度不允许归入任何一阶，下游按错误码走空态兜底。
 */
data class StepResult(
    val issue: StepIssue,
    val tier: InkTier?
)

/**
 * 切阶状态机：校验 → 边界落阶 → 结果封装。
 * 等值归属写死：边界值归上一阶（更浓），即 0.8 归焦、0.6 归浓、0.4 归重、0.2 归淡。
 * 为什么这样定：书法品墨以“见黑”为准，临界浓度视觉上偏向更浓的一阶，归上一阶避免边界样本被低估。
 */
class TengstepHost {

    /**
     * 单个浓度落阶。
     * 非法浓度返回错误码与空 tier，不抛异常；合法浓度按写死的边界归入五阶之一。
     */
    fun assign(sample: ConcentrationSample): StepResult {
        val issue = StepValidator.validate(sample)
        if (issue != StepIssue.OK) {
            return StepResult(issue, null)
        }
        return StepResult(StepIssue.OK, assignTier(sample.value))
    }

    /** 批量落阶：保留原始顺序，供 Stats 层按阶计数。 */
    fun assignAll(samples: List<ConcentrationSample>): List<StepResult> {
        return samples.map { assign(it) }
    }

    /**
     * 两阶之间的阶距：非法输入按 0 处理，保证调用方拿到确定整数而不是空值。
     * 适用条件：渲染层估算相邻两帧墨色过渡跨度时使用，不参与落阶判定。
     */
    fun tierGap(first: StepResult, second: StepResult): Int {
        val a = first.tier ?: return 0
        val b = second.tier ?: return 0
        return a.distanceTo(b)
    }

    /** 浓度是否贴边界：直连 Model 层容差判断，Host 不另设阈值，避免两处口径漂移。 */
    fun isOnBoundary(sample: ConcentrationSample): Boolean {
        return StepValidator.validate(sample) == StepIssue.OK && StepValidator.isOnBoundary(sample.value)
    }

    /**
     * 边界判定（纯函数）。
     * 链条从浓到淡依次比较，命中即返回，保证每个浓度只落一阶、不重复归属。
     */
    private fun assignTier(value: Double): InkTier {
        if (value >= InkTier.JIAO.lowerBound) return InkTier.JIAO
        if (value >= InkTier.NONG.lowerBound) return InkTier.NONG
        if (value >= InkTier.ZHONG.lowerBound) return InkTier.ZHONG
        if (value >= InkTier.DAN.lowerBound) return InkTier.DAN
        return InkTier.QING
    }
}
