package io.legado.app.audio

/**
 * 正文断句器（X74，纯 JVM 函数，不持 Context、不读偏好、可离线单测）。
 *
 * 〔断句规则〕
 *  1. 先按换行分段：真实正文的段落换行必为断句点，段内再按句末标点切；
 *  2. 强句末边界：`。！？!?…`（省略号）；次级边界：`；;`（分号）——停顿更细，高亮颗粒
 *     随之更细，边界标点保留在句尾；
 *  3. 边界标点后紧跟的闭引号 / 闭括号（`」』”’"）》]`）一并纳入上一句，不单独残留；
 *  4. 前导空白不计入句首下标；整段为空白、纯标点 / 符号 / 控制字符的行跳过，不产空句；
 *  5. 段内无标点的长段落整段成一句，不做字数硬切——超长输入的切片由引擎桥按系统
 *     `getMaxSpeechInputLength()` 口径处理，断句层不替引擎拆词。
 *
 * 〔下标〕产出的 [TtsSegment.charStart] / [TtsSegment.charEnd] 基于归一化后正文的
 * UTF-16 下标（`\r\n` 归一为 `\n` 后累计），与系统 range 回调同口径；代理对不被切断。
 */
object TtsSegmenter {

    /** 句末标点（含中文 / 西文 / 省略号 / 分号）。 */
    private val sentenceEnd = charArrayOf('。', '！', '？', '!', '?', '…', '；', ';')

    /** 跟在句末标点后、应随上一句收尾的闭引号 / 闭括号。 */
    private val closingQuote = charArrayOf('」', '』', '”', '’', '"', ')', '）', ']', '》')

    /** 纯空白之外、无实义的填充字符：标点 / 符号 / 控制字符，整段命中则跳过。 */
    private val fillerRegex = Regex("^[\\p{P}\\p{S}\\p{C}]+$")

    /**
     * 把 [text] 断成有序句段；输入为空时返回空列表，不抛异常。
     */
    fun segment(text: String): List<TtsSegment> {
        if (text.isEmpty()) return emptyList()
        val normalized = text.replace("\r\n", "\n").replace('\r', '\n')
        val out = mutableListOf<TtsSegment>()
        var offset = 0
        normalized.split('\n').forEach { line ->
            segmentLine(line, offset, out)
            offset += line.length + 1
        }
        return out.mapIndexed { index, segment -> segment.copy(index = index) }
    }

    private fun segmentLine(line: String, offset: Int, out: MutableList<TtsSegment>) {
        if (line.isEmpty()) return
        var segStart = 0
        var i = 0
        while (i < line.length) {
            if (sentenceEnd.contains(line[i])) {
                var end = i + 1
                if (end < line.length && closingQuote.contains(line[end])) end++
                emit(line, offset, segStart, end, out)
                segStart = end
                i = end
                continue
            }
            i++
        }
        if (segStart < line.length) {
            emit(line, offset, segStart, line.length, out)
        }
    }

    private fun emit(
        line: String,
        offset: Int,
        rawStart: Int,
        rawEnd: Int,
        out: MutableList<TtsSegment>,
    ) {
        var start = rawStart
        var end = rawEnd
        while (start < end && line[start].isWhitespace()) start++
        if (start >= end) return
        // 代理对守卫：不把一对代理字符切散。
        if (Character.isLowSurrogate(line[start])) start++
        if (end > start && end < line.length &&
            Character.isHighSurrogate(line[end - 1]) &&
            Character.isLowSurrogate(line[end])
        ) end--
        val slice = line.substring(start, end)
        if (fillerRegex.matches(slice.trim())) return
        out.add(
            TtsSegment(
                index = out.size,
                charStart = offset + start,
                charEnd = offset + end,
                text = slice,
            ),
        )
    }
}
