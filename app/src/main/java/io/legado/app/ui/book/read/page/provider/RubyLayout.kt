package io.legado.app.ui.book.read.page.provider

import android.text.Spanned
import io.legado.app.help.TextViewTagHandler.RubySpan
import io.legado.app.utils.spToPx

/**
 * 注音（ruby 上标）在遗留 View 排版引擎里的几何口径。
 *
 * 〔档位依据〕与 core  AnnotationRubyLayout / ui2 RubyText 同档：注音小字号约为正文
 * 0.55 倍（10sp / 18sp），行高留 1.2 倍余量，可读下限 8sp；注音不放大到超过正文。
 * 本件只出字号 / 行高补偿 / 行内是否含注音三类决策，不持有 Paint 与皮肤取色。
 */
internal object RubyLayout {

    /** 注音字号相对正文比例（设计档 10 / 18）。 */
    const val RUBY_RATIO: Float = 0.55f

    /** 超宽压缩下限比例：低于此值笔画粘连，改走截断兜底，不再压。 */
    const val MIN_RUBY_RATIO: Float = 0.5f

    /** 注音可读字号下限（sp），与 ui2 resolveRubySizeSp 同口径。 */
    const val MIN_RUBY_SP: Float = 8f

    /** 注音行高倍数：上标与正文之间留余量，避免压字。 */
    const val RUBY_LINE_HEIGHT: Float = 1.2f

    /** 注音基线相对正文基线的抬升倍数（按注音字号计）。 */
    const val RUBY_LIFT_RATIO: Float = 1.0f

    /** 注音字号（px）：正文比例折算，封顶正文大小，托底 8sp。 */
    fun rubySizePx(bodySizePx: Float): Float =
        (bodySizePx * RUBY_RATIO).coerceAtMost(bodySizePx)
            .coerceAtLeast(MIN_RUBY_SP.spToPx())

    /** 注音层预留高度（px）：仅在本行含注音时由排版分支叠加到行高。 */
    fun layerHeightPx(bodySizePx: Float): Float = rubySizePx(bodySizePx) * RUBY_LINE_HEIGHT

    /** 本行原文区间是否挂有注音标记；空区间回落 false。 */
    fun lineHasRuby(spanned: Spanned, lineStart: Int, lineEnd: Int): Boolean {
        if (lineEnd <= lineStart) return false
        for (index in lineStart until lineEnd) {
            if (spanned.getSpans(index, index + 1, RubySpan::class.java).isNotEmpty()) {
                return true
            }
        }
        return false
    }
}
