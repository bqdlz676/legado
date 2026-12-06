package io.legado.app.core.cardpost.layout

/**
 * 摘录卡片排版 · 画布与字体规格纯数据（纯 JVM，零 Android / ui 依赖）。
 * 为什么归 layout：卡面几何（宽 / 高 / 四边留白）与字体档（字号 / 行距系数）是行数与行高
 * 推演的输入端口；本件只载不可变数值，不做绘制、不读皮肤色板，决策计算归 [CardPostLayout]。
 *
 * 〔单位口径〕格：一字身 = 1 格，与 `compute.ExcerptCardLayout` 同口径，不做 px / dp / sp 换算；
 * 字号仍保留 px 原值，仅用于按基准字号折算行高占格。
 */
object CardPostLayoutConstants {

    /** 基准正文字号（px）：行高折算锚点；与 compute.ExcerptCardLayout.REF_BODY_FONT_SIZE_PX 同值口径。 */
    const val REF_BODY_FONT_SIZE_PX: Float = 18f

    /** CJK 单字占格：横排一字一格；窄体收窄归度量端口，本件按整格估算。 */
    const val CJK_CHAR_CELLS: Float = 1f

    /** 浮点比较容差（格）：边距贴边与比例折算的累计误差约 1e-6，留此容差避免「恰好贴边」被误判溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /** 四边留白相对卡面短边的比例上限：超过则版心无可用位置，走数据不足分支，不猜默认留白兜底。 */
    const val MARGIN_SHORT_SIDE_RATIO: Float = 0.5f
}

/**
 * 卡片画布几何（不可变；单位格）。
 * @param widthCells 卡面总宽（格）；非正数属非法几何。
 * @param heightCells 卡面总高（格）；非正数属非法几何。
 * @param marginCells 四边留白（格）；非负，双边留白不得超过卡面短边。
 */
data class CardPostFrame(
    val widthCells: Float,
    val heightCells: Float,
    val marginCells: Float,
)

/**
 * 卡片字体档（不可变）。
 * @param fontSizePx 正文字号（px）；非正数属非法几何。
 * @param lineSpacingRatio 行距系数（1.0 = 单倍字身高）；非正数属规格非法。
 */
data class CardPostTypography(
    val fontSizePx: Float,
    val lineSpacingRatio: Float,
)

/**
 * 卡片排版输入（不可变纯数据；门面只读它）。
 * @param body 摘录正文；空白折叠后无有效字符走占位分支，不崩。
 * @param frame 画布几何。
 * @param typography 字体档。
 */
data class CardPostSpec(
    val body: String,
    val frame: CardPostFrame,
    val typography: CardPostTypography,
)
