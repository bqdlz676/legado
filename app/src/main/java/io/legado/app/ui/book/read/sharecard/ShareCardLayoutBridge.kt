package io.legado.app.ui.book.read.sharecard

import io.legado.app.core.compute.card.CardCommandBuilder
import io.legado.app.core.compute.card.CardCrop
import io.legado.app.core.compute.card.CardPlates
import io.legado.app.core.compute.card.CardPreset
import io.legado.app.core.compute.card.ExportPlanner
import io.legado.app.core.compute.card.ExportSource
import io.legado.app.core.compute.card.TextWrap
import io.legado.app.core.compute.card.WrapMode
import io.legado.app.core.compute.card.WrappedLine
import io.legado.app.core.compute.card.ShareCardBackground
import io.legado.app.core.compute.card.watermark.mark.ToneTier
import io.legado.app.core.compute.card.watermark.mark.WatermarkBox
import io.legado.app.core.compute.card.watermark.mark.WatermarkFit
import io.legado.app.core.compute.card.watermark.mark.WatermarkFits
import io.legado.app.core.compute.card.watermark.mark.WatermarkKind
import io.legado.app.core.compute.card.watermark.mark.WatermarkOpacity
import io.legado.app.core.compute.card.watermark.sign.BodyLineBox
import io.legado.app.core.compute.card.watermark.sign.GuardVerdict
import io.legado.app.core.compute.card.watermark.sign.SignatureAlign
import io.legado.app.core.compute.card.watermark.sign.SignatureBand
import io.legado.app.core.compute.card.watermark.sign.SignatureGuards
import io.legado.app.core.compute.card.watermark.sign.SignatureLayouts
import io.legado.app.core.compute.card.watermark.sign.SignatureTexts
import io.legado.app.core.compute.card.watermark.sign.WatermarkTrace
import io.legado.app.core.compute.card.watermark.tile.RectBox
import io.legado.app.core.compute.card.watermark.tile.TileCount
import io.legado.app.core.compute.card.watermark.tile.TileLattices
import io.legado.app.core.compute.card.watermark.tile.TileRotates
import io.legado.app.core.compute.card.watermark.tile.TileSkips

/**
 * 书摘分享卡 · 内核契约桥接件（X44）。
 *
 * 为什么需要它：`core/compute/card` 只出纯数值版式 / 换行行序列 / 中性指令 / 水印落点，
 * 不碰 Android Canvas；本件是阅读页与内核之间的唯一装配层——入参 → 内核排计划 → 内核丈量
 * 三段版式 → 内核切行 → 内核组装指令 → 内核水印预算，产出可落卡的 [ShareCardFrame] 序列。
 *
 * 口径：
 *  - 版式尺寸 / 行高 / 段距 / 字号全部取内核常量，本件不自拟一套像素规格；
 *  - 长文摘按单卡正文预算自动分页，每页重复书名带与出处带；
 *  - 水印三档（角标 / 斜纹 / 署名条）均经内核盒位 / 拟合 / 守卫 / 网格预算收口；
 *  - 本件纯 JVM，不持 Paint / View / Context，不读皮肤色板，不做平台换算。
 */
object ShareCardLayoutBridge {

    /** 基准卡宽（px）：竖版 3:4 档，1080 宽对应导出图 1080×1440。 */
    const val BASE_WIDTH_PX: Int = 1080

    /** 四边内边距（px）：版心宽 = 卡宽 − 双边内边距。 */
    const val PADDING_PX: Int = 72

    /** 书名最多行数：超长书名折到第二行收口，第三行起由渲染层省略号截断。 */
    private const val MAX_TITLE_LINES: Int = 2

    /** 角标 / 斜纹文案初始字号（px）。 */
    private const val STAMP_FONT_PX: Int = 20

    /** 水印字号可读下限（px）：拟合触底仍放不下时记 floorHit，不压成不可读。 */
    private const val STAMP_MIN_FONT_PX: Int = 12

    /** 署名条字号（px）。 */
    private const val SIGN_FONT_PX: Int = 20

    /** 斜纹格内印文字号（px）：与渲染层 `TILE_TEXT_FONT_PX` 同口径，折行容量按此字身换算。 */
    private const val TILE_CELL_FONT_PX: Int = 18

