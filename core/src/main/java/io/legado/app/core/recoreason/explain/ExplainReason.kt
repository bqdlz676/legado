package io.legado.app.core.recoreason.explain

/**
 * 候选自携带的理由条目；本包自留 DTO，不跨包引用 why / weight 件。
 *
 * 为什么不直接复用 other 包的理由类型：三包概念同级、各自演进，跨包引用会把
 * 句式模板、归因权重的口径变动耦合到挑拣件；挑拣只需要因子键、文案、分量三列。
 *
 * @param factorKey 因子键；同分候选排序按因子序的依据，非空白。
 * @param text 理由文案；非空白，兜底支路也由挑拣件保证不残句。
 * @param weight 理由分量；越大越靠前，本包不做归一化。
 */
data class ExplainReason(
    val factorKey: String,
    val text: String,
    val weight: Double,
) {
    init {
        require(factorKey.isNotBlank()) { "ExplainReason.factorKey 禁空白: [$factorKey]" }
        require(text.isNotBlank()) { "ExplainReason.text 禁空白" }
    }
}
