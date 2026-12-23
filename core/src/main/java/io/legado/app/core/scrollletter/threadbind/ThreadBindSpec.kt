package io.legado.app.core.scrollletter.threadbind

/**
 * 装订线分栏 · 规格纯数据（纯 JVM，零 Android / ui 依赖）。
 * 为什么归 threadbind：页宽、装订边距、栏距、栏数与页别是均分栏宽与奇偶镜像推演的
 * 输入端口；本件只载不可变数值，不做绘制，决策计算归 [ThreadBindPlanner]。
 */
object ThreadBindConstants {

    /** 浮点比较容差（格）：均分栏宽与镜像边距的累计误差约 1e-6，留此容差避免贴边误判。 */
    const val EPSILON: Float = 1e-6f
}

/** 页别：奇数页 / 偶数页；装订侧边距随页别镜像翻边。 */
enum class FolioSide {
    /** 奇数页：装订侧在左。 */
    ODD,

    /** 偶数页：翻页后装订侧在右。 */
    EVEN,
}

/**
 * 装订分栏输入规格（不可变纯数据；门面只读它）。
 * @param pageWidthCells 页宽（格）；非正数属非法几何。
 * @param sideMarginCells 装订侧边距（格）；非负，只压在装订侧，外侧边距由版面层另定。
 * @param gutterCells 栏间距（格）；非负。
 * @param columnCount 分栏数；小于 1 属非法规格。
 * @param side 页别，决定装订侧镜像方向。
 */
data class ThreadBindSpec(
    val pageWidthCells: Float,
    val sideMarginCells: Float,
    val gutterCells: Float,
    val columnCount: Int,
    val side: FolioSide,
)
