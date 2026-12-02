package io.legado.app.core.quote

/**
 * 存图卡片（书摘分享图）版式计算纯 JVM 内核（W185 对齐切片-25 §十）。
 *
 * 为什么存在：P-18 口径「分享＝存图到相册 + toast」，上层要把一段摘录落成一张可导出的
 * 卡片图；画图、Bitmap、Canvas、字体字形、背景纹理全部归后置皮肤 / 渲染层，本件只负责
 * 给定摘录正文、出处、排版方向、背景标记与画布宽度上限，算出盒模型（正文区 / 出处区 /
 * 金点占位的行数、行高、盒高、总画布高）与是否需分页，产出 sealed 结论。core 零
 * `android.*` / `androidx.*` / `io.legado.app.ui.*` import，函数纯、确定性，同输入两次结果一致。
 *
 * 字号唯一来源（docs/落文-规格切片/切片-25-卡片设计规格.md:48）：正文 18sp 墨色，
 * 出处 10sp 石青横排；旧 W176 的 28 / 32 / 36 三档字号已整档删除，不留兼容层。
 * 排版方向竖排 / 横排由用户切换；背景四套只作枚举透传，不参与盒高计算。
 *
 * 单位口径：字号 / 宽度 / 高度与调用方同单位（通常 sp / px 折算后的整数单位）；一字身宽按
 * 一个字号计（逐字折行，不按词）。决策数据不可变；边界一律走 sealed 显式分支，禁 `null`
 * 兜底、禁静默降级、禁空白态。阈值 / 系数集中在 [QuoteCardLayout] 常量区，函数体不散落魔法数。
 */
object QuoteCardLayout {

    // ---- 常量区：字号、行距、行数 / 字数上限、金点与边距集中一处，调参只动本区 ----

    /** 正文基准字号：切片-25 §十 指定 18sp 墨色；唯一正文字号来源，不再分档。 */
    const val FONT_SIZE_BODY: Int = 18

    /** 出处基准字号：切片-25 §十 指定 10sp 石青横排；唯一出处字号来源。 */
    const val FONT_SIZE_SOURCE: Int = 10

    /** 右下落文金点直径：切片-25 §十 指定 8dp；仅作盒高占位，不参与正文折行。 */
    const val GOLD_DOT_DP: Int = 8

    /** 行高系数分子：行高 = 字号 × 1.6，以整数分数（16/10）表达，避免浮点折行漂移。 */
    const val LINE_HEIGHT_RATIO_NUM: Int = 16

    /** 行高系数分母：与 [LINE_HEIGHT_RATIO_NUM] 配对成 1.6 倍行距。 */
    const val LINE_HEIGHT_RATIO_DEN: Int = 10

    /** 单页正文行数上限：折行后正文超过该行数判「需分页」，超出即分页而非压缩字号。 */
    const val MAX_BODY_LINES: Int = 120

    /** 出处单段字数上限：超长先截断到该长度并在快照上标「截断」，不静默丢段。 */
    const val MAX_SOURCE_CHARS: Int = 40

    /** 单页盒高默认上限：调用方未给限时按此值判「超画布」；不静默拉伸。 */
    const val DEFAULT_MAX_PAGE_HEIGHT: Int = 4096

    /** 出处区固定行数：出处一行（书名 · 作者等），恒为横排。 */
    const val SOURCE_LINES: Int = 1

    /** 正文区顶部留白行数：正文不贴卡片上缘，留一行气口。 */
    const val BODY_TOP_WHITESPACE_LINES: Int = 1

    /** 正文区底部留白行数：正文不压出处区，留一行气口。 */
    const val BODY_BOTTOM_WHITESPACE_LINES: Int = 1

    /** 卡片左右单边边距：可用宽 = 画布宽 − 2 × 该边距；版心据此折行。竖排 / 横排同口径。 */
    const val HORIZONTAL_MARGIN: Int = 48

    /** 卡片上下单边外边距：盒高 = 各区块行高合计 + 金点占位 + 2 × 该边距。 */
    const val VERTICAL_MARGIN: Int = 64

    /** 窄档画布宽：调用方可选宽之一（1080）。 */
    const val CANVAS_WIDTH_NARROW: Int = 1080

    /** 宽档画布宽：调用方可选宽之一（1440）。 */
    const val CANVAS_WIDTH_WIDE: Int = 1440

