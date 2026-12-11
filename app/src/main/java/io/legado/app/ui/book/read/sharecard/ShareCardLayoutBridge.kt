package io.legado.app.ui.book.read.sharecard

import io.legado.app.core.compute.card.CardCommandBuilder
import io.legado.app.core.compute.card.CardCrop
import io.legado.app.core.compute.card.CardPlates
import io.legado.app.core.compute.card.CardPreset
import io.legado.app.core.compute.card.ExportPlanner
import io.legado.app.core.compute.card.ExportSource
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

        return pages.mapIndexed { index, bodyLines ->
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
                WatermarkPlacement.Tiled(
                    lattice = lattice,
                    angle = angle,
                    kept = skip.kept,
                    count = count,
                    trace = trace,
                    opacity = opacity,
                    text = stampText,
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