    /** 斜纹格内左右内边距（px）：印文不贴格边线，旋转后仍不出格。 */
    private const val TILE_CELL_PAD_PX: Int = 10

    /**
     * 装配一序列分享卡帧。
     *
     * @param input 书摘入参；正文空白返回空表（不产空卡）。
     * @param watermark 水印配置；关闭时帧内不带水印落点。
     * @param background 背景档（纸白 / 暗色 / 护眼 / 宣纸纹理）；缺省纸白，非法值内核回落收口。
     * @return 分页后的帧序列；单页为一条。
     */
    fun plan(
        input: ShareCardInput,
        watermark: ShareWatermarkConfig = ShareWatermarkConfig(enabled = true),
        background: ShareCardBackground = ShareCardBackground.PAPER,
    ): List<ShareCardFrame> {
        val excerpt = input.excerpt.trim()
        if (excerpt.isEmpty()) return emptyList()

        val title = input.bookTitle.trim().ifEmpty { "未命名书籍" }
        val chapter = input.chapterTitle.trim()
        val footerText = buildFooter(input)

        // 1) 导出计划：建议文件名 / 目标像素 / 去重键，全部由内核 ExportPlanner 收口。
        val preset = CardPreset.Portrait3x4
        val tasks = ExportPlanner.plan(
            sources = listOf(ExportSource(bookTitle = title, chapterTitle = chapter, text = excerpt)),
            preset = preset,
            baseWidthPx = BASE_WIDTH_PX,
        )
        val task = tasks.firstOrNull() ?: return emptyList()
        val (cardW, cardH) = CardCrop.sizeOf(preset, BASE_WIDTH_PX)

        // 2) 切行：书名 / 正文分别按各自单行高折算字宽单位；首行缩进只作用于正文。
        val titleLines = TextWrap.wrap(
            text = title,
            capacityUnits = (cardW - PADDING_PX * 2) / CardPlates.TITLE_LINE_PX.toFloat(),
            indentFirst = false,
        ).take(MAX_TITLE_LINES)
        val bodyWrapped = TextWrap.wrap(
            text = excerpt,
            capacityUnits = (cardW - PADDING_PX * 2) / CardPlates.BODY_LINE_PX.toFloat(),
            indentFirst = true,
            mode = WrapMode.Horizontal,
        )
        if (bodyWrapped.isEmpty()) return emptyList()

        // 3) 单卡正文预算：版心高扣除书名带 / 出处带 / 两段距，折成可容正文行数。
        val titleHeight = titleLines.size * CardPlates.TITLE_LINE_PX
        val bodyBudgetPx = cardH - PADDING_PX * 2 - titleHeight -
            CardPlates.FOOTER_LINE_PX - CardPlates.SECTION_GAP_PX * 2
        val linesPerCard = (bodyBudgetPx / CardPlates.BODY_LINE_PX).coerceAtLeast(1)

        val pages = bodyWrapped.chunked(linesPerCard)
        val pageCount = pages.size

        return pages.mapIndexed { index, rawBodyLines ->
            // 署名条相交减行（契约 §减行由上层执行）：守卫判下移仍出画布时，在正文侧减末行让位，
            // 不让署名条硬盖正文；其余档位不减行。
            val bodyLines = if (watermark.enabled &&
                watermark.kind == WatermarkKind.FooterSignature
            ) {
                trimBodyForSignature(rawBodyLines, titleLines.size, cardW, cardH, footerText, watermark)
            } else {
                rawBodyLines
            }
            val plate = CardPlates.measure(
                widthPx = cardW,
                heightPx = cardH,
                paddingPx = PADDING_PX,
                titleLines = titleLines.size,
                bodyLines = bodyLines.size,
                footerLines = 1,
            )
            val commands = CardCommandBuilder.build(
                plate = plate,
                title = title,
                bodyLines = bodyLines,
                footer = footerText,
            )
            val placement = if (watermark.enabled) {
                placement(watermark, input, cardW, cardH, plate, bodyLines.size, footerText)
            } else {
                null
            }
            ShareCardFrame(
                task = task,
                pageIndex = index,
                pageCount = pageCount,
                plate = plate,
                commands = commands,
                watermark = placement,
                background = CardCommandBuilder.backgroundOrPaper(background),
            )
        }
    }

