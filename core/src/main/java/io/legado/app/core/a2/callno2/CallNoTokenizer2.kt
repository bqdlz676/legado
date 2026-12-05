package io.legado.app.core.a2.callno2

/** 分词结果：字母段 / 整数段 / 小数段 / 斜线 / 后缀 / 非法字符。 */
sealed class CallToken2 {
    /** 连续字母段。 */
    data class Letter(val value: String) : CallToken2()
    /** 连续数字段。 */
    data class IntSeg(val value: Int) : CallToken2()
    /** 小数点后的小数位串。 */
    data class FracSeg(val digits: String) : CallToken2()
    /** 著者号前斜线。 */
    object Slash : CallToken2()
    /** 卷次 / 分册后缀。 */
    data class Suffix(val value: String) : CallToken2()
    /** 非法字符及其在原串中的 0 基下标。 */
    data class Illegal(val index: Int, val ch: Char) : CallToken2()
}

/**
 * 索书号分词辅助件：全角归一与字符级切分。
 *
 * 为什么分词与排序分开：切分结果要同时供解析回执与比较器复用，
 * 规则只实现一次，避免排序路径再猜一遍字符类别。
 */
object CallNoTokenizer2 {

    /** 全角字母数字与全角点归一为半角；返回归一结果与是否发生钳制。 */
    fun normalize(raw: String): Pair<String, Boolean> {
        val out = StringBuilder(raw.length)
        var clamped = false
        for (ch in raw) {
            when {
                ch in '０'..'９' -> { out.append('0' + (ch - '０')); clamped = true }
                ch in 'Ａ'..'Ｚ' -> { out.append('A' + (ch - 'Ａ')); clamped = true }
                ch in 'ａ'..'ｚ' -> { out.append('a' + (ch - 'ａ')); clamped = true }
                ch == '．' -> { out.append('.'); clamped = true }
                else -> out.append(ch)
            }
        }
        return out.toString() to clamped
    }

    /** 把归一后的索书号切成有序词元；非法字符以 [CallToken2.Illegal] 留痕。 */
    fun tokenize(text: String): List<CallToken2> {
        val tokens = mutableListOf<CallToken2>()
        var i = 0
        val n = text.length
        while (i < n) {
            val ch = text[i]
            when {
                ch.isLetter() -> {
                    val start = i
                    while (i < n && text[i].isLetter()) i++
                    tokens.add(CallToken2.Letter(text.substring(start, i)))
                }
                ch.isDigit() -> {
                    val start = i
                    while (i < n && text[i].isDigit()) i++
                    tokens.add(CallToken2.IntSeg(text.substring(start, i).toInt()))
                }
                ch == '.' -> {
                    i++
                    val start = i
                    while (i < n && text[i].isDigit()) i++
                    tokens.add(CallToken2.FracSeg(text.substring(start, i)))
                }
                ch == '/' -> {
                    tokens.add(CallToken2.Slash)
                    i++
                }
                ch == ':' || ch == '(' -> {
                    val rest = text.substring(i).trimEnd('(', ')', ' ')
                    tokens.add(CallToken2.Suffix(rest.removePrefix(":").removePrefix("(")))
                    i = n
                }
                else -> {
                    tokens.add(CallToken2.Illegal(i, ch))
                    i++
                }
            }
        }
        return tokens
    }
}
