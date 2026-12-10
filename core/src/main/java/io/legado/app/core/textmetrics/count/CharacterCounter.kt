package io.legado.app.core.textmetrics.count

/**
 * 字符计数：提供「可见字符」与「含空白字符」两种口径。
 * 纯 JVM 实现，不依赖平台字符类与文件 IO。
 */
object CharacterCounter {

    // 零宽/不可见字符：U+200B~U+200D 零宽、U+2060 字连接符、U+FEFF BOM；
    // 排版长度测量必须剔除，否则不可见字符会虚增字符数与行宽估算。
    private val zeroWidth = setOf('\u200B', '\u200C', '\u200D', '\u2060', '\uFEFF')

    /** 可见字符数：剔除所有空白字符与零宽字符；空白不计入排版长度。 */
    fun visible(text: String): Int {
        var n = 0
        for (ch in text) {
            if (ch.isWhitespace() || ch in zeroWidth) continue
            n++
        }
        return n
    }

    /** 含空白字符数：保留普通空白，仅剔除零宽字符；用于与原始输入长度对齐的口径。 */
    fun withSpace(text: String): Int {
        var n = 0
        for (ch in text) {
            if (ch in zeroWidth) continue
            n++
        }
        return n
    }
}
