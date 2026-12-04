package io.legado.app.core.render.flow2

/**
 * 行盒装填：按可用宽与词宽表把词序列折成若干行。
 *
 * 口径：当前行放得下就放；放不下另起一行；单词超宽时独占一行。
 * 兜底理由：超宽词若截断或丢弃，正文会丢字；独占一行保字完整，
 * 溢出部分由上层做裁边 / 缩排处理，本层不替上层砍内容。
 *
 * @param recorder 可选画像累加器；不传只装填不计数
 */
class Box2(private val recorder: FlowStats2Recorder? = null) {

    /**
     * @param availableWidth 可用行宽；≤0 时每个词仍独占一行，不丢字
     * @param words 词序列；空序列返空行表
     * @param widths 词宽表；缺表条目按 0 宽计（边界：词宽 0）
     */
    fun wrap(
        availableWidth: Double,
        words: List<String>,
        widths: Map<String, Double>,
    ): List<List<String>> {
        val lines = mutableListOf<List<String>>()
        var current = mutableListOf<String>()
        var currentWidth = 0.0
        var overflowAlone = 0L

        for (word in words) {
            val w = widths[word] ?: 0.0
            when {
                current.isEmpty() -> {
                    current.add(word)
                    currentWidth = w
                    if (w > availableWidth && w > 0.0) overflowAlone++
                }
                currentWidth + w <= availableWidth -> {
                    current.add(word)
                    currentWidth += w
                }
                else -> {
                    lines.add(current)
                    recorder?.recordLine(currentWidth)
                    current = mutableListOf(word)
                    currentWidth = w
                    if (w > availableWidth && w > 0.0) overflowAlone++
                }
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current)
            recorder?.recordLine(currentWidth)
        }

        val emptyLines = lines.count { line -> line.all { it.isBlank() } }
        recorder?.recordWrap(overflowAlone, emptyLines.toLong())
        return lines
    }
}