    /**
     * 对一份摘录输入出版式结论。
     *
     * 推演顺序：先校方向 / 背景码值 → 画布宽 / 页高上限 → 空摘录拒入 → 算版心宽 / 行（列）
     * 容量 / 折行行数 → 出处超长截断 → 超 120 行分页 → 单页盒高超上限判超画布；任一边界走对应 sealed 分支。
     */
    fun layout(input: QuoteCardInput): QuoteCardLayoutResult {
        val direction = QuoteDirection.fromCode(input.directionCode)
            ?: return QuoteCardLayoutResult.InvalidInput(
                InvalidReason.DIRECTION_ILLEGAL,
                "排版方向「${input.directionCode}」非法；合法方向为 vertical / horizontal",
            )
        val background = QuoteBackground.fromCode(input.backgroundCode)
            ?: return QuoteCardLayoutResult.InvalidInput(
                InvalidReason.BACKGROUND_ILLEGAL,
                "背景「${input.backgroundCode}」非法；合法背景为 paperWhite / dark / eyeCare / xuanPaper",
            )

        if (input.canvasWidth <= 0) {
            return QuoteCardLayoutResult.InvalidInput(
                InvalidReason.CANVAS_WIDTH_NON_POSITIVE,
                "画布宽须为正整数，实得 ${input.canvasWidth}",
            )
        }
        if (input.maxPageHeight <= 0) {
            return QuoteCardLayoutResult.InvalidInput(
                InvalidReason.MAX_PAGE_HEIGHT_NON_POSITIVE,
                "单页盒高上限须为正整数，实得 ${input.maxPageHeight}",
            )
        }

        val excerpt = input.excerpt.trim()
        if (excerpt.isEmpty()) {
            return QuoteCardLayoutResult.EmptyExcerpt("摘录为空或全空白；空摘录无版式意义")
        }

        val availableWidth = input.canvasWidth - 2 * HORIZONTAL_MARGIN
        if (availableWidth <= 0) {
            return QuoteCardLayoutResult.InvalidInput(
                InvalidReason.CONTENT_WIDTH_NON_POSITIVE,
                "画布宽扣左右边距后版心宽为零（宽 ${input.canvasWidth}，边距 ${HORIZONTAL_MARGIN}）",
            )
        }

        val bodyFontSize = FONT_SIZE_BODY
        val sourceFontSize = FONT_SIZE_SOURCE
        val lineHeight = ceilDiv(bodyFontSize * LINE_HEIGHT_RATIO_NUM, LINE_HEIGHT_RATIO_DEN)
        val sourceLineHeight = ceilDiv(sourceFontSize * LINE_HEIGHT_RATIO_NUM, LINE_HEIGHT_RATIO_DEN)

        // 非正文区块（上下留白 + 出处 + 金点占位 + 上下边距）固定高度；页高上限先扣这一块，再折正文容量。
        val fixedHeight = BODY_TOP_WHITESPACE_LINES * lineHeight +
            BODY_BOTTOM_WHITESPACE_LINES * lineHeight +
            SOURCE_LINES * sourceLineHeight +
            GOLD_DOT_DP +
            VERTICAL_MARGIN + VERTICAL_MARGIN
        val heightCapacity = (input.maxPageHeight - fixedHeight) / lineHeight
        if (heightCapacity <= 0) {
            return QuoteCardLayoutResult.OverCanvas(
                card = null,
                maxPageHeight = input.maxPageHeight,
                actualHeight = fixedHeight,
                detail = "非正文区块固定高度 $fixedHeight 已超页高上限 ${input.maxPageHeight}，放不下一行正文",
            )
        }

        // 横排按可用宽逐字折行；竖排按可用高逐字推进成列；两者可用宽一致。
        val charsPerLine = when (direction) {
            QuoteDirection.HORIZONTAL -> availableWidth / bodyFontSize
            QuoteDirection.VERTICAL -> heightCapacity
        }
        if (charsPerLine <= 0) {
            return QuoteCardLayoutResult.InvalidInput(
                InvalidReason.CONTENT_WIDTH_NON_POSITIVE,
                "版心宽 $availableWidth 放不下一个字号 $bodyFontSize 的字",
            )
        }

        val bodyLines = ceilDiv(excerpt.length, charsPerLine)

        // 每页正文行数：120 行软上限与页高折算容量取小；按高切页可保证每页盒高不超上限。
        val linesPerPage = minOf(MAX_BODY_LINES, heightCapacity)

        val (attribution, attributionTruncated) = truncateMeta(input.attribution)
        val metaTruncated = attributionTruncated

        fun boxHeightFor(bodyLineCount: Int): Int {
            val bodyHeight = bodyLineCount * lineHeight
            val whitespaceHeight = (BODY_TOP_WHITESPACE_LINES + BODY_BOTTOM_WHITESPACE_LINES) * lineHeight
            val sourceHeight = SOURCE_LINES * sourceLineHeight
            return bodyHeight + whitespaceHeight + sourceHeight + GOLD_DOT_DP +
                VERTICAL_MARGIN + VERTICAL_MARGIN
        }

        val measure = QuoteCardMeasure(
            direction = direction,
            background = background,
            fontSize = bodyFontSize,
            sourceFontSize = sourceFontSize,
            lineHeight = lineHeight,
            sourceLineHeight = sourceLineHeight,
            canvasWidth = input.canvasWidth,
            availableWidth = availableWidth,
            charsPerLine = charsPerLine,
            bodyLines = bodyLines,
            bodyTopWhitespaceLines = BODY_TOP_WHITESPACE_LINES,
            bodyBottomWhitespaceLines = BODY_BOTTOM_WHITESPACE_LINES,
            sourceLines = SOURCE_LINES,
            goldDotDp = GOLD_DOT_DP,
            topMargin = VERTICAL_MARGIN,
            bottomMargin = VERTICAL_MARGIN,
            boxHeight = boxHeightFor(bodyLines),
            excerpt = excerpt,
            attribution = attribution,
            metaTruncated = metaTruncated,
        )

        if (bodyLines > MAX_BODY_LINES) {
            val pages = buildPages(bodyLines, linesPerPage) { count -> boxHeightFor(count) }
            // 防御闸：按 linesPerPage 切页理论上每页都在上限内；仍留一次实测兜底，不静默拉伸。
            val overflow = pages.firstOrNull { it.boxHeight > input.maxPageHeight }
            if (overflow != null) {
                return QuoteCardLayoutResult.OverCanvas(
                    card = measure,
                    maxPageHeight = input.maxPageHeight,
                    actualHeight = overflow.boxHeight,
                    detail = "第 ${overflow.pageIndex} 页盒高 ${overflow.boxHeight} 超上限 ${input.maxPageHeight}，不静默拉伸",
                )
            }
            return QuoteCardLayoutResult.Paged(measure, pages)
        }

        val boxHeight = boxHeightFor(bodyLines)
        if (boxHeight > input.maxPageHeight) {
            return QuoteCardLayoutResult.OverCanvas(
                card = measure,
                maxPageHeight = input.maxPageHeight,
                actualHeight = boxHeight,
                detail = "单页盒高 $boxHeight 超上限 ${input.maxPageHeight}，不静默拉伸",
            )
        }
        return QuoteCardLayoutResult.Composed(measure)
    }

