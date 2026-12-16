package io.legado.app.ui.book.read.sharecard

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import io.legado.app.core.compute.card.CardCommandBuilder
import io.legado.app.core.compute.card.CardPlate
import io.legado.app.core.compute.card.DrawCommand
import io.legado.app.core.compute.card.ShareCardPalette
import io.legado.app.core.compute.card.TextAlign
import io.legado.app.core.compute.card.watermark.mark.WatermarkBox
import io.legado.app.ui.book.read.ink.InkFonts
import kotlin.math.min

/**
 * 书摘分享卡 · 离屏位图渲染器（X44）。
 *
 * 为什么离屏而不是屏幕截图：分享卡要落盘成真实图片文件，屏幕截图受视口尺寸 / 遮罩 / 滚动
 * 偏移影响，截出来的卡会缺边或带壳；本件在离屏 [Bitmap] 上按内核契约指令逐笔落笔，
 * 渲染与屏幕互不依赖，导出即所见。
 *
 * 图层顺序（自下而上）：绢帛底 → 绢丝纤维 → 暖金辉光 → 暖金描边 → 正文指令 → 水印叠层。
 * 颜色 / 字号 / 行高口径全部取内核 `CardCommandBuilder` 常量，本件不自拟色板。
 */
object ShareCardRenderer {

    /** 描边圆角半径（px）。 */
    private const val BORDER_RADIUS: Float = 28f

    /** 外描边距卡边（px）；内描边为其再内 10px。 */
    private const val BORDER_INSET: Float = 20f

    /** 绢丝纤维纵向间距（px）；横向间距为其 9/7。 */
    private const val FIBER_STEP_X: Int = 7
    private const val FIBER_STEP_Y: Int = 9

    /** 水印斜纹文案在格内的字号（px）；格距由内核网格预算给定，足够容纳短印文。 */
    private const val TILE_TEXT_FONT_PX: Int = 18

    /** 斜纹格内上下左右内边距（px）：与桥接件折行口径同值，印文不贴格边线。 */
    private const val TILE_CELL_PAD_PX: Int = 10

    /** 斜纹格内行高系数：字号 × 系数，多行之间留呼吸，不叠字。 */
    private const val TILE_LINE_HEIGHT_FACTOR: Float = 1.25f

    /**
     * 把一帧离屏渲染成位图。
     *
     * @param frame 内核契约装配的帧；版式 / 指令 / 水印落点齐备；背景档决定底色与整组配色。
     * @return ARGB_8888 位图；尺寸取自帧版式，绝不按屏幕视口缩放。
     */
    fun render(frame: ShareCardFrame): Bitmap {
        val w = frame.plate.widthPx
        val h = frame.plate.heightPx
        val palette = CardCommandBuilder.palette(frame.background)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val kit = PaintKit()

        // 背景档底色（内核配色映射满卡面填充；暗色 / 护眼 / 宣纸各取本档底色）。
        canvas.drawColor(palette.bg.toArgb())
        drawSilkFibers(canvas, kit, w, h, palette)
        drawGoldGlow(canvas, kit, w, h, palette)
        drawGoldBorder(canvas, kit, w, h, palette)

        frame.commands.forEach { command ->
            drawCommand(canvas, kit, command, frame.plate, palette)
        }

        frame.watermark?.let { placement ->
            drawWatermark(canvas, kit, placement, palette)
        }
        return bitmap
    }

    // ── 底色 / 纤维 / 辉光 / 描边 ──────────────────────────────────────────

