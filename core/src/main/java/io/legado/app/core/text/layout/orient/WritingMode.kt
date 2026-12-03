package io.legado.app.core.text.layout.orient

/**
 * 书写模式：横排 / 竖排两套起排方位。
 *
 * 〔为什么两件方位分开〕横排视线左上起、从左到右、行向下；竖排汉文右上起、从上到下、
 * 列向左。同一套行列序号在两种模式下落点方位相反，本件只声明模式与互翻，几何镜像与
 * 阅读顺序分别归 [GlyphCoord] 与 [OrderMap]，不在枚举里夹带计算。
 */
enum class WritingMode {

    /** 横排：左上起，行内从左到右，行序自上而下。 */
    HORIZONTAL,

    /** 竖排：右上起，列内从上到下，列序自右向左。 */
    VERTICAL,
    ;

    /** 模式互翻：横排 ↔ 竖排；翻两次回到原模式。 */
    fun flip(): WritingMode = if (this == HORIZONTAL) VERTICAL else HORIZONTAL

    companion object {

        /**
         * 模式解析结果：解析出的模式 + 是否回落。
         *
         * [fallback] 为 true 表示原始值非法或缺失，已回落 [HORIZONTAL]；调用方须把
         * 回落计入统计，不得把回落结果当成用户显式选择的模式回贴设置。
         */
        data class Resolved(val mode: WritingMode, val fallback: Boolean)

        /**
         * 由原始名解析模式；空值、空串、未知名一律回落 [HORIZONTAL] 并标 [Resolved.fallback]。
         * 接受枚举名与常见英文 / 中文别名，大小写不敏感；不抛异常。
         */
        fun resolve(raw: String?): Resolved {
            val key = raw?.trim()?.lowercase().orEmpty()
            val mode = when (key) {
                "horizontal", "h", "横排" -> HORIZONTAL
                "vertical", "v", "竖排" -> VERTICAL
                else -> return Resolved(HORIZONTAL, fallback = true)
            }
            return Resolved(mode, fallback = false)
        }
    }
}
