package io.legado.app.core.scrollletter.seal

/**
 * 落款印章 · 避让规格纯数据（纯 JVM，零 Android / ui 依赖）。
 * 为什么归 seal：印章边长、落款字数、版心宽与行高是避让宽度与重叠下移推演的输入端口；
 * 本件只载不可变数值，不做绘制、不读皮肤色板，决策计算归 [SealPlanner]。
 */
object SealConstants {

    /** 浮点比较容差（格）：贴边与避让宽度的累计误差约 1e-6，留此容差避免贴边被误判重叠。 */
    const val EPSILON: Float = 1e-6f

    /** 单字预留格宽：落款一字占一格，与 cardpost 行宽同口径，不做 px / dp 换算。 */
    const val CELLS_PER_CHAR: Float = 1f

    /** 印面与落款文字之间的呼吸留白（格）：双边各留一份，避免文字贴印边。 */
    const val PADDING_CELLS: Float = 0.5f
}

/**
 * 单枚印章输入（不可变）。
 * @param label 落款文字；空白折叠后该印仍按印面边长占槽，不参与字数避让。
 * @param stampSizeCells 印章边长（格）；非正数属非法几何。
 */
data class SealStampInput(
    val label: String,
    val stampSizeCells: Float,
)

/**
 * 印章排布输入规格（不可变纯数据；门面只读它）。
 * @param pageWidthCells 落款区总宽（格）；非正数属非法几何。
 * @param rowHeightCells 单行高（格）；非正数属非法几何。
 * @param topAnchorY 首行 y 锚点（格）；只允许非负。
 * @param stamps 待排布印章序列；空列表走占位分支，不崩。
 */
data class SealPlannerSpec(
    val pageWidthCells: Float,
    val rowHeightCells: Float,
    val topAnchorY: Float,
    val stamps: List<SealStampInput>,
)
