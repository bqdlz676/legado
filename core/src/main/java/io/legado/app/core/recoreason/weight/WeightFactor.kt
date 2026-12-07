package io.legado.app.core.recoreason.weight

/**
 * 单因子贡献：因子键 + 贡献分 + 可读标签。纯 JVM 不可变。
 *
 * 为什么允许负贡献：推荐排序里「题材冷门 / 作者重复 / 已读过多」是反向信号，
 * 负贡献必须显式入账，不能压成 0 抹平；负贡献由归因件转成抑制理由交上层展示。
 *
 * @param factorKey 因子唯一键；非空白，归因与回源定位键。
 * @param contribution 贡献分；可负，量纲与总分一致，本件不做区间钳制。
 * @param label 因子可读名；可空白，空白时归因 / 抑制件用 factorKey 兜底。
 */
data class WeightFactor(
    val factorKey: String,
    val contribution: Double,
    val label: String,
) {
    init {
        // 空白键无法在归因回执与抑制理由中回源，构造期拒绝。
        require(factorKey.isNotBlank()) { "WeightFactor.factorKey 禁空白: [$factorKey]" }
    }

    /** 是否为抑制因子：贡献严格为负；0 属中性无贡献，不进抑制理由。 */
    fun isSuppression(): Boolean = contribution < 0.0

    /** 标签可读名；空白兜底为因子键，保证回执文案恒非空白。 */
    fun displayLabel(): String = label.trim().ifEmpty { factorKey }
}
