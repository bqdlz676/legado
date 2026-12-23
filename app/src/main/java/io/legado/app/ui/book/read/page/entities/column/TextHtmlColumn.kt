package io.legado.app.ui.book.read.page.entities.column

import android.graphics.Canvas
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.legado.app.help.TextViewTagHandler.Companion.HR_PLACE_CHAR
import io.legado.app.help.TextViewTagHandler.Companion.HR_PLACE_STR
import io.legado.app.help.HighlightStyle
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.HighlightDraw
import io.legado.app.ui.book.read.page.entities.TextLine
import io.legado.app.ui.book.read.page.entities.TextLine.Companion.emptyTextLine
import io.legado.app.ui.book.read.page.provider.ChapterProvider
import io.legado.app.ui.book.read.page.provider.RubyLayout
import io.legado.app.ui.components.ReaderColorPresetState
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.utils.spToPx

/**
 * 带html样式的文字列
 */
@Keep
data class TextHtmlColumn(
    override var start: Float,
    override var end: Float,
    override val charData: String,
    val mTextSize: Float,
    val mTextColor: Int?,
    val linkUrl: String?,
    /** 注音（ruby 上标）文本；null / 空白表示普通正文列，不画上标层。 */
    val rubyText: String? = null,
    /** 是否为本注音组首字列：一组注音只在首字列绘制，避免逐字重复上标。 */
    val rubyGroupHead: Boolean = false,
    /** 注音组右沿 px（与 start/end 同绝对坐标口径）；0 回落本列右沿。 */
    val rubyGroupEnd: Float = 0f,
) : TextBaseColumn {

    // Reflow must not inherit the previous line's added justification space.
    val nativeAdvance: Float = end - start

    override val positionLength: Int
        get() = if (charData == HR_PLACE_STR) HR_PLACE_CHAR.length else charData.length

    override var textLine: TextLine = emptyTextLine

    private val textPaint: TextPaint by lazy {
        TextPaint(ChapterProvider.contentPaint).apply {
            textSize = mTextSize
        }
    }

    // 注音小字画笔：复用正文画笔家族，字号 / 颜色在绘制时按注音档位与皮肤次阶色裁决。
    private val rubyPaint: TextPaint by lazy {
        TextPaint(textPaint).apply {
            isUnderlineText = false
            color = rubyTextColor()
        }
    }

    /** 注音取色：预设次阶色优先，缺省回落皮肤 textTertiary 槽并保留半透明档；不写死色值。 */
    private fun rubyTextColor(): Int = ReaderColorPresetState.mutedColor()
        ?: Color(SkinRegistry.default.palette.textTertiary)
            .copy(alpha = 0x80 / 255f).toArgb()

    override var selected: Boolean = false
        set(value) {
            if (field != value) {
                textLine.invalidate()
            }
            field = value
        }

    override var isReadAloud: Boolean = false
        set(value) {
            if (field != value) textLine.invalidate()
            field = value
        }

    override var isSearchResult: Boolean = false
        set(value) {
            if (field != value) {
                textLine.invalidate()
                if (value) {
                    textLine.searchResultColumnCount++
                } else {
                    textLine.searchResultColumnCount--
                }
            }
            field = value
        }

    override var highlightStyle: HighlightStyle? = null
        set(value) {
            val normalized = value?.normalized()
            if (field != normalized) {
                val beforeFill = field?.fill?.let { it != 0 } == true
                val afterFill = normalized?.fill?.let { it != 0 } == true
                if (!beforeFill && afterFill) textLine.fillColumnCount++
                else if (beforeFill && !afterFill) textLine.fillColumnCount--
                val before = field?.needsPerColumnDraw == true
                val after = normalized?.needsPerColumnDraw == true
                if (!before && after) textLine.styledColumnCount++
                else if (before && !after) textLine.styledColumnCount--
                field = normalized
                textLine.invalidate()
            }
        }

    override fun draw(view: ContentTextView, canvas: Canvas) {
        val y = textLine.lineBase - textLine.lineTop
        val style = highlightStyle
        val styleTextColor = style?.textColor ?: 0
        val textColor = when {
            isReadAloud || isSearchResult || linkUrl != null -> {
                ReadBookConfig.textAccentColor
            }

            styleTextColor != 0 -> styleTextColor
            else -> mTextColor ?: ReadBookConfig.textColor
        }
        textPaint.run {
            color = textColor
            isUnderlineText = linkUrl != null
        }
        val styledPaint = style?.takeIf {
            it.textColor != 0 || it.bold || it.italic || it.shadow != null ||
                it.resolvedFontPath.isNotEmpty() || it.changesTextMetrics
        }?.let { HighlightDraw.obtainTextPaint(textPaint, it, textColor, charData) }
        drawText(canvas, y, styledPaint ?: textPaint)
        if (rubyGroupHead && !rubyText.isNullOrBlank()) {
            drawRuby(canvas, y)
        }
        styledPaint?.let(HighlightDraw::recycleTextPaint)
        style?.takeIf { it.underline == null }?.emphasis?.let {
            HighlightDraw.drawEmphasis(
                canvas,
                start,
                end,
                textLine.height,
                if (it.color != 0) it.color else textColor
            )
        }
        if (selected) {
            canvas.drawRect(start, 0f, end, textLine.height, view.selectedPaint)
        }
    }

    private fun drawText(canvas: Canvas, y: Float, textPaint: android.graphics.Paint) {
        if (charData == HR_PLACE_STR) {
            canvas.drawRect(start, 0f, end, 3f, textPaint)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val letterSpacing = textPaint.letterSpacing * textPaint.textSize
            val letterSpacingHalf = letterSpacing * 0.5f
            canvas.drawText(charData, start + letterSpacingHalf, y, textPaint)
        } else {
            canvas.drawText(charData, start, y, textPaint)
        }
    }

    /**
     * 绘制注音上标：在基字组上方居中排拼音；字号取注音档位，颜色取皮肤次阶色。
     * 超宽先压到 0.5 倍正文下限，仍超则尾部省略号截断，不越界、不叠邻字。
     */
    private fun drawRuby(canvas: Canvas, baseY: Float) {
        val ruby = rubyText ?: return
        val bodySize = textPaint.textSize
        val paint = rubyPaint
        paint.color = rubyTextColor()
        var rubySize = RubyLayout.rubySizePx(bodySize)
        paint.textSize = rubySize
        val groupLeft = start
        val groupRight = if (rubyGroupEnd > start) rubyGroupEnd else end
        val groupWidth = (groupRight - groupLeft).coerceAtLeast(1f)
        var rubyWidth = paint.measureText(ruby)
        if (rubyWidth > groupWidth) {
            val minSize = (bodySize * RubyLayout.MIN_RUBY_RATIO)
                .coerceAtLeast(RubyLayout.MIN_RUBY_SP.spToPx())
                .coerceAtMost(bodySize)
            rubySize = (rubySize * groupWidth / rubyWidth).coerceIn(minSize, bodySize)
            paint.textSize = rubySize
            rubyWidth = paint.measureText(ruby)
            if (rubyWidth > groupWidth) {
                val clipped = TextUtils.ellipsize(
                    ruby, paint, groupWidth, TextUtils.TruncateAt.END
                ).toString()
                rubyWidth = paint.measureText(clipped)
                val clipX = groupLeft + (groupWidth - rubyWidth) / 2f
                val rubyY = baseY - rubySize * RubyLayout.RUBY_LIFT_RATIO
                canvas.drawText(clipped, clipX, rubyY, paint)
                return
            }
        }
        val x = groupLeft + (groupWidth - rubyWidth) / 2f
        val rubyY = baseY - rubySize * RubyLayout.RUBY_LIFT_RATIO
        canvas.drawText(ruby, x, rubyY, paint)
    }

}
