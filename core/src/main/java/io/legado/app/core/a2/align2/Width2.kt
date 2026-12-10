package io.legado.app.core.a2.align2

/**
 * 显示宽度与补白辅助件（纯函数，不持状态）。
 *
 * 为什么单列宽度口径：等宽终端 / 文本表格按「列」对齐时，汉字与全角符号占两格、
 * ASCII 占一格；若一律按字符数补白，中文列会错位。本件只算宽度与补白，不做裁剪。
 */
object Width2 {

    /** 判断一个码元是否占两格宽。代理对按首码元所在宽区间归类。 */
    fun isWide(ch: Char): Boolean {
        val code = ch.code
        return when (code) {
            in 0x1100..0x115F -> true // 谚文辅音字母
            in 0x2E80..0x303E -> true // CJK 部首 / 笔画 / 标点
            in 0x3040..0x33FF -> true // 假名 / 注音 / 兼容度量
            in 0x3400..0x4DBF -> true // CJK 扩展 A
            in 0x4E00..0x9FFF -> true // CJK 统一表意
            in 0xA000..0xA4CF -> true // 彝文 / 彝文音节
            in 0xAC00..0xD7A3 -> true // 谚文音节
            in 0xF900..0xFAFF -> true // CJK 兼容表意
            in 0xFE30..0xFE4F -> true // CJK 兼容标点
            in 0xFF00..0xFF60 -> true // 全角 ASCII
            in 0xFFE0..0xFFE6 -> true // 全角符号
            else -> false
        }
    }

    /** 文本显示宽度：宽字符计 2，其余计 1；空白计 1。 */
    fun displayWidth(text: String): Int {
        var width = 0
        for (ch in text) {
            width += if (isWide(ch)) 2 else 1
        }
        return width
    }

    /**
     * 把文本补白到目标显示宽度。
     *
     * 左对齐补右侧；右对齐补左侧；居中两侧分摊，奇数余量落右侧。
     * 文本已宽于目标时原样返回，不裁剪（裁剪归上层排版）。
     */
    fun padTo(text: String, target: Int, style: AlignStyle2): String {
        val current = displayWidth(text)
        if (current >= target) return text
        val gap = target - current
        return when (style) {
            AlignStyle2.LEFT -> text + " ".repeat(gap)
            AlignStyle2.RIGHT -> " ".repeat(gap) + text
            AlignStyle2.CENTER -> {
                val left = gap / 2
                val right = gap - left
                " ".repeat(left) + text + " ".repeat(right)
            }
        }
    }
}
