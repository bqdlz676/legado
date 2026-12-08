package io.legado.app.core.host.shelfmeniscus6

/**
 * 跨距与拱起只读状态（滞回带记忆）。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param span 跨距读数，有效区间 [0, 20]
 * @param rise 拱起读数，有效区间 [0, 14]
 * @param broad 宽面滞回标记：span*rise>=180 置真，span*rise<120 回落转假，中间保持
 * @param steep 陡拱滞回标记：5*rise>=3*span 置真，5*rise<2*span 回落转假，中间保持
 */
data class SpanRiseHysteresisModel(
    val span: Int = 0,
    val rise: Int = 0,
    val broad: Boolean = false,
    val steep: Boolean = false,
)
