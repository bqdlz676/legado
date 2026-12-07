package io.legado.app.core.recoreason.weight

/**
 * 单条抑制理由回执。纯 JVM 只读数据。
 *
 * @param factorKey 抑制因子键；非空白，回源定位键。
 * @param text 抑制文案；恒非空白，标签缺失时用因子键兜底。
 * @param magnitude 抑制分量 = 负贡献的绝对值；≥0，供上层按分量排序展示。
 */
data class SuppressionReason(
    val factorKey: String,
    val text: String,
    val magnitude: Double,
) {
    init {
        require(factorKey.isNotBlank()) { "SuppressionReason.factorKey 禁空白" }
        require(text.isNotBlank()) { "SuppressionReason.text 禁空白" }
        require(magnitude >= 0.0) { "SuppressionReason.magnitude 须 ≥0: $magnitude" }
    }
}

/**
 * 负贡献转抑制理由件：把反向因子翻译成可读文案。纯函数，不持状态。
 *
 * 〔口径〕
 * 1. 抑制分量取负贡献绝对值；贡献为 0 / 正时不构成抑制，分量兜底为 0.0；
 * 2. 文案模板固定为「{label} 拉低了推荐倾向」，label 空白回退因子键；
 * 3. 纯函数：同一因子两次翻译逐字段一致；不联网、不读时钟。
 */
object WeightSuppression {

    /** 文案后缀：与因子标签拼合成完整抑制句，保持全包句式一致。 */
    private const val TEXT_SUFFIX: String = "拉低了推荐倾向"

    /**
     * 把一个因子转成抑制理由。
     *
     * @param factor 因子贡献记录；仅负贡献产出有效抑制分量
     * @return 抑制理由回执；非负贡献分量为 0.0，文案仍按标签生成备查
     */
    fun suppress(factor: WeightFactor): SuppressionReason {
        val magnitude = (-factor.contribution).coerceAtLeast(0.0)
        val text = "${factor.displayLabel()} $TEXT_SUFFIX"
        return SuppressionReason(
            factorKey = factor.factorKey,
            text = text,
            magnitude = magnitude,
        )
    }
}
