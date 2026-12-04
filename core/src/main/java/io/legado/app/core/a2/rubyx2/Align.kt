package io.legado.app.core.a2.rubyx2

/**
 * 注音对齐：逐字居中对齐，缺注音位补空标 gap。
 *
 * 为什么缺注音补空而不是把后一字注音前移：注音与正文是逐字绑定的列关系，前移会让
 * 注音盖到旁字上，错位后无法回指原字；补空占位保住列序，上层渲染时该列留空即可。
 */

/**
 * 对齐后的单字列回执。
 *
 * @param base 正文字
 * @param ruby 注音；gap 位为空串
 * @param gap 该字缺注音，已补空占位
 */
data class AlignedRuby(
    val base: Char,
    val ruby: String,
    val gap: Boolean,
)

/**
 * 注音对齐器：按列宽居中补齐，产出正文行与注音行两串。
 *
 * 为什么列宽取本字列与注音宽的较大值：注音音节常比单字宽，列宽不顶到注音，居中后
 * 左右会溢出到邻列；以较宽者定列，两行在同一列边界内对齐。
 */
object RubyAlign {

    /** 本字列基准宽；与 [Layout] 同一口径，避免两包宽度判断打架。 */
    private const val BASE_COLUMN = 1

    /** 逐字对齐；ruby 为 null 或空串即补空标 gap。 */
    fun align(slots: List<RubySlot>): List<AlignedRuby> = slots.map { slot ->
        val ruby = slot.ruby?.trim().orEmpty()
        AlignedRuby(base = slot.base, ruby = ruby, gap = ruby.isEmpty())
    }

    /**
     * 产出对齐后的两行串：正文行与注音行按同一组列宽逐列居中。
     *
     * @return 配对：第一串正文行，第二串注音行；空入参返空串对。
     */
    fun lines(aligned: List<AlignedRuby>): Pair<String, String> {
        if (aligned.isEmpty()) return "" to ""
        val baseParts = mutableListOf<String>()
        val rubyParts = mutableListOf<String>()
        aligned.forEach { entry ->
            val column = BASE_COLUMN.coerceAtLeast(entry.ruby.length)
            baseParts.add(centerPad(entry.base.toString(), column))
            rubyParts.add(centerPad(entry.ruby, column))
        }
        return baseParts.joinToString("") to rubyParts.joinToString("")
    }

    /** 居中补齐：余数左小右大，保证左右总宽相等；文本已超宽则原样返回。 */
    private fun centerPad(text: String, width: Int): String {
        val remainder = width - text.length
        if (remainder <= 0) return text
        val left = remainder / 2
        val right = remainder - left
        return " ".repeat(left) + text + " ".repeat(right)
    }
}