    /** 绢丝纤维：极淡暖金经纬线，确定性疏密，不读随机源；宣纸档按强度倍率加密经纬近似宣纸肌理。 */
    private fun drawSilkFibers(canvas: Canvas, kit: PaintKit, w: Int, h: Int, palette: ShareCardPalette) {
        val gold = palette.gold
        val stepX = (FIBER_STEP_X / palette.textureStrength).toInt().coerceAtLeast(2)
        val stepY = (FIBER_STEP_Y / palette.textureStrength).toInt().coerceAtLeast(2)
        var x = 6
        while (x < w) {
            val alpha = (0.028f + fiberHash(x) * 0.012f)
            kit.fiber.color = gold.withAlpha(alpha)
            canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h.toFloat(), kit.fiber)
            x += stepX
        }
        var y = 6
        while (y < h) {
            val alpha = (0.018f + fiberHash(y) * 0.010f)
            kit.fiber.color = gold.withAlpha(alpha)
            canvas.drawLine(0f, y.toFloat(), w.toFloat(), y.toFloat(), kit.fiber)
            y += stepY
        }
    }

    /** 顶部暖金辉光：自上而下暖金微光浮在底上，只增氛围不压正文；不透明度取内核 0.05 单源常量。 */
    private fun drawGoldGlow(canvas: Canvas, kit: PaintKit, w: Int, h: Int, palette: ShareCardPalette) {
        val gold = palette.gold.toRgb()
        val shader = LinearGradient(
            0f, 0f, 0f, h * 0.45f,
            Color.argb((CardCommandBuilder.GOLD_GLOW_ALPHA * 255).toInt(), gold.first, gold.second, gold.third),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        kit.glow.shader = shader
        canvas.drawRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), kit.glow)
    }

    /** 暖金描边：外描边 3px 实金，内描边 1px 淡金收口，留出绢帛呼吸边；金饰取本档配色。 */
    private fun drawGoldBorder(canvas: Canvas, kit: PaintKit, w: Int, h: Int, palette: ShareCardPalette) {
        val outer = RectF(BORDER_INSET, BORDER_INSET, w - BORDER_INSET, h - BORDER_INSET)
        kit.stroke.color = palette.gold.toArgb()
        kit.stroke.strokeWidth = 3f
        canvas.drawRoundRect(outer, BORDER_RADIUS, BORDER_RADIUS, kit.stroke)

        val inner = RectF(
            BORDER_INSET + 10f, BORDER_INSET + 10f,
            w - BORDER_INSET - 10f, h - BORDER_INSET - 10f,
        )
        kit.stroke.color = palette.gold.withAlpha(0.45f)
        kit.stroke.strokeWidth = 1f
        canvas.drawRoundRect(inner, BORDER_RADIUS - 8f, BORDER_RADIUS - 8f, kit.stroke)
    }

    // ── 中性指令落笔 ──────────────────────────────────────────────────────

    private fun drawCommand(
        canvas: Canvas,
        kit: PaintKit,
        command: DrawCommand,
        plate: CardPlate,
        palette: ShareCardPalette,
    ) {
        when (command) {
            is DrawCommand.DrawRect -> {
                kit.fill.color = CardCommandBuilder.resolveTextColor(command.color, palette).toArgb()
                canvas.drawRect(
                    RectF(command.x.toFloat(), command.y.toFloat(),
                        (command.x + command.width).toFloat(), (command.y + command.height).toFloat()),
                    kit.fill,
                )
            }

            is DrawCommand.DrawLine -> {
                kit.stroke.color = CardCommandBuilder.resolveTextColor(command.color, palette).toArgb()
                kit.stroke.strokeWidth = command.strokePx.coerceAtLeast(1).toFloat()
                canvas.drawLine(command.x1.toFloat(), command.y1.toFloat(),
                    command.x2.toFloat(), command.y2.toFloat(), kit.stroke)
            }

            is DrawCommand.DrawText -> drawText(canvas, kit, command, plate, palette)
        }
    }

    /**
     * 文本落笔：y 为文本顶边（内核口径），基线由字体 ascent 换算；对齐按指令锚点归位。
     * 文字色按当前背景档映射（暗色档亮墨，浅色档墨色）。
     * 溢出守卫：以 Paint 实测行宽为准，超出版心宽的行按宽省略号收口，不新增行高、不画出界。
     */
    private fun drawText(
        canvas: Canvas,
        kit: PaintKit,
        command: DrawCommand.DrawText,
        plate: CardPlate,
        palette: ShareCardPalette,
    ) {
        val paint = kit.text
        val isTitle = command.sizePx >= CardCommandBuilder.TITLE_SIZE_PX
        paint.typeface = if (isTitle) InkFonts.viewTypefaceBold else InkFonts.viewTypeface
        paint.textSize = command.sizePx.coerceAtLeast(1).toFloat()
        paint.color = CardCommandBuilder.resolveTextColor(command.color, palette).toArgb()

        val innerLeft = plate.paddingPx
        val innerRight = plate.widthPx - plate.paddingPx
        val maxWidth = plate.innerWidthPx

        val line = ellipsizeToWidth(command.text, paint, maxWidth)
        val lineWidth = paint.measureText(line)
        val x = when (command.align) {
            TextAlign.Center -> (plate.widthPx - lineWidth) / 2f
            TextAlign.End -> innerRight - lineWidth
            TextAlign.Start -> command.x.coerceIn(innerLeft, innerRight).toFloat()
        }
        val baseline = command.y + (-paint.fontMetrics.ascent)
        canvas.drawText(line, x, baseline, paint)
    }

    /** 超宽省略号收口：整串实测超宽时贪心取到宽度内，末位补内核省略号；放不下则退单字。 */
    private fun ellipsizeToWidth(text: String, paint: Paint, maxWidth: Int): String {
        if (text.isEmpty()) return text
        if (paint.measureText(text) <= maxWidth) return text
        val ellipsis = CardCropEllipsis
        val ellipsisW = paint.measureText(ellipsis)
        val sb = StringBuilder()
        var width = 0f
        for (ch in text) {
            val chW = paint.measureText(ch.toString())
            if (width + chW + ellipsisW > maxWidth) break
            sb.append(ch)
            width += chW
        }
        if (sb.isEmpty()) return text.take(1)
        return sb.toString() + ellipsis
    }

    // ── 水印叠层 ──────────────────────────────────────────────────────────

    private fun drawWatermark(
        canvas: Canvas,
        kit: PaintKit,
        placement: WatermarkPlacement,
        palette: ShareCardPalette,
    ) {
        when (placement) {
            is WatermarkPlacement.Corner -> drawCorner(canvas, kit, placement, palette)
            is WatermarkPlacement.Tiled -> drawTiled(canvas, kit, placement, palette)
            is WatermarkPlacement.Signature -> drawSignature(canvas, kit, placement, palette)
        }
    }

    /** 角标小印：贴角落点，字号取内核拟合值；淡金压在正文与底之上。 */
    private fun drawCorner(
        canvas: Canvas,
        kit: PaintKit,
        placement: WatermarkPlacement.Corner,
        palette: ShareCardPalette,
    ) {
        val box = placement.box
        val fit = placement.fit
        val paint = kit.watermark
        paint.textSize = fit.fontSizePx.coerceAtLeast(1).toFloat()
        paint.typeface = InkFonts.viewTypeface
        paint.color = palette.gold.withAlpha(placement.opacity)
        val width = paint.measureText(placement.text)
        val baseline = when (box.anchor) {
            WatermarkBox.Anchor.TOP_LEFT, WatermarkBox.Anchor.TOP_RIGHT ->
                (box.y + fit.fontSizePx).toFloat()
            WatermarkBox.Anchor.BOTTOM_LEFT, WatermarkBox.Anchor.BOTTOM_RIGHT ->
                box.bottomPx - fit.fontSizePx * 0.2f
        }
        val x = when (box.anchor) {
            WatermarkBox.Anchor.TOP_LEFT, WatermarkBox.Anchor.BOTTOM_LEFT -> box.x.toFloat()
            WatermarkBox.Anchor.TOP_RIGHT, WatermarkBox.Anchor.BOTTOM_RIGHT -> box.rightPx - width
        }
        canvas.drawText(placement.text, x, baseline, paint)
    }

    /** 整幅斜纹：格内印文按内核固定档角旋转；署名条相交格已由内核剔除，不再叠画。 */
    private fun drawTiled(
        canvas: Canvas,
        kit: PaintKit,
        placement: WatermarkPlacement.Tiled,
        palette: ShareCardPalette,
    ) {
        val paint = kit.watermark
        paint.textSize = TILE_TEXT_FONT_PX.toFloat()
        paint.typeface = InkFonts.viewTypeface
        paint.color = palette.gold.withAlpha(placement.opacity)
        val angle = placement.angle.degrees.toFloat()
        val lineHeight = TILE_TEXT_FONT_PX * TILE_LINE_HEIGHT_FACTOR
        // 格内折行序列由桥接件按格宽切好；空序列兜底单行原文，保持旧短印文路径。
        val sourceLines = placement.lines.ifEmpty { listOf(placement.text) }
        placement.kept.forEach { cell ->
            val cx = cell.x + cell.width / 2f
            val cy = cell.y + cell.height / 2f
            val innerW = (cell.width - TILE_CELL_PAD_PX * 2).coerceAtLeast(1)
            val innerH = (cell.height - TILE_CELL_PAD_PX * 2).coerceAtLeast(1)
            // 格高裁行：只画格内放得下的行，超出行数整行不画（不缩字硬塞、不压字、不出格）。
            val maxLines = (innerH / lineHeight).toInt().coerceAtLeast(1)
            val lines = if (sourceLines.size > maxLines) sourceLines.take(maxLines) else sourceLines
            val totalH = lines.size * lineHeight
            var y = cy - totalH / 2f + TILE_TEXT_FONT_PX * 0.35f
            canvas.save()
            canvas.rotate(angle, cx, cy)
            lines.forEach { rawLine ->
                // 格宽超宽守卫：末格偏窄时按宽贪心取字 + 省略号，不画出格边。
                val line = ellipsizeToWidth(rawLine, paint, innerW)
                val width = paint.measureText(line)
                canvas.drawText(line, cx - width / 2f, y, paint)
                y += lineHeight
            }
            canvas.restore()
        }
    }

    /** 底部署名条：条位经内核守卫下移收口；对齐按署名档归位；次阶墨取本档配色。 */
    private fun drawSignature(
        canvas: Canvas,
        kit: PaintKit,
        placement: WatermarkPlacement.Signature,
        palette: ShareCardPalette,
    ) {
        val band = placement.band
        val fit = placement.fit
        val paint = kit.watermark
        paint.textSize = fit.fontSizePx.coerceAtLeast(1).toFloat()
        paint.typeface = InkFonts.viewTypeface
        paint.color = palette.muted.withAlpha(min(1f, placement.opacity + 0.25f))
        val width = paint.measureText(placement.text)
        val x = when (band.align) {
            io.legado.app.core.compute.card.watermark.sign.SignatureAlign.CENTER ->
                band.x + (band.width - width) / 2f
            io.legado.app.core.compute.card.watermark.sign.SignatureAlign.BOTTOM_RIGHT ->
                band.rightPx - width
        }
        val baseline = band.y + fit.fontSizePx * 0.78f
        canvas.drawText(placement.text, x, baseline, paint)
    }

    // ── 颜色 / 杂项 ──────────────────────────────────────────────────────

    /** 指令省略号：与内核 `CardCrop.ELLIPSIS` 同口径单字符。 */
    private val CardCropEllipsis: String = "…"

    /** 确定性纤维疏密：由坐标散列出 0..1 系数，不读设备熵。 */
    private fun fiberHash(seed: Int): Float {
        var h = seed.toUInt() * 2654435761u
        h = h xor (h shr 13)
        return (h % 100u).toFloat() / 100f
    }

    /** 一组复用画笔：逐帧新建，避免并发两次导出串色；帧内只改颜色 / 线宽 / 字号。 */
    private class PaintKit {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val fiber = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        val watermark = Paint(Paint.ANTI_ALIAS_FLAG)
    }
}

/** 0xAARRGGBB Long → 平台 Int 色值（掩码去符号位）。 */
private fun Long.toArgb(): Int = (this and 0xFFFFFFFFL).toInt()

/** 不透明度 0..1 叠加到 Long 色值的 RGB 上，返回平台 Int 色值（Paint.color 入参）。 */
private fun Long.withAlpha(alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
    val rgb = this and 0x00FFFFFFL
    return ((a.toLong() shl 24) or rgb).toInt()
}

/** Long 色值拆成 RGB 三元组，供渐变构造取用。 */
private fun Long.toRgb(): Triple<Int, Int, Int> {
    val c = (this and 0xFFFFFFFFL).toInt()
    return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
}
