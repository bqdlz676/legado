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
import io.legado.app.core.compute.card.CardPlates
import io.legado.app.core.compute.card.DrawCommand
import io.legado.app.core.compute.card.TextAlign
import io.legado.app.core.compute.card.WrapMode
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

    /** 竖排相邻列列间距（px）：与桥接件列距同口径，列厚 = 正文 1 em。 */
    private const val COL_GAP_PX: Int = 8

    /**
     * 把一帧离屏渲染成位图。
     *
     * @param frame 内核契约装配的帧；版式 / 指令 / 水印落点齐备。
     * @return ARGB_8888 位图；尺寸取自帧版式，绝不按屏幕视口缩放。
     */
    fun render(frame: ShareCardFrame): Bitmap {
        val w = frame.plate.widthPx
        val h = frame.plate.heightPx
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val kit = PaintKit()

        // 绢帛底色（内核 COLOR_PAPER 满卡面填充）。
        canvas.drawColor(CardCommandBuilder.COLOR_PAPER.toArgb())
        drawSilkFibers(canvas, kit, w, h)
        drawGoldGlow(canvas, kit, w, h)
        drawGoldBorder(canvas, kit, w, h)

        frame.commands.forEach { command ->
            drawCommand(canvas, kit, command, frame.plate)
        }

        // 竖排正文列：指令层只落书名 / 出处带，正文列由本层按列序自右向左逐字下排。
        if (frame.bodyMode == WrapMode.Vertical) {
            drawVerticalBody(canvas, kit, frame)
        }

        frame.watermark?.let { placement ->
            drawWatermark(canvas, kit, placement)
        }
        return bitmap
    }

    // ── 底色 / 纤维 / 辉光 / 描边 ──────────────────────────────────────────

    /** 绢丝纤维：极淡暖金经纬线，确定性疏密，不读随机源。 */
    private fun drawSilkFibers(canvas: Canvas, kit: PaintKit, w: Int, h: Int) {
        val gold = CardCommandBuilder.COLOR_GOLD
        var x = 6
        while (x < w) {
            val alpha = (0.028f + fiberHash(x) * 0.012f)
            kit.fiber.color = gold.withAlpha(alpha)
            canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h.toFloat(), kit.fiber)
            x += FIBER_STEP_X
        }
        var y = 6
        while (y < h) {
            val alpha = (0.018f + fiberHash(y) * 0.010f)
            kit.fiber.color = gold.withAlpha(alpha)
            canvas.drawLine(0f, y.toFloat(), w.toFloat(), y.toFloat(), kit.fiber)
            y += FIBER_STEP_Y
        }
    }

    /** 顶部暖金辉光：自上而下暖金微光浮在绢底，只增氛围不压正文。 */
    private fun drawGoldGlow(canvas: Canvas, kit: PaintKit, w: Int, h: Int) {
        val gold = CardCommandBuilder.COLOR_GOLD.toRgb()
        val shader = LinearGradient(
            0f, 0f, 0f, h * 0.45f,
            Color.argb((0.10f * 255).toInt(), gold.first, gold.second, gold.third),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
        kit.glow.shader = shader
        canvas.drawRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), kit.glow)
    }

    /** 暖金描边：外描边 3px 实金，内描边 1px 淡金收口，留出绢帛呼吸边。 */
    private fun drawGoldBorder(canvas: Canvas, kit: PaintKit, w: Int, h: Int) {
        val outer = RectF(BORDER_INSET, BORDER_INSET, w - BORDER_INSET, h - BORDER_INSET)
        kit.stroke.color = CardCommandBuilder.COLOR_GOLD.toArgb()
        kit.stroke.strokeWidth = 3f
        canvas.drawRoundRect(outer, BORDER_RADIUS, BORDER_RADIUS, kit.stroke)

        val inner = RectF(
            BORDER_INSET + 10f, BORDER_INSET + 10f,
            w - BORDER_INSET - 10f, h - BORDER_INSET - 10f,
        )
        kit.stroke.color = CardCommandBuilder.COLOR_GOLD.withAlpha(0.45f)
        kit.stroke.strokeWidth = 1f
        canvas.drawRoundRect(inner, BORDER_RADIUS - 8f, BORDER_RADIUS - 8f, kit.stroke)
    }

    // ── 中性指令落笔 ──────────────────────────────────────────────────────

    private fun drawCommand(canvas: Canvas, kit: PaintKit, command: DrawCommand, plate: CardPlate) {
        when (command) {
            is DrawCommand.DrawRect -> {
                kit.fill.color = command.color.toArgb()
                canvas.drawRect(
                    RectF(command.x.toFloat(), command.y.toFloat(),
                        (command.x + command.width).toFloat(), (command.y + command.height).toFloat()),
                    kit.fill,
                )
            }

            is DrawCommand.DrawLine -> {
                kit.stroke.color = command.color.toArgb()
                kit.stroke.strokeWidth = command.strokePx.coerceAtLeast(1).toFloat()
                canvas.drawLine(command.x1.toFloat(), command.y1.toFloat(),
                    command.x2.toFloat(), command.y2.toFloat(), kit.stroke)
            }

            is DrawCommand.DrawText -> drawText(canvas, kit, command, plate)
        }
    }

    /**
     * 文本落笔：y 为文本顶边（内核口径），基线由字体 ascent 换算；对齐按指令锚点归位。
     * 溢出守卫：以 Paint 实测行宽为准，超出版心宽的行按宽省略号收口，不新增行高、不画出界。
     */
    private fun drawText(canvas: Canvas, kit: PaintKit, command: DrawCommand.DrawText, plate: CardPlate) {
        val paint = kit.text
        val isTitle = command.sizePx >= CardCommandBuilder.TITLE_SIZE_PX
        paint.typeface = if (isTitle) InkFonts.viewTypefaceBold else InkFonts.viewTypeface
        paint.textSize = command.sizePx.coerceAtLeast(1).toFloat()
        paint.color = command.color.toArgb()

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

    /**
     * 竖排正文落位：每列一条 [WrappedLine]，列自右向左（列 0 最右），列内字自上而下逐字下排；
     * 列厚 = 正文 1 em，列距 [COL_GAP_PX]。列高已由桥接件按版心高预算折字容量，不在列内截字、
     * 不做行宽省略号收口；超长摘录由桥接件按列数分页到下一卡帧。
     */
    private fun drawVerticalBody(canvas: Canvas, kit: PaintKit, frame: ShareCardFrame) {
        val plate = frame.plate
        val paint = kit.text
        paint.typeface = InkFonts.viewTypeface
        paint.textSize = CardCommandBuilder.BODY_SIZE_PX.toFloat()
        paint.color = CardCommandBuilder.COLOR_INK.toArgb()

        val em = CardPlates.BODY_LINE_PX.toFloat()
        val gap = COL_GAP_PX.toFloat()
        val innerRight = plate.widthPx - plate.paddingPx
        frame.bodyLines.forEachIndexed { col, line ->
            if (line.text.isEmpty()) return@forEachIndexed
            val left = innerRight - (col + 1) * em - col * gap
            line.text.forEachIndexed { row, ch ->
                val y = plate.bodyTopPx + row * em
                val baseline = y + (-paint.fontMetrics.ascent)
                canvas.drawText(ch.toString(), left, baseline, paint)
            }
        }
    }

    // ── 水印叠层 ──────────────────────────────────────────────────────────

    private fun drawWatermark(canvas: Canvas, kit: PaintKit, placement: WatermarkPlacement) {
        when (placement) {
            is WatermarkPlacement.Corner -> drawCorner(canvas, kit, placement)
            is WatermarkPlacement.Tiled -> drawTiled(canvas, kit, placement)
            is WatermarkPlacement.Signature -> drawSignature(canvas, kit, placement)
        }
    }

    /** 角标小印：贴角落点，字号取内核拟合值；淡金压在正文与绢底之上。 */
    private fun drawCorner(canvas: Canvas, kit: PaintKit, placement: WatermarkPlacement.Corner) {
        val box = placement.box
        val fit = placement.fit
        val paint = kit.watermark
        paint.textSize = fit.fontSizePx.coerceAtLeast(1).toFloat()
        paint.typeface = InkFonts.viewTypeface
        paint.color = CardCommandBuilder.COLOR_GOLD.withAlpha(placement.opacity)
        val width = paint.measureText(placement.text)
        val baseline = when (box.anchor) {
            WatermarkBox.Anchor.TOP_LEFT, WatermarkBox.Anchor.TOP_RIGHT ->
                box.y + fit.fontSizePx
            WatermarkBox.Anchor.BOTTOM_LEFT, WatermarkBox.Anchor.BOTTOM_RIGHT ->
                box.bottomPx - fit.fontSizePx * 0.2f
        }
        val x = when (box.anchor) {
            WatermarkBox.Anchor.TOP_LEFT, WatermarkBox.Anchor.BOTTOM_LEFT -> box.x.toFloat()
            WatermarkBox.Anchor.TOP_RIGHT, WatermarkBox.Anchor.BOTTOM_RIGHT -> box.rightPx - width
        }
        canvas.drawText(placement.text, x, baseline, paint)
    }

    /**
     * 整幅斜纹：格内印文按内核固定档角旋转；署名条相交格已由内核剔除，不再叠画。
     *
     * X54 折行落笔：文案按格宽折成多行（见 [ShareCardLayoutBridge]），格内逐行水平居中、
     * 整组垂直居中；行高超出格高的行自末行裁掉，不画出格界压邻格 / 正文。折行序列为空时
     * 回落整串单行兜底，保证旧调用面不丢文案。
     */
    private fun drawTiled(canvas: Canvas, kit: PaintKit, placement: WatermarkPlacement.Tiled) {
        val paint = kit.watermark
        paint.textSize = TILE_TEXT_FONT_PX.toFloat()
        paint.typeface = InkFonts.viewTypeface
        paint.color = CardCommandBuilder.COLOR_GOLD.withAlpha(placement.opacity)
        val angle = placement.angle.degrees.toFloat()
        val lines = placement.lines.ifEmpty { listOf(placement.text) }
        val lineHeight = TILE_TEXT_FONT_PX * 1.2f
        placement.kept.forEach { cell ->
            val cx = cell.x + cell.width / 2f
            val cy = cell.y + cell.height / 2f
            // 格高裁行：容不下的行不画，只留格内放得下的前若干行。
            val maxLines = (cell.height / lineHeight).toInt().coerceAtLeast(1)
            val visible = lines.take(maxLines)
            val blockHeight = visible.size * lineHeight
            var lineTop = cy - blockHeight / 2f
            canvas.save()
            canvas.rotate(angle, cx, cy)
            visible.forEach { line ->
                val width = paint.measureText(line)
                val baseline = lineTop + (-paint.fontMetrics.ascent)
                canvas.drawText(line, cx - width / 2f, baseline, paint)
                lineTop += lineHeight
            }
            canvas.restore()
        }
    }

    /** 底部署名条：条位经内核守卫下移收口；对齐按署名档归位。 */
    private fun drawSignature(canvas: Canvas, kit: PaintKit, placement: WatermarkPlacement.Signature) {
        val band = placement.band
        val fit = placement.fit
        val paint = kit.watermark
        paint.textSize = fit.fontSizePx.coerceAtLeast(1).toFloat()
        paint.typeface = InkFonts.viewTypeface
        paint.color = CardCommandBuilder.COLOR_MUTED.withAlpha(min(1f, placement.opacity + 0.25f))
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
        h = h xor (h ushr 13)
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
    return (a shl 24 or rgb).toInt()
}

/** Long 色值拆成 RGB 三元组，供渐变构造取用。 */
private fun Long.toRgb(): Triple<Int, Int, Int> {
    val c = (this and 0xFFFFFFFFL).toInt()
    return Triple((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
}
