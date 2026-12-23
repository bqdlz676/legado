package io.legado.app.core.covershelf.gridfit

/**
 * 封面排布 · 网格拟合常量档（纯 JVM，零 Android / ui / 时间依赖）。
 * 为什么集中在本件：列数区间、最小格宽、槽距下限都是可调口径，集中一处便于单测反例
 * 回源；本件只载不可变数值，不做计算、不读配置表。
 */
object GridFitConstants {

    /** 候选列数下限：低于此值单列长条不成书架格；输入快照另有 minColumns 闸，本值兜底下限。 */
    const val MIN_COLUMNS: Int = 2

    /** 候选列数上限：超出后单格过窄看不清封面，列数求解不得越过此顶。 */
    const val MAX_COLUMNS: Int = 6

    /** 单格最小宽（格）：列宽摊平后任一列宽低于此值，该列数判不可行；保证封面有可辨识宽度。 */
    const val MIN_ITEM_WIDTH: Int = 72

    /** 槽距下限（格）：列间槽距不得为负或贴死；输入 gutter 低于此值走非法闸，不静默收窄。 */
    const val MIN_GUTTER: Int = 8

    /** 偏好列数：可行列数并列时向此值靠拢；书架默认观感列，纯打分兜底口径，不强制命中。 */
    const val PREFERRED_COLUMNS: Int = 3
}