    /**
     * 批量装配：逐条书摘各自出帧；空摘录条目不出帧（三期多选书摘多卡入口）。
     *
     * @param inputs 多条书摘入参。
     * @param watermark 水印配置。
     * @param background 背景档；缺省纸白，非法值内核回落收口。
     * @return 入参与其帧序列的配对序列；无有效帧的条目不返回。
     */
    fun planBatch(
        inputs: List<ShareCardInput>,
        watermark: ShareWatermarkConfig,
        background: ShareCardBackground = ShareCardBackground.PAPER,
    ): List<Pair<ShareCardInput, List<ShareCardFrame>>> =
        inputs.map { it to plan(it, watermark, background) }.filter { it.second.isNotEmpty() }

    /**
     * 出处脚注拼装：作者 · 章节 · 进度，缺段跳过；三段全缺回落通用署名。
     * 不把空白分隔符透传到脚注带。
     */
    private fun buildFooter(input: ShareCardInput): String {
        val parts = listOf(input.author.trim(), input.chapterTitle.trim(), input.progressText.trim())
            .filter { it.isNotEmpty() }
        return if (parts.isEmpty()) "落文书摘" else parts.joinToString(" · ")
    }

    /**
     * 署名条相交减行迭代（契约 `GuardVerdict.needsTrimBody`：减行由上层执行）。
     *
     * 守卫判「下移仍出画布」时，不在正文上硬盖署名条，而是正文侧逐行减末行让位；
     * 减到正文只剩一行为止——再减无正文可让，交守卫下移收口。每次减行后按新行数重丈量、
     * 重判守卫，不在旧矩形上叠算。
     */
    private fun trimBodyForSignature(
        bodyLines: List<WrappedLine>,
        titleLineCount: Int,
        cardW: Int,
        cardH: Int,
        footerText: String,
        cfg: ShareWatermarkConfig,
    ): List<WrappedLine> {
        var lines = bodyLines
        var budget = signatureBudget(lines.size, titleLineCount, cardW, cardH, footerText, cfg)
        while (budget.guard.needsTrimBody && lines.size > 1) {
            lines = lines.dropLast(1)
            budget = signatureBudget(lines.size, titleLineCount, cardW, cardH, footerText, cfg)
        }
        return lines
    }

    /** 署名条预算回执：文案 / 拟合字号 / 条位 / 守卫判定，减行迭代与署名档落点共用。 */
    private data class SignatureBudget(
        val text: String,
        val fit: WatermarkFit,
        val band: SignatureBand,
        val guard: GuardVerdict,
    )

    /** 署名条版式预算：拟合 → 排条 → 正文末行守卫；纯数值，不持 Paint / View。 */
    private fun signatureBudget(
        bodyLineCount: Int,
        titleLineCount: Int,
        cardW: Int,
        cardH: Int,
        footerText: String,
        cfg: ShareWatermarkConfig,
    ): SignatureBudget {
        val signText = cfg.stampText?.trim().ifNullOrEmpty { footerText }
        val innerWidth = cardW - PADDING_PX * 2
        val fit = WatermarkFits.fit(
            text = signText,
            fontSizePx = SIGN_FONT_PX,
            availableWidthPx = innerWidth,
            minFontSizePx = STAMP_MIN_FONT_PX,
        )
        val band = SignatureLayouts.arrange(
            canvasWidthPx = cardW,
            canvasHeightPx = cardH,
            textWidthPx = fit.estimatedWidthPx,
            fontSizePx = SIGN_FONT_PX,
            paddingPx = PADDING_PX,
            align = SignatureAlign.BOTTOM_RIGHT,
        )
        // 正文末行矩形：顶边 = 当前行数丈量出的正文顶边 + (行数−1)×单行高。
        val measure = CardPlates.measure(
            widthPx = cardW,
            heightPx = cardH,
            paddingPx = PADDING_PX,
            titleLines = titleLineCount,
            bodyLines = bodyLineCount,
            footerLines = 1,
        )
        val bodyLastLine = BodyLineBox(
            x = PADDING_PX,
            y = measure.bodyTopPx + (bodyLineCount - 1).coerceAtLeast(0) * CardPlates.BODY_LINE_PX,
            width = innerWidth,
            height = CardPlates.BODY_LINE_PX,
        )
        val guard = SignatureGuards.guard(bodyLastLine, band, cardH)
        return SignatureBudget(text = signText, fit = fit, band = band, guard = guard)
    }

