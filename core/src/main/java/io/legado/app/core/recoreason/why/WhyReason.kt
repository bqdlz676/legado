package io.legado.app.core.recoreason.why

/**
 * 理由产出支路标记：标识一条理由由哪条填参口径产出。纯标签枚举，不散字符串。
 *
 * 为什么把缺参兜底单列：回放时需要统计「理由靠中性兜底词撑起来」的占比，
 * 混在正常模板理由里无法拆分，也不能把兜底理由当成实算依据展示。
 */
enum class WhyMark {

    /** 模板槽位全部命中参数表，文案为实填结果。 */
    TEMPLATE_FILLED,

    /** 至少一个槽位未命中，已用中性兜底词填充；缺失键记入 [WhyReason.missingSlots]。 */
    SLOT_FALLBACK,

    /** 无可用模板 / 参数时由上层回退到通用兜底句；本包模板填参件不产出此标记。 */
    GENERIC_FALLBACK,
}

/**
 * 单条渲染后的推荐理由。纯 JVM 只读数据。
 *
 * @param id 理由唯一标识；由候选 id + 模板 id 派生，非空白，回执回源键。
 * @param text 渲染后文案；恒非空白，兜底支路也不留残句。
 * @param factorKey 来源因子键；通用兜底支路为占位键 `__generic__`。
 * @param mark 产出支路，见 [WhyMark]
 * @param missingSlots 本次填参缺失、走兜底的槽位键；无缺失为空表。
 */
data class WhyReason(
    val id: String,
    val text: String,
    val factorKey: String,
    val mark: WhyMark,
    val missingSlots: List<String>,
) {
    init {
        // 回执构造期再核一遍非空白，防止上层传残句污染理由队列。
        require(id.isNotBlank()) { "WhyReason.id 禁空白" }
        require(text.isNotBlank()) { "WhyReason.text 禁空白" }
        require(factorKey.isNotBlank()) { "WhyReason.factorKey 禁空白" }
    }
}
