package io.legado.app.core.fontfallback.measure

// 宽度护栏：把估算宽度压到上限内；maxWidth<=0 视为未设置上限，原样返回，避免零宽误裁。
object WidthGuard {

    fun clamp(width: Float, maxWidth: Float): Float {
        // maxWidth<=0（含负数）是“不限制”的语义标记，不做 min，保留原始宽度与符号。
        if (maxWidth <= 0f) return width
        return minOf(width, maxWidth)
    }
}
