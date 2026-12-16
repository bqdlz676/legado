package io.legado.app.core.text.layout.pagenum

/**
 * 页码体例：汉字数字、阿拉伯数字、大写罗马、小写罗马。
 *
 * 〔口径〕体例只决定页码文本的进位与字形；具体页码数值由 [Sequence] 按段推进。
 * 罗马数字受经典减法形表示范围限制（1..3999），超出回落阿拉伯数字并留痕——
 * 硬顶写死在体例层，避免各调用方各自放开口径。
 */
enum class Style {

    /** 汉字数字：一 二 … 十 十一 … 一百零三。 */
    HAN,

    /** 阿拉伯数字：1 2 … 103。 */
    ARABIC,

    /** 大写罗马：I II … XLIX … CMXCIX。 */
    ROMAN_UPPER,

    /** 小写罗马：i ii … xlix … cmxcix。 */
    ROMAN_LOWER;

    companion object {

        /** 罗马数字可表示上限：4000 起标准减法形（IV/IX/XL/XC/CD/CM）无法表示。 */
        const val ROMAN_CAP: Int = 3999

        /**
         * 体例解析 / 回落回执。
         *
         * @property style 实际采用的体例；未知名字回落 [HAN]，罗马超界回落 [ARABIC]。
         * @property invalid 入参非法触发了回落（未知体例或罗马超界）。
         * @property assumed 体例名未识别，按 [HAN] 假设采用。
         * @property romanOverflow 罗马体例页码超 3999，回落阿拉伯数字。
         */
        data class Resolution(
            val style: Style,
            val invalid: Boolean,
            val assumed: Boolean,
            val romanOverflow: Boolean,
        )

        /**
         * 按名字解析体例；未知 / 空名判 [Resolution.invalid] 回落 [HAN] 标 [Resolution.assumed]。
         *
         * 为什么回落而不是抛错：古籍目录里体例名可能是「汉字 / 阿拉伯 / 罗马」混写，
         * 解析层宁可给一套可用默认体例并留痕，也不让某一段页码整体空白。
         *
         * @param name 体例名（不区分大小写）；null / 空白按未知处理。
         */
        fun parse(name: String?): Resolution {
            val key = name?.trim()?.lowercase() ?: ""
            val resolved = when (key) {
                "han", "hans", "chinese", "汉字" -> HAN
                "arabic", "arab", "decimal", "数字", "阿拉伯" -> ARABIC
                "roman_upper", "romanupper", "roman", "罗马", "罗马大写" -> ROMAN_UPPER
                "roman_lower", "romanlower", "罗马小写" -> ROMAN_LOWER
                else -> null
            }
            if (resolved == null) {
                return Resolution(style = HAN, invalid = true, assumed = true, romanOverflow = false)
            }
            return Resolution(style = resolved, invalid = false, assumed = false, romanOverflow = false)
        }

        /**
         * 把体例套到具体页码上：罗马体例页码 > [ROMAN_CAP] 判 [Resolution.invalid]
         * 回落 [ARABIC] 标 [Resolution.romanOverflow]。
         *
         * @param style 段声明体例。
         * @param n 1 基页码。
         */
        fun resolve(style: Style, n: Int): Resolution {
            val isRoman = style == ROMAN_UPPER || style == ROMAN_LOWER
            if (isRoman && n > ROMAN_CAP) {
                return Resolution(style = ARABIC, invalid = true, assumed = false, romanOverflow = true)
            }
            return Resolution(style = style, invalid = false, assumed = false, romanOverflow = false)
        }
    }
}
