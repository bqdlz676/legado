package io.legado.app.ui.book.read.sharecard

import io.legado.app.core.compute.card.BandMeasure
import io.legado.app.core.compute.card.CardCommandBuilder
import io.legado.app.core.compute.card.CardCrop
import io.legado.app.core.compute.card.CardPlate
import io.legado.app.core.compute.card.CardPlates
import io.legado.app.core.compute.card.DrawCommand
import io.legado.app.core.compute.card.CardPreset
import io.legado.app.core.compute.card.ExportPlanner
import io.legado.app.core.compute.card.WrappedLine
import io.legado.app.core.compute.card.ExportSource
import io.legado.app.core.compute.card.TextAlign
import io.legado.app.core.compute.card.TextWrap
import io.legado.app.core.compute.card.WrapMode
import io.legado.app.core.compute.card.watermark.mark.ToneTier
import io.legado.app.core.compute.card.watermark.mark.WatermarkBox
import io.legado.app.core.compute.card.watermark.mark.WatermarkFits
import io.legado.app.core.compute.card.watermark.mark.WatermarkKind
import io.legado.app.core.compute.card.watermark.mark.WatermarkOpacity
import io.legado.app.core.compute.card.watermark.sign.BodyLineBox
import io.legado.app.core.compute.card.watermark.sign.SignatureAlign
import io.legado.app.core.compute.card.watermark.sign.SignatureGuards
import io.legado.app.core.compute.card.watermark.sign.SignatureLayouts
import io.legado.app.core.compute.card.watermark.sign.SignatureTexts
import io.legado.app.core.compute.card.watermark.sign.WatermarkTrace
import io.legado.app.core.compute.card.watermark.tile.RectBox
import io.legado.app.core.compute.card.watermark.tile.TileCount
import io.legado.app.core.compute.card.watermark.tile.TileLattices
import io.legado.app.core.compute.card.watermark.tile.TileRotates
import io.legado.app.core.compute.card.watermark.tile.TileSkips
import io.legado.app.help.config.ReadBookConfig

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

    /** 竖排相邻列列间距（px）：列厚 = 正文字号 1 em，列距取固定档，不随字号浮动。 */
    private const val COL_GAP_PX: Int = 8

    /** 斜纹格内文案字号（px）；与渲染层格内落笔字号同口径，折行容量按它折算字宽单位。 */
    private const val TILE_TEXT_FONT_PX: Int = 18

    /** 斜纹格内左右内缩（px）：折行可用宽 = 格宽 − 双边内缩，文案不贴格界压邻格。 */
    private const val TILE_CELL_INSET_PX: Int = 8

    /**
     * 装配一序列分享卡帧。
     *
     * @param input 书摘入参；正文空白返回空表（不产空卡）。
     * @param watermark 水印配置；关闭时帧内不带水印落点。
     * @return 分页后的帧序列；单页为一条。
     */
    fun plan(
        input: ShareCardInput,
        watermark: ShareWatermarkConfig = ShareWatermarkConfig(enabled = true),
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

        // 正文书写方向：与阅读页竖排方向同源（入参显式标记优先，缺省回读支线开关）；
        // 竖排换列，横排逐行。
        val bodyMode = if (input.vertical || ReadBookConfig.verticalEnabled) {
            WrapMode.Vertical
        } else {
            WrapMode.Horizontal
        }

        // 2) 切行：书名恒横排；正文按方向折算容量——横排按版心宽折每行字数，
        //    竖排按版心高折每列字数（列高约束），列内字自上而下，不在列内截字。
        val titleLines = TextWrap.wrap(
            text = title,
            capacityUnits = (cardW - PADDING_PX * 2) / CardPlates.TITLE_LINE_PX.toFloat(),
            indentFirst = false,
        ).take(MAX_TITLE_LINES)

        val titleHeight = titleLines.size * CardPlates.TITLE_LINE_PX
        val bodyBudgetPx = cardH - PADDING_PX * 2 - titleHeight -
            CardPlates.FOOTER_LINE_PX - CardPlates.SECTION_GAP_PX * 2
        val bodyCapacityUnits = if (bodyMode == WrapMode.Vertical) {
            bodyBudgetPx / CardPlates.BODY_LINE_PX.toFloat()
        } else {
            (cardW - PADDING_PX * 2) / CardPlates.BODY_LINE_PX.toFloat()
        }
        val bodyWrapped = TextWrap.wrap(
            text = excerpt,
            capacityUnits = bodyCapacityUnits,
            indentFirst = true,
            mode = bodyMode,
        )
        if (bodyWrapped.isEmpty()) return emptyList()

        // 3) 单卡容量：横排按正文行数分页；竖排按版心宽可容列数分页（列自右向左）。
        val innerWidthPx = cardW - PADDING_PX * 2
        val perCard = if (bodyMode == WrapMode.Vertical) {
            val columnPitch = CardPlates.BODY_LINE_PX + COL_GAP_PX
            (innerWidthPx / columnPitch).coerceAtLeast(1)
        } else {
            (bodyBudgetPx / CardPlates.BODY_LINE_PX).coerceAtLeast(1)
        }

        val pages = bodyWrapped.chunked(perCard)
        val pageCount = pages.size

        return pages.mapIndexed { index, bodyLines ->
            // X54 署名相交减行：署名条档守卫判定「下移仍出画布」时，在正文侧逐行 / 逐列减行让位，
            // 不硬盖正文；版式 / 指令 / 署名条随减行后的序列重算。减到正文剩一段仍冲突则保留一段、
            // 署名条贴正文段下方收口（极端超高署名 / 超窄画布边界，不压字不出界）。
            var workingBody = bodyLines
            var plate = measurePlate(bodyMode, cardW, cardH, titleLines.size, titleHeight, bodyBudgetPx, workingBody.size)
            var commands = buildCommands(bodyMode, plate, title, footerText, workingBody)
            var placement: WatermarkPlacement? = if (watermark.enabled) {
                placement(watermark, input, cardW, cardH, plate, workingBody.size, footerText)
            } else {
                null
            }
            while (
                placement is WatermarkPlacement.Signature &&
                placement.guard.needsTrimBody &&
                workingBody.size > 1
            ) {
                workingBody = workingBody.dropLast(1)
                plate = measurePlate(bodyMode, cardW, cardH, titleLines.size, titleHeight, bodyBudgetPx, workingBody.size)
                commands = buildCommands(bodyMode, plate, title, footerText, workingBody)
                placement = placement(watermark, input, cardW, cardH, plate, workingBody.size, footerText)
            }
            ShareCardFrame(
                task = task,
                pageIndex = index,
                pageCount = pageCount,
                plate = plate,
                commands = commands,
                bodyMode = bodyMode,
                bodyLines = workingBody,
                watermark = placement,
            )
        }
    }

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
     * 竖排版式丈量：正文带高取整列预算高（不按列数 × 行高叠高），列宽 / 列距由渲染层按列序排布。
     * 书名带 / 出处带高与横排同一套内核常量口径。
     */
    private fun verticalPlate(
        cardW: Int,
        cardH: Int,
        titleLines: Int,
        titleHeight: Int,
        bodyBudgetPx: Int,
    ): CardPlate {
        val bodyTop = PADDING_PX + titleHeight + CardPlates.SECTION_GAP_PX
        return CardPlate(
            widthPx = cardW,
            heightPx = cardH,
            paddingPx = PADDING_PX,
            titleBand = BandMeasure(titleLines, titleHeight),
            bodyBand = BandMeasure(0, bodyBudgetPx),
            footerBand = BandMeasure(1, CardPlates.FOOTER_LINE_PX),
            bodyTopPx = bodyTop,
            footerTopPx = bodyTop + bodyBudgetPx,
        )
    }

    /**
     * 竖排指令装配：底色 + 书名横排带 + 出处分隔线 / 落款；正文列不在指令里落位，
     * 由渲染层按 [WrappedLine] 列序自右向左逐字下排（列高预算见 [verticalPlate]）。
     */
    private fun verticalCommands(
        plate: CardPlate,
        title: String,
        footer: String,
    ): List<DrawCommand> {
        val cmds = mutableListOf<DrawCommand>()
        cmds += DrawCommand.DrawRect(0, 0, plate.widthPx, plate.heightPx, CardCommandBuilder.COLOR_PAPER)
        if (title.isNotEmpty()) {
            cmds += DrawCommand.DrawText(
                plate.paddingPx, plate.paddingPx, title,
                CardCommandBuilder.COLOR_INK, CardCommandBuilder.TITLE_SIZE_PX, TextAlign.Start,
            )
        }
        if (footer.isNotEmpty()) {
            cmds += DrawCommand.DrawLine(
                plate.paddingPx, plate.footerTopPx,
                plate.widthPx - plate.paddingPx, plate.footerTopPx,
                CardCommandBuilder.COLOR_GOLD, 1,
            )
            cmds += DrawCommand.DrawText(
                plate.paddingPx, plate.footerTopPx + 4, footer,
                CardCommandBuilder.COLOR_MUTED, CardCommandBuilder.FOOTER_SIZE_PX, TextAlign.Start,
            )
        }
        return cmds
    }

    /**
     * 版式丈量分发：横排按正文段数走内核 [CardPlates.measure]，竖排走 [verticalPlate]；
     * 减行重算时复用同一口径，不在两条支线外另造一套像素规格。
     */
    private fun measurePlate(
        bodyMode: WrapMode,
        cardW: Int,
        cardH: Int,
        titleLines: Int,
        titleHeight: Int,
        bodyBudgetPx: Int,
        bodyCount: Int,
    ): CardPlate = if (bodyMode == WrapMode.Vertical) {
        verticalPlate(cardW, cardH, titleLines, titleHeight, bodyBudgetPx)
    } else {
        CardPlates.measure(
            widthPx = cardW,
            heightPx = cardH,
            paddingPx = PADDING_PX,
            titleLines = titleLines,
            bodyLines = bodyCount,
            footerLines = 1,
        )
    }

    /** 指令装配分发：横排带正文段走 [CardCommandBuilder.build]，竖排正文列交渲染层下排。 */
    private fun buildCommands(
        bodyMode: WrapMode,
        plate: CardPlate,
        title: String,
        footer: String,
        bodyLines: List<WrappedLine>,
    ): List<DrawCommand> = if (bodyMode == WrapMode.Vertical) {
        verticalCommands(plate, title, footer)
    } else {
        CardCommandBuilder.build(
            plate = plate,
            title = title,
            bodyLines = bodyLines,
            footer = footer,
        )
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
                // X54 斜纹长文案折行：按格宽（格内双边内缩后的可用宽）折算字宽单位切行，
                // 渲染层格内逐行居中；不把长文案压成单行画出格界压到邻格 / 正文。
                val tileAvailablePx = (lattice.pitchXPx - TILE_CELL_INSET_PX * 2).coerceAtLeast(TILE_TEXT_FONT_PX)
                val tileLines = TextWrap.wrap(
                    text = stampText,
                    capacityUnits = tileAvailablePx / TILE_TEXT_FONT_PX.toFloat(),
                    indentFirst = false,
                    mode = WrapMode.Horizontal,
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
                val fit = WatermarkFits.fit(
                    text = footerText,
                    fontSizePx = SIGN_FONT_PX,
                    availableWidthPx = plate.innerWidthPx,
                    minFontSizePx = STAMP_MIN_FONT_PX,
                )
                val band = SignatureLayouts.arrange(
                    canvasWidthPx = cardW,
                    canvasHeightPx = cardH,
                    textWidthPx = fit.estimatedWidthPx,
                    fontSizePx = SIGN_FONT_PX,
                    paddingPx = plate.paddingPx,
                    align = SignatureAlign.BOTTOM_RIGHT,
                )
                // 正文最后一行矩形：顶边 = 正文顶边 + (行数−1)×单行高。
                val bodyLastLine = BodyLineBox(
                    x = plate.paddingPx,
                    y = plate.bodyTopPx + (bodyLineCount - 1) * CardPlates.BODY_LINE_PX,
                    width = plate.innerWidthPx,
                    height = CardPlates.BODY_LINE_PX,
                )
                val guard = SignatureGuards.guard(bodyLastLine, band, cardH)
                WatermarkPlacement.Signature(
                    band = guard.adjustedBand,
                    fit = fit,
                    guard = guard,
                    opacity = opacity,
                    text = footerText,
                )
            }
        }
    }

    /** 空串回落：文案为 null 或空白时取备选值。 */
    private inline fun String?.ifNullOrEmpty(fallback: () -> String): String =
        if (this.isNullOrEmpty()) fallback() else this
}