    /** 按 [chunkSize] 把正文行切成页段；每页记录起止行（1 起始，含端点）与该页盒高。 */
    private fun buildPages(
        totalLines: Int,
        chunkSize: Int,
        boxHeightOf: (bodyLineCount: Int) -> Int,
    ): List<QuoteCardPage> {
        val pages = ArrayList<QuoteCardPage>()
        var start = 1
        var pageIndex = 1
        while (start <= totalLines) {
            val end = minOf(start + chunkSize - 1, totalLines)
            val count = end - start + 1
            pages.add(QuoteCardPage(pageIndex, start, end, count, boxHeightOf(count)))
            start = end + 1
            pageIndex += 1
        }
        return pages
    }

    /** 出处超长截断到 [MAX_SOURCE_CHARS]；返回（落版出处文本, 是否被截断）。 */
    private fun truncateMeta(raw: String): Pair<String, Boolean> {
        val trimmed = raw.trim()
        if (trimmed.length <= MAX_SOURCE_CHARS) return trimmed to false
        return trimmed.substring(0, MAX_SOURCE_CHARS) to true
    }

    /** 整数上取整除法：n / d 向上取整；d 须为正（调用前已校版心宽 / 字数为正）。 */
    private fun ceilDiv(n: Int, d: Int): Int = (n + d - 1) / d
}

/** 排版方向：竖排 / 横排两值，[code] 用于与上层配置串接；非法 code 解析为 null 走拒入分支。 */
enum class QuoteDirection(val code: String) {

    /** 横排：行内自左而右逐字推进，按可用宽折行；阅读顺序自上而下。 */
    HORIZONTAL("horizontal"),

    /** 竖排：列内自上而下逐字推进，列沿版心排布；阅读顺序自右而左。 */
    VERTICAL("vertical"),
    ;

    companion object {
        /** 按 code 反查方向；未知 / 空 code 返回 null，由上层入参非法分支接住。 */
        fun fromCode(code: String?): QuoteDirection? = values().firstOrNull { it.code == code }
    }
}

/** 卡片背景四套（纸白 / 暗色 / 护眼 / 宣纸纹理）；仅作枚举透传给渲染层，不参与盒高计算。 */
enum class QuoteBackground(val code: String) {

    /** 纸白底（色值口径归渲染层，本件不出色值）。 */
    PAPER_WHITE("paperWhite"),

    /** 暗底色。 */
    DARK("dark"),

    /** 护眼底色。 */
    EYE_CARE("eyeCare"),

    /** 宣纸纹理底。 */
    XUAN_PAPER("xuanPaper"),
    ;

    companion object {
        /** 按 code 反查背景；未知 / 空 code 返回 null，由上层入参非法分支接住。 */
        fun fromCode(code: String?): QuoteBackground? = values().firstOrNull { it.code == code }
    }
}

