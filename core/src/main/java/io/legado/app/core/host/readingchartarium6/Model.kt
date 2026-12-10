package io.legado.app.core.host.readingchartarium6

/**
 * 纸页与边距只读状态（滞回带记忆）。
 *
 * 为什么全 val：Model 不可变，状态迁移一律产出新实例，外部拿不到可变内部。
 *
 * @param sheets 纸页读数，有效区间 [0, 40]
 * @param margin 边距读数，有效区间 [0, 14]
 * @param packed 紧凑滞回标记：sheets>=30 置真，sheets<24 回落转假，中间保持
 * @param dense 稠密滞回标记：sheets*margin>=320 置真，sheets*margin<260 回落转假，中间保持
 */
data class SheetMarginHysteresisModel(
    val sheets: Int = 0,
    val margin: Int = 0,
    val packed: Boolean = false,
    val dense: Boolean = false,
)