    /** 按水印档位装配落点；盒位 / 拟合 / 网格 / 守卫全部走内核公开 API。 */
    private fun placement(
        cfg: ShareWatermarkConfig,
        input: ShareCardInput,
        cardW: Int,
        cardH: Int,
        plate: io.legado.app.core.compute.card.CardPlate,
        bodyLineCount: Int,
        footerText: String,
    ): WatermarkPlacement {
        val opacity = WatermarkOpacity.clamp(
            cfg.opacityOverride ?: WatermarkOpacity.opacity(ToneTier.LIGHT),
        )
        val signature = SignatureTexts.compose(author = input.author, source = input.chapterTitle)
        val stampText = cfg.stampText?.trim().ifNullOrEmpty { signature.text }

        return when (cfg.kind) {
            WatermarkKind.CornerStamp -> {
                val box = WatermarkBox.clamp(
                    canvasWidthPx = cardW,
                    canvasHeightPx = cardH,
                    desiredWidthPx = plate.innerWidthPx,
                    desiredHeightPx = STAMP_FONT_PX * 2,
                    anchor = cfg.anchor,
                    marginPx = cfg.marginPx,
                )
                val fit = WatermarkFits.fit(
                    text = stampText,
                    fontSizePx = STAMP_FONT_PX,
                    availableWidthPx = box.width,
                    minFontSizePx = STAMP_MIN_FONT_PX,
                )
                WatermarkPlacement.Corner(box = box, fit = fit, opacity = opacity, text = stampText)
            }

            WatermarkKind.DiagonalTile -> {
                val lattice = TileLattices.build(cardW, cardH)
                val angle = TileRotates.pick(cardW, cardH)
                // 署名条所在轴对齐矩形内的格整格剔除，不做半格裁切。
                val signRect = RectBox(
                    x = plate.paddingPx,
                    y = plate.footerTopPx,
                    width = plate.innerWidthPx,
                    height = CardPlates.FOOTER_LINE_PX,
                )
                val skip = TileSkips.filter(lattice.cells, signRect)
                val count = TileCount.from(total = lattice.cells.size, skipped = skip.skippedCount)
                val trace = WatermarkTrace.of(
                    kind = WatermarkKind.DiagonalTile,
                    totalCells = count.totalCells,
                    skippedCells = count.skippedCells,
                    downgradeNeeded = count.skippedRatio > 0.5f,
                )
                // 斜纹长文案折行：按标准格宽减双侧内边距后折算字宽单位，逐行切好挂到格内；
                // 格高容纳不下的行由渲染层按格高裁行，不出界、不压字。
                val availablePx = (lattice.pitchXPx - TILE_CELL_PAD_PX * 2).coerceAtLeast(1)
                val tileLines = TextWrap.wrap(
                    text = stampText,
                    capacityUnits = availablePx / TILE_CELL_FONT_PX.toFloat(),
                    indentFirst = false,
                ).map { it.text }
                WatermarkPlacement.Tiled(
                    lattice = lattice,
                    angle = angle,
                    kept = skip.kept,
                    count = count,
                    trace = trace,
                    opacity = opacity,
                    text = stampText,
                    lines = tileLines,
                )
            }

            WatermarkKind.FooterSignature -> {
                val budget = signatureBudget(
                    bodyLineCount = bodyLineCount,
                    titleLineCount = plate.titleBand.lineCount,
                    cardW = cardW,
                    cardH = cardH,
                    footerText = footerText,
                    cfg = cfg,
                )
                WatermarkPlacement.Signature(
                    band = budget.guard.adjustedBand,
                    fit = budget.fit,
                    guard = budget.guard,
                    opacity = opacity,
                    text = budget.text,
                )
            }
        }
    }

    /** 空串回落：文案为 null 或空白时取备选值。 */
    private inline fun String?.ifNullOrEmpty(fallback: () -> String): String =
        if (this.isNullOrEmpty()) fallback() else this
}
