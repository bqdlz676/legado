package io.legado.app.core.a2.kwicwin2

/**
 * 词元切分辅助件：按空白把原文切成连续非空白词元，记录字符偏移。
 *
 * 纯扫描、无正则、无三方库；空白判定用 [Char.isWhitespace]，词元整体取用，
 * 不在代理对（emoji / 生僻字扩展区）中间切开。
 */
object Tokenizer2 {

    /** 切词：连续非空白字符成一个词元；空白运行整体跳过。空串 / 纯空白返回空表。 */
    fun splitWords(text: String): List<WinToken2> {
        val out = ArrayList<WinToken2>()
        var i = 0
        val len = text.length
        while (i < len) {
            if (text[i].isWhitespace()) {
                i++
                continue
            }
            val start = i
            while (i < len && !text[i].isWhitespace()) i++
            out.add(WinToken2(out.size, text.substring(start, i), start, i))
        }
        return out
    }
}
