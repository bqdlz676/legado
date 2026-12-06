package io.legado.app.core.text.layout.autofit

/**
 * 行内可自适应区段裁决（不可变）。
 *
 * 〔档位口径〕
 *  - [Clean]：本行无可被缩字号处理的超宽区段。
 *  - [TooShort]：候选区段都过短，缩字号收益小于观感损失，不参与本层裁决。
 *  - [WholeLine]：整行被一个不可断点的长段占满，应换列 / 断字，不在本行缩字。
 *  - [Eligible]：存在可参与自适应的区段，交由阶梯试落。
 */
sealed class RunsVerdict {

    /** 无可自适应区段。 */
    object Clean : RunsVerdict()

    /** 只有过短区段，不参与缩字号。 */
    data class TooShort(val segments: List<String>) : RunsVerdict()

    /** 整行超宽且无断点可借，应交换列。 */
    data class WholeLine(val segment: String) : RunsVerdict()

    /** 有可参与自适应的区段。 */
    data class Eligible(val segments: List<String>) : RunsVerdict()
}

/**
 * 区段识别：把长西文词、连写数字 / 中文数词、URL 从行里挑出来，分桶交上层。
 *
 * 〔为什么短段不参与〕不足四字的区段缩一档省不下多少宽，却会让同一行字号参差晃眼；
 * 观感损失大于版面收益，故直接剔出候选集。中文按字可断，普通中文词不进候选。
 */
object Runs {

    /** 候选区段最短字数；不足此长度不参与缩字号。 */
    const val MIN_RUN_CHARS: Int = 4

    private val TOKEN = Regex("""[^\s，。；：、！？（）《》「」『』“”‘’…—·,.!?()\[\]"'`]+""")

    /** URL 视为不可断点的整体候选段，内部点号 / 斜杠不参与断词。 */
    private val URL = Regex("""https?://[^\s，。；：、！？（）《》「」『』“”‘’…—·]+|www\.[^\s，。；：、！？（）《》「」『』“”‘’…—·]+""")

    private const val CJK_NUMERALS = "零〇一二三四五六七八九十百千万两"

    /**
     * 识别一行内的候选区段并分桶。
     *
     * @param line 本行原文。
     * @param lineWidth 本行实测宽（px）；给正数值时参与整行超宽复核，0 表示未测宽。
     * @param availWidth 本行可用宽（px）；与 [lineWidth] 同时为正才参与复核。
     */
    fun runs(line: String, lineWidth: Double = 0.0, availWidth: Double = 0.0): RunsVerdict {
        val tokens = tokenize(line)
        if (tokens.isEmpty()) return RunsVerdict.Clean

        val candidates = tokens.filter(::isCandidate)
        if (candidates.isEmpty()) return RunsVerdict.Clean

        val eligible = candidates.filter { it.length >= MIN_RUN_CHARS }
        val short = candidates.filter { it.length < MIN_RUN_CHARS }
        if (eligible.isEmpty()) return RunsVerdict.TooShort(short)

        val trimmed = line.trim()
        if (tokens.size == 1 && candidates.size == 1 && trimmed == tokens[0]) {
            val overByWidth = lineWidth <= 0.0 || availWidth <= 0.0 || lineWidth > availWidth
            if (overByWidth) return RunsVerdict.WholeLine(tokens[0])
        }
        return RunsVerdict.Eligible(eligible)
    }

    /** 候选身份：URL、纯拉丁词、纯数字串、纯中文数词；普通中文词不算候选。 */
    private fun isCandidate(token: String): Boolean {
        if (token.startsWith("http://") || token.startsWith("https://") || token.startsWith("www.")) {
            return true
        }
        if (token.all { it in 'a'..'z' || it in 'A'..'Z' }) return true
        if (token.all { it.isDigit() }) return true
        if (token.all { it in CJK_NUMERALS }) return true
        return false
    }

    /**
     * 分段：URL 整体作为不可断点候选段；其余片段仍按标点 / 空白断词，保持原有分桶口径。
     */
    private fun tokenize(line: String): List<String> {
        val urls = URL.findAll(line).toList()
        if (urls.isEmpty()) return TOKEN.findAll(line).map { it.value }.toList()

        val out = mutableListOf<String>()
        var cursor = 0
        for (match in urls) {
            if (match.range.first > cursor) {
                TOKEN.findAll(line.substring(cursor, match.range.first)).forEach { out += it.value }
            }
            out += match.value
            cursor = match.range.last + 1
        }
        if (cursor < line.length) {
            TOKEN.findAll(line.substring(cursor)).forEach { out += it.value }
        }
        return out
    }
}
