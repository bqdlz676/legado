package io.legado.app.core.covercolor.pick

/**
 * 文字对比色选择器：按背景相对亮度决定纯黑或纯白文字，保证正文可读。
 * 适用条件：纯 JVM；使用 Rec.709 亮度，阈值 0.5，亮底黑字、暗底白字。
 */
object ContrastPicker {

    /** 返回背景上应使用的文字色：亮底回 0xFF000000，暗底回 0xFFFFFFFF。 */
    fun textOn(bg: Int): Int {
        val r = ((bg ushr 16) and 0xFF) / 255f
        val g = ((bg ushr 8) and 0xFF) / 255f
        val b = (bg and 0xFF) / 255f
        val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return if (luminance > 0.5f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    }
}
