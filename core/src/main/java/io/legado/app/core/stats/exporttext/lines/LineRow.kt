package io.legado.app.core.stats.exporttext.lines

/**
 * 键值行：标签 + 值 + 缩进档。
 *
 * 为什么把缩进档随行装而不是排版时传参——同一批行里层级不同（总览 / 子项），
 * 档位属于行本身的语义，排版层只负责按档渲染。
 *
 * @param label 左列标签。
 * @param value 右列值。
 * @param indent 缩进档（0 起，每档两空格）；负档在 [level] 钳到 0。
 */
data class LineRow(
    val label: String,
    val value: String,
    val indent: Int = 0,
) {

    /** 归一后的缩进档：不小于 0。 */
    val level: Int get() = indent.coerceAtLeast(0)

    companion object {

        /** 便捷构造：默认顶格。 */
        fun of(label: String, value: String, indent: Int = 0): LineRow =
            LineRow(label, value, indent)
    }
}