/**
 * 存图卡片版式输入（不可变纯数据）。
 *
 * [excerpt] 摘录正文；[attribution] 出处一行（书名 · 作者等，恒横排 10sp）；
 * [directionCode] 排版方向 code（vertical / horizontal）；[backgroundCode] 背景 code
 * （paperWhite / dark / eyeCare / xuanPaper）；[canvasWidth] 调用方给定画布宽（1080 / 1440）；
 * [maxPageHeight] 单页盒高上限，缺省 [QuoteCardLayout.DEFAULT_MAX_PAGE_HEIGHT]。
 */
data class QuoteCardInput(
    val excerpt: String,
    val attribution: String,
    val directionCode: String,
    val backgroundCode: String,
    val canvasWidth: Int,
    val maxPageHeight: Int = QuoteCardLayout.DEFAULT_MAX_PAGE_HEIGHT,
)

/**
 * 卡片版式快照（不可变；上层渲染层逐块消费，拿不到内核可变状态）。
 *
 * 行数口径：[bodyLines] 正文折行行数（横排） / 列数（竖排）；[bodyTopWhitespaceLines] /
 * [bodyBottomWhitespaceLines] 正文区上下各一行留白；[sourceLines] 出处区一行；
 * [goldDotDp] 右下金点 8dp 占位。[boxHeight] 为整页盒高；分页态下它是「不折页」的理论单页高，
 * 各页高见 [QuoteCardPage]。[background] 仅透传标记，不参与盒高。
 */
data class QuoteCardMeasure(
    val direction: QuoteDirection,
    val background: QuoteBackground,
    val fontSize: Int,
    val sourceFontSize: Int,
    val lineHeight: Int,
    val sourceLineHeight: Int,
    val canvasWidth: Int,
    val availableWidth: Int,
    val charsPerLine: Int,
    val bodyLines: Int,
    val bodyTopWhitespaceLines: Int,
    val bodyBottomWhitespaceLines: Int,
    val sourceLines: Int,
    val goldDotDp: Int,
    val topMargin: Int,
    val bottomMargin: Int,
    val boxHeight: Int,
    val excerpt: String,
    val attribution: String,
    val metaTruncated: Boolean,
)

/** 分页态单页快照（不可变）：[startLine] / [endLine] 为正文行号（1 起始，含端点）。 */
data class QuoteCardPage(
    val pageIndex: Int,
    val startLine: Int,
    val endLine: Int,
    val bodyLines: Int,
    val boxHeight: Int,
)

/**
 * 版式决策封闭结果（sealed 五态；每个分支携带版式快照或非空原因）。
 * 画图、位图、Canvas 绘制归后置皮肤层 / 渲染层，不在本件。
 */
sealed class QuoteCardLayoutResult {

    /** 正常编排：单页落位完成，[card] 为整份版式快照。 */
    data class Composed(val card: QuoteCardMeasure) : QuoteCardLayoutResult()

    /** 正文超 [QuoteCardLayout.MAX_BODY_LINES] 需分页；[pages] 为逐页起止行与页高，[card] 为基准快照。 */
    data class Paged(val card: QuoteCardMeasure, val pages: List<QuoteCardPage>) : QuoteCardLayoutResult()

    /** 摘录为空 / 全空白：空摘录无版式意义，[detail] 说明回补要求。 */
    data class EmptyExcerpt(val detail: String) : QuoteCardLayoutResult()

    /** 入参非法：方向非法 / 背景非法 / 画布宽非正 / 页高上限非正 / 版心宽放不下一字；[detail] 非空说明回补要求。 */
    data class InvalidInput(val reason: InvalidReason, val detail: String) : QuoteCardLayoutResult()

    /** 单页（或某一分页）盒高超调用方上限：不静默拉伸；[card] 可为基准快照，[actualHeight] 为实测盒高。 */
    data class OverCanvas(
        val card: QuoteCardMeasure?,
        val maxPageHeight: Int,
        val actualHeight: Int,
        val detail: String,
    ) : QuoteCardLayoutResult()
}

/** 入参非法原因枚举；每条对应一条独立拒入分支。 */
enum class InvalidReason {
    /** 排版方向 code 不在 vertical / horizontal 之内。 */
    DIRECTION_ILLEGAL,

    /** 背景 code 不在四套可选之内。 */
    BACKGROUND_ILLEGAL,

    /** 画布宽 ≤ 0。 */
    CANVAS_WIDTH_NON_POSITIVE,

    /** 单页盒高上限 ≤ 0。 */
    MAX_PAGE_HEIGHT_NON_POSITIVE,

    /** 扣边距后版心宽 ≤ 0，或版心宽放不下一个字号的字。 */
    CONTENT_WIDTH_NON_POSITIVE,
}
