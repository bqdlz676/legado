package io.legado.app.core.a2.attrs2

/**
 * 引号与转义辅助件（纯函数，不持状态）。
 *
 * 口径：成对双 / 单引号包裹的值在内部做反斜杠转义还原；可识别
 * `\"` `\'` `\\` `\n` `\t`；未知转义序列按字面保留反斜杠与字符并记 ASSUMED。
 * 本件只做字面量还原，键值切分归 [AttrsParser2]。
 */
object QuoteEscape2 {

    /**
     * 解码引号内部文本。
     *
     * @return 解码后文本与兜底标记；出现未知转义序列时整体记 ASSUMED。
     */
    fun decodeQuotedInner(inner: String): Pair<String, Attrs2Mark2> {
        val out = StringBuilder(inner.length)
        var assumed = false
        var i = 0
        while (i < inner.length) {
            val ch = inner[i]
            if (ch == '\\' && i + 1 < inner.length) {
                val next = inner[i + 1]
                when (next) {
                    '"' -> out.append('"')
                    '\'' -> out.append('\'')
                    '\\' -> out.append('\\')
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    else -> {
                        // 未知转义：不吞反斜杠，原样留痕。
                        assumed = true
                        out.append('\\')
                        out.append(next)
                    }
                }
                i += 2
            } else {
                out.append(ch)
                i++
            }
        }
        return out.toString() to if (assumed) Attrs2Mark2.ASSUMED else Attrs2Mark2.PLAIN
    }

    /** 空值判定：值串为空即记空值（纯空白未做 trim，避免吞掉显式空格）。 */
    fun isEmptyValue(value: String): Boolean = value.isEmpty()
}
