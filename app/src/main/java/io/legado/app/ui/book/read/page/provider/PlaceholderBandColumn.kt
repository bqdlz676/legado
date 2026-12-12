package io.legado.app.ui.book.read.page.provider

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.Keep
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextLine.Companion.emptyTextLine
import io.legado.app.ui.book.read.page.entities.column.BaseColumn
import io.legado.app.utils.dpToPx

/**
 * 纯绘制占位列（X92）。
 *
 * 文本流分离判据：
 *  - 只继承 [BaseColumn]，**不继承 TextBaseColumn**：不携带 `charData`、`positionLength` 恒为 0；
 *  - 不进段落条目：`recordParagraphLine` 的列分派只识别 TextBaseColumn / ImageColumn，
 *    本列落到默认分支被跳过，占位文案不会写成 ParagraphItem 文本；
 *  - 不进页文本串：行文本恒为单空格，占位文案只在 [draw] 时上屏，朗读（`getNeedReadAloud`）
 *    与章节检索（`getContent()` / 页 `text`）都读不到占位文案。
 *
 * 文案仅用于绘制，禁止回灌任何文本收集路径；点击 / 选区不响应本列。
 */
@Keep
internal class PlaceholderBandColumn(
    override var start: Float,
    override var end: Float,
    /** 可读占位文案：只用于绘制上屏，禁止进入朗读 / 检索文本流。 */
    val label: String,
    override var textLine: TextLine = emptyTextLine,
) : BaseColumn {

    override val positionLength: Int get() = 0

    override fun draw(view: ContentTextView, canvas: Canvas) {
        val height = textLine.height
        if (height <= 0f) return
        val band = RectF(start, 0f, end, height)
        val corner = height * 0.18f

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ReadBookConfig.textColor
            alpha = 18
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(band, corner, corner, fill)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ReadBookConfig.textColor
            alpha = 70
            style = Paint.Style.STROKE
            strokeWidth = 1f.dpToPx()
            pathEffect = DashPathEffect(floatArrayOf(6f.dpToPx(), 4f.dpToPx()), 0f)
        }
        canvas.drawRoundRect(band, corner, corner, border)

        if (label.isBlank()) return
        val textPaint = Paint(ChapterProvider.contentPaint).apply {
            color = ReadBookConfig.textColor
            alpha = 150
            textAlign = Paint.Align.CENTER
        }
        val maxWidth = (end - start) * 0.8f
        val shown = if (textPaint.measureText(label) <= maxWidth) {
            label
        } else {
            var cut = label
            while (cut.length > 1 && textPaint.measureText(cut + "…") > maxWidth) {
                cut = cut.dropLast(1)
            }
            cut + "…"
        }
        val baseline = textLine.lineBase - textLine.lineTop
        canvas.drawText(shown, (start + end) / 2f, baseline, textPaint)
    }

    override fun isTouch(x: Float): Boolean = false
}
