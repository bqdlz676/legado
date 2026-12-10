package io.legado.app.core.quote

/**
 * 引文分享卡片「画布尺寸 → 行级裁切」状态机的模型、事件与封闭状态族（纯 JVM 内核）。
 *
 * 为什么存在：既有 [QuoteCardLayout] 负责把一段摘录文本按字数折行、判分页；本件面向另一段
 * 口径——上层已经给出折行后的成品行数（正文行 / 出处行 / 二维码占位），本件只判断给定画布
 * 与内边距下正文能否整体落版：能落版出 [QuoteCardLayoutState.LaidOut]，超出可用高按行裁切
 * 出 [QuoteCardLayoutState.Cropped]，畸形输入出 [QuoteCardLayoutState.Rejected]。出处行与
 * 二维码占位恒保留，裁切只动正文，禁静默丢出处。
 *
 * 本件不持有平台类型、不读时钟与全局状态，core 零 `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` import；决策数据不可变，同输入两次推进状态机逐字段一致。画图、
 * Bitmap、Canvas 绘制归后置皮肤 / 渲染层，不在本件。
 *
 * 〔单位口径〕宽 / 高 / 内边距 / 行高与调用方同单位（通常 px 折算后的整数单位）；行数一律为
 * 折行后的成品行数，负值由 [QuoteCardLayoutState.Rejected] 显式接住，禁 `null` 兜底。
 */

/**
 * 画布模型：宽、高与单边内边距（上下左右同口径）；版心宽 = 宽 − 2 × 内边距，版心高同理。
 *
 * @property width 画布宽（非正由拒绝分支接住）
 * @property height 画布高（非正由拒绝分支接住）
 * @property padding 单边内边距；双边之和不得超过画布任一维的一半，否则版心非正
 */
data class QuoteCardCanvas(
    val width: Int,
    val height: Int,
    val padding: Int,
)

/**
 * 内容模型：引文正文行数、出处行数与二维码占位标志；行数为折行后的成品行数。
 *
 * @property bodyLines 引文正文折行行数；负值落拒绝分支
 * @property sourceLines 出处（书名 · 作者等）行数；负值落拒绝分支；恒保留不被裁切
 * @property hasQr 是否含二维码占位；为 `true` 时预留一块固定高度，恒保留不被裁切
 */
data class QuoteCardContent(
    val bodyLines: Int,
    val sourceLines: Int,
    val hasQr: Boolean,
)

/**
 * 拒绝原因码：封闭枚举，区分画布非正 / 内边距超半 / 行数负值 / 行高非正，禁裸字符串兜底、
 * 禁把几何非法与行数非法混进同一分支。
 */
enum class CardLayoutRejectReason {

    /** 画布宽 ≤ 0。 */
    CANVAS_WIDTH_NON_POSITIVE,

    /** 画布高 ≤ 0。 */
    CANVAS_HEIGHT_NON_POSITIVE,

    /** 内边距为负，或双边内边距之和 ≥ 画布宽 / 高任一维（版心非正）。 */
    PADDING_EXCEEDS_HALF,

    /** 正文行数为负。 */
    BODY_LINES_NEGATIVE,

    /** 出处行数为负。 */
    SOURCE_LINES_NEGATIVE,

    /** 行高 ≤ 0；每行字数与行容量折算的除数非法。 */
    LINE_HEIGHT_NON_POSITIVE,
}

/**
 * 布局 / 裁切封闭结果族：已布局 / 已裁切 / 拒绝三态互斥；每个分支携带载荷或非空原因，
 * 禁 `null` 字段、禁抛异常、禁静默降级、禁空白态。
 */
sealed interface QuoteCardLayoutState {

    /**
     * 已布局：版心可容纳全部正文。
     *
     * @property bodyAvailableHeight 扣出处行与二维码占位后的正文可用高（版心高 − 预留高）
     * @property charsPerLine 按行高与可用宽折算的每行最大字数（一字身宽按一个行高计）
     */
    data class LaidOut(
        val bodyAvailableHeight: Int,
        val charsPerLine: Int,
    ) : QuoteCardLayoutState

    /**
     * 已裁切：正文超出正文可用高，按行保留前 [retainedBodyLines] 行；出处行与二维码占位
     * 恒保留，不在裁切除列。
     *
     * @property originalBodyLines 裁切前正文原始行数
     * @property retainedBodyLines 保留下来的正文行数（按行高折算的容量，≥ 0）
     * @property charsPerLine 每行最大字数，口径同 [LaidOut.charsPerLine]
     */
    data class Cropped(
        val originalBodyLines: Int,
        val retainedBodyLines: Int,
        val charsPerLine: Int,
    ) : QuoteCardLayoutState

    /**
     * 拒绝：输入畸形，整段不裁、不降级出半成品；[reason] 为封闭原因码，[detail] 为人话
     * 留痕，待补齐后可重试。
     */
    data class Rejected(
        val reason: CardLayoutRejectReason,
        val detail: String,
    ) : QuoteCardLayoutState
}

/**
 * 规划请求事件：一次布局 / 裁切判定的不可变输入；事件本身不携带可变状态，保证同请求两次
 * 推进结果确定、不依赖任何集合遍历序。
 *
 * @property canvas 画布模型（宽 / 高 / 内边距）
 * @property content 内容模型（正文行数 / 出处行数 / 是否含二维码）
 * @property lineHeight 正文行高；缺省取 [QuoteCardLayoutThresholds.DEFAULT_LINE_HEIGHT]
 */
data class QuoteCardLayoutRequest(
    val canvas: QuoteCardCanvas,
    val content: QuoteCardContent,
    val lineHeight: Int = QuoteCardLayoutThresholds.DEFAULT_LINE_HEIGHT,
)

/**
 * 阈值集中区：画布最小宽高、行高与预留块高度全部在此一处定义，规划器函数体不散落魔法数。
 *
 * 锚规格口径（W21）：正文字号 18sp / 出处字号 10sp 见
 * `docs/落文-规格切片/切片-25-卡片设计规格.md:48`；1.6 倍行距系数沿用既有
 * [QuoteCardLayout] 的 `LINE_HEIGHT_RATIO_NUM / DEN`。规格未给画布最小尺寸、二维码占位
 * 尺寸，下列对应常量为兜底值，取值理由见交付报告 §交付。
 */
object QuoteCardLayoutThresholds {

    /** 画布最小宽：沿用既有分享卡窄档宽 [QuoteCardLayout.CANVAS_WIDTH_NARROW]；切片-25 §十未给画布宽档。 */
    const val MIN_CANVAS_WIDTH: Int = QuoteCardLayout.CANVAS_WIDTH_NARROW

    /** 画布最小高：兜底值；规格未给画布高，取正文 / 出处 / 二维码占位与上下边距余量的常用下限。 */
    const val MIN_CANVAS_HEIGHT: Int = 320

    /** 默认正文行高：18sp × 1.6 上取整 = 29；字号锚切片-25 §十，1.6 行距系数沿用既有版式件。 */
    const val DEFAULT_LINE_HEIGHT: Int = 29

    /** 出处行高：10sp × 1.6 = 16；字号锚切片-25 §十。 */
    const val SOURCE_LINE_HEIGHT: Int = 16

    /** 二维码占位高：兜底值；规格未给二维码尺寸，仅作高度预留，不参与正文折行。 */
    const val QR_PLACEHOLDER_HEIGHT: Int = 64
}
