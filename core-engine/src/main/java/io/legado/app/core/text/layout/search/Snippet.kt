package io.legado.app.core.text.layout.search

import kotlin.math.max
import kotlin.math.min

/** 片段结果：截取文本、片段内命中区间与各边界标记。 */
data class SnippetResult(
    val text: String,
    val hitStart: Int,
    val hitLen: Int,
    val clamped: Boolean,
    val emptyHit: Boolean,
    val ellipsisHead: Boolean,
    val ellipsisTail: Boolean,
    val invalid: Boolean,
    val assumed: Boolean,
)

object Snippet {

    /** 窗口下限：再短看不出上下文，判 invalid 并回落默认窗口。 */
    private const val MIN_WINDOW = 20
    private const val FALLBACK_WINDOW = 40

    fun snippet(text: String, hitOffset: Int, hitLen: Int, window: Int): SnippetResult {
        val invalid = window < MIN_WINDOW
        val win = if (invalid) FALLBACK_WINDOW else window

        val hitInvalid = hitLen <= 0 || hitOffset < 0 || hitOffset > text.length
        if (hitInvalid) {
            return SnippetResult(
                text = "", hitStart = 0, hitLen = 0,
                clamped = false, emptyHit = true,
                ellipsisHead = false, ellipsisTail = false,
                invalid = invalid, assumed = invalid,
            )
        }

        val half = win / 2
        var start = hitOffset - half
        var end = hitOffset + hitLen + half
        var clamped = false
        if (start < 0) {
            start = 0
            clamped = true
        }
        if (end > text.length) {
            end = text.length
            clamped = true
        }
        end = max(start, min(end, text.length))

        return SnippetResult(
            text = text.substring(start, end),
            hitStart = hitOffset - start,
            hitLen = hitLen,
            clamped = clamped,
            emptyHit = false,
            ellipsisHead = start > 0,
            ellipsisTail = end < text.length,
            invalid = invalid,
            assumed = invalid,
        )
    }
}
