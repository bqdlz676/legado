package io.legado.app.core.readingdeepen.widow

/**
 * 孤行挤压器：末行仅一字时回溯挤入前一行；前一行装不下则保留原样并留痕（纯 JVM 纯函数）。
 *
 * 为什么只回溯一层：规格口径是「挤压前一行」；再往前跨行会改变整段分行结构，属于重排，
 * 归 balance 层。本层只做末行 → 前一行的局部回拉，改动面最小、可回查。
 *
 * 守恒口径：挤压只搬字不删字，回执同时记挤压前后字数，调用方核对总量不变。
 */
object WidowSqueezer {

    /**
     * 裁决孤行并尝试挤压。
     *
     * 为什么收口在本入口：已排行清单只由上层注入，本入口不就地改写；局部回拉只随
     * 本入口推进，同输入重复裁决结论一致。
     *
     * @param lines 已排好的段落各行；顺序即阅读顺序，行号段内 0 起。
     * @param capacity 前一行可排格数；CJK / 全角 2 格，ASCII 1 格。
     * @param nowMs 调用方带入时间戳（毫秒）；本件不读系统钟。
     */
    fun squeeze(lines: List<WidowLine>, capacity: Int, nowMs: Long): WidowReport {
        val texts = lines.map { it.text }
        val before = lines.sumOf { it.charCount }

        if (capacity <= 0) {
            return WidowReport(texts, listOf(WidowTrace.InvalidInput("容量必须为正")), before, before, squeezed = false, invalid = true, recordedAtMs = nowMs)
        }
        if (lines.isEmpty()) {
            return WidowReport(emptyList(), listOf(WidowTrace.InvalidInput("行表为空")), 0, 0, squeezed = false, invalid = true, recordedAtMs = nowMs)
        }
        if (lines.any { it.text.isEmpty() }) {
            return WidowReport(texts, listOf(WidowTrace.InvalidInput("存在空串行")), before, before, squeezed = false, invalid = true, recordedAtMs = nowMs)
        }

        val last = lines.last()

        // 末行多字：不存在孤行，原样回执。
        if (last.charCount != 1) {
            val trace = WidowTrace.NoWidow(last.charCount)
            return WidowReport(texts, listOf(trace), before, before, squeezed = false, invalid = false, recordedAtMs = nowMs)
        }

        // 单行段落：没有前一行可回溯，保留原样并说明原因。
        if (lines.size == 1) {
            val trace = WidowTrace.KeepOriginalFailed(last.text[0], "无前一行可回溯，保留原样")
            return WidowReport(texts, listOf(trace), before, before, squeezed = false, invalid = false, recordedAtMs = nowMs)
        }

        val prev = lines[lines.size - 2]
        val widowChar = last.text[0]

        // 前一行尚有剩余格位才挤入；超容量则不动，避免把前一行撑溢出。
        if (cellWidth(prev.text) + cellWidth(widowChar) <= capacity) {
            val merged = prev.text + widowChar
            val nextTexts = texts.toMutableList()
            nextTexts[lines.size - 2] = merged
            nextTexts.removeAt(lines.size - 1)
            val trace = WidowTrace.SqueezedBack(widowChar, prevLineIndex = prev.index, movedFromLine = last.index)
            val after = nextTexts.sumOf { it.length }
            return WidowReport(nextTexts, listOf(trace), before, after, squeezed = true, invalid = false, recordedAtMs = nowMs)
        }

        val trace = WidowTrace.KeepOriginalFailed(widowChar, "前一行已满，挤入后超容量，保留原样")
        return WidowReport(texts, listOf(trace), before, before, squeezed = false, invalid = false, recordedAtMs = nowMs)
    }

    private fun cellWidth(ch: Char): Int = if (ch.code < 128) 1 else 2

    private fun cellWidth(text: String): Int = text.sumOf { cellWidth(it) }
}
