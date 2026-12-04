package io.legado.app.core.render.flow2

/**
 * 两端对齐结果。
 *
 * @param extraPerGap 每个词间间隙额外摊到的空白（行内单位宽）
 * @param ragged true＝间隔数为 0（单词行 / 空行），退化为左对齐，不摊空白
 */
data class Justify2Result(
    val extraPerGap: Double,
    val ragged: Boolean,
)

/**
 * 两端对齐：遗留空白按间隔数摊到间隙。
 *
 * 口径：spare = 可用宽 − 实占宽，均摊到 gaps = 词数 − 1 个间隙；
 * 间隔为 0 时退化为左对齐。兜底理由：行宽已超可用宽时负空白无意义，
 * 钳为 0，不反向压缩字距；除零在 gaps=0 支路直接短路，不进除法。
 */
object Justify2 {

    /**
     * @param words 本行词；空行返 ragged、额外 0
     * @param widths 词宽表；缺表条目按 0 宽计（本对象不重算行宽，仅做摊白）
     * @param lineWidth 本行实占宽（由装填层按词宽表算出）
     * @param availableWidth 可用行宽
     */
    fun justify(
        words: List<String>,
        widths: Map<String, Double>,
        lineWidth: Double,
        availableWidth: Double,
    ): Justify2Result {
        val gaps = words.size - 1
        // 单词行 / 空行：没有可摊的间隙，左对齐即可。
        if (words.isEmpty() || gaps <= 0) {
            return Justify2Result(0.0, ragged = true)
        }
        // 超宽行：负空白钳 0，避免把字距压成负值。
        val spare = (availableWidth - lineWidth).coerceAtLeast(0.0)
        return Justify2Result(spare / gaps, ragged = false)
    }
}
