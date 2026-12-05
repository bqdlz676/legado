package io.legado.app.core.a2.ellips2

/**
 * 词切分辅助件：按空白把原文切成词元表，供词口径裁剪使用。
 *
 * 纯扫描、无正则、无三方库；与 kwicwin2 的词元偏移口径互不依赖，本包只取词面。
 */
object Words2 {

    /** 切词：连续非空白字符成一个词；空串 / 纯空白返回空表。 */
    fun splitWords(text: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        val len = text.length
        while (i < len) {
            if (text[i].isWhitespace()) {
                i++
                continue
            }
            val start = i
            while (i < len && !text[i].isWhitespace()) i++
            out.add(text.substring(start, i))
        }
        return out
    }

    /** 词数统计。 */
    fun wordCount(text: String): Int = splitWords(text).size
}
