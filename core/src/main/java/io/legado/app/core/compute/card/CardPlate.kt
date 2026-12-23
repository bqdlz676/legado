package io.legado.app.core.compute.card

/**
 * 为什么需要它：既有 [io.legado.app.core.compute.ExcerptCardLayout] 只出「格」单位的栏数与字号档
 * 决策，落图侧还缺一份整数像素的不可变版式描述——卡面宽高、四边内边距、书名区 / 正文区 / 出处区
 * 三段带高与各自顶边 y。本件只做纯数值丈量，不持有 Paint / View，不读皮肤色板，不做平台换算。
 */

/** 卡片宽高比预设（本包专用分享导出档；与既有排版件的 4:5 / 9:16 档位互不替代）。 */
enum class CardPreset {
    /** 方图 1:1：社交方图档。 */
    Square1x1,

    /** 竖图 3:4：竖版图文流档。 */
    Portrait3x4,

    /** 长图 1:2：长摘录 / 卷轴档。 */
    Long1x2,
}

/**
 * 一段文本在卡面上的丈量结果（不可变；单位 px）。
 * @property lineCount 实际行数；空文本记 0。
 * @property heightPx 该带纵向占高（行数 × 单行高）。
 */
data class BandMeasure(
    val lineCount: Int,
    val heightPx: Int,
)

/**
 * 三段版式模型（不可变纯数据；坐标原点为卡片左上角，x 向右、y 向下，全部整数 px）。
 * @property widthPx 卡面总宽。
 * @property heightPx 卡面总高（由预设推算，见 [CardCrop]）。
 * @property paddingPx 四边内边距。
 * @property titleBand 书名区丈量。
 * @property bodyBand 正文区丈量。
 * @property footerBand 出处区丈量。
 * @property bodyTopPx 正文区顶边 y。
 * @property footerTopPx 出处区顶边 y。
 */
data class CardPlate(
    val widthPx: Int,
    val heightPx: Int,
    val paddingPx: Int,
    val titleBand: BandMeasure,
    val bodyBand: BandMeasure,
    val footerBand: BandMeasure,
    val bodyTopPx: Int,
    val footerTopPx: Int,
) {
    /** 版心宽（px）：卡面宽减双边内边距；非正内边距由调用方保证合法。 */
    val innerWidthPx: Int get() = widthPx - paddingPx * 2

    /** 三段内容合计占用高（px，不含卡面上下留白）。 */
    val contentHeightPx: Int get() = footerTopPx - paddingPx + footerBand.heightPx
}

/** 版式丈量入口：按各段行数与单行高常量汇总三段带高与顶边坐标。 */
object CardPlates {

    /** 书名区单行高（px）：书名是一级信息，行高最宽。 */
    const val TITLE_LINE_PX: Int = 30

    /** 正文区单行高（px）。 */
    const val BODY_LINE_PX: Int = 26

    /** 出处区单行高（px）：次级信息，行高收窄。 */
    const val FOOTER_LINE_PX: Int = 20

    /** 段间距（px）：相邻非空带之间的纵向留白。 */
    const val SECTION_GAP_PX: Int = 12

    /**
     * 丈量三段版式。
     * @param widthPx 卡面总宽（px，须 > 0）。
     * @param heightPx 卡面总高（px，须 > 0）。
     * @param paddingPx 四边内边距（px，须 ≥ 0 且小于短边）。
     * @param titleLines 书名区行数（0 表示无书名）。
     * @param bodyLines 正文区行数。
     * @param footerLines 出处区行数（0 表示无出处）。
     */
    fun measure(
        widthPx: Int,
        heightPx: Int,
        paddingPx: Int,
        titleLines: Int,
        bodyLines: Int,
        footerLines: Int,
    ): CardPlate {
        val title = BandMeasure(titleLines, titleLines * TITLE_LINE_PX)
        val body = BandMeasure(bodyLines, bodyLines * BODY_LINE_PX)
        val footer = BandMeasure(footerLines, footerLines * FOOTER_LINE_PX)
        val bodyTop = paddingPx + title.heightPx + if (titleLines > 0) SECTION_GAP_PX else 0
        val footerTop = bodyTop + body.heightPx + if (bodyLines > 0) SECTION_GAP_PX else 0
        return CardPlate(
            widthPx = widthPx,
            heightPx = heightPx,
            paddingPx = paddingPx,
            titleBand = title,
            bodyBand = body,
            footerBand = footer,
            bodyTopPx = bodyTop,
            footerTopPx = footerTop,
        )
    }
}
