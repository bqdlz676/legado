package io.legado.app.core.text.layout.furniture

/** 页码数字式：阿拉伯 / 中文数字。 */
enum class NumberStyle { ARABIC, CHINESE }

/**
 * 页码包裹：前后缀，如「第 … 页」。
 *
 * @property prefix 数字前文；空串表示不加前缀。
 * @property suffix 数字后文；空串表示不加后缀。
 */
data class NumberWrap(val prefix: String, val suffix: String) {

    companion object {
        /** 古籍口径：「第 … 页」。 */
        val chapterPage = NumberWrap("第 ", " 页")
    }
}

/**
 * 页码落位结果：格式化文字、原始对齐方位、几何矩形、是否缩过字号、生效字号。
 *
 * @property shrunk 自然宽超出页脚可用宽、字号被压到 [fontSize] 下限即记 `true`。
 */
data class PageNumber(
    val text: String,
    val align: FurnitureAlign,
    val rect: FurnitureRect,
    val shrunk: Boolean,
    val fontSize: Float,
) {

    companion object {
        /**
         * 页码格式化与落位：数字两式、可加「第 … 页」包裹；外侧 / 居中 / 内侧落位；
         * 超宽先缩字号，仍超则宽度钳到页脚可用宽，不让页码掉出地脚。
         *
         * 〔口径〕字宽由上层注入 [measure]，本件不绑字体与画布；字号下限由调用方给，
         * 跌破下限不再继续缩，只钳宽度兜底。
         */

        private const val CN_DIGITS = "零一二三四五六七八九"
        private val CN_SMALL_UNITS = arrayOf("千", "百", "十", "")
        private val CN_BIG_UNITS = arrayOf("", "万", "亿")

        /**
         * 格式化页码。
         *
         * @param page 页码；从 1 起，非正整数兜底记「零」。
         * @param style 数字式。
         * @param wrap 包裹前后缀；null 表示裸数字。
         */
        fun format(page: Int, style: NumberStyle, wrap: NumberWrap? = null): String {
            val body = when (style) {
                NumberStyle.ARABIC -> page.toString()
                NumberStyle.CHINESE -> toChinese(page)
            }
            return if (wrap == null) body else wrap.prefix + body + wrap.suffix
        }

        /**
         * 把页码落到页脚可用区内。
         *
         * @param footer 页脚可用矩形。
         * @param align 落位方位；OUTER / INNER 按 [side] 解析成绝对边。
         * @param side 页侧别，决定外缘在左还是在右。
         * @param fontSize 自然字号。
         * @param minFontSize 字号下限；超宽先压到此下限。
         * @param measure 字宽测量注入：文字 + 字号 → 宽。
         */
        fun place(
            page: Int,
            style: NumberStyle,
            wrap: NumberWrap?,
            footer: FurnitureRect,
            align: FurnitureAlign,
            side: PageSide,
            fontSize: Float,
            minFontSize: Float,
            measure: (text: String, fontSize: Float) -> Float,
        ): PageNumber {
            val text = format(page, style, wrap)
            var size = fontSize.coerceAtLeast(minFontSize)
            var width = measure(text, size)
            var shrunk = false
            if (width > footer.width) {
                size = minFontSize
                width = measure(text, size)
                shrunk = true
                if (width > footer.width) width = footer.width
            }
            val resolved = resolveAlign(align, side)
            val x = when (resolved) {
                FurnitureAlign.LEFT -> footer.x
                FurnitureAlign.RIGHT -> footer.right - width
                FurnitureAlign.CENTER -> footer.centerX - width / 2f
                // OUTER / INNER 已在 [resolveAlign] 解析成左右，兜底贴左。
                FurnitureAlign.OUTER, FurnitureAlign.INNER -> footer.x
            }
            val rect = FurnitureRect(x = x, y = footer.y, width = width, height = footer.height)
            return PageNumber(text = text, align = align, rect = rect, shrunk = shrunk, fontSize = size)
        }

        /** 外 / 内侧随侧别解析：奇数右页外侧在右、偶数左页外侧在左。 */
        private fun resolveAlign(align: FurnitureAlign, side: PageSide): FurnitureAlign = when (align) {
            FurnitureAlign.OUTER -> if (side == PageSide.ODD) FurnitureAlign.RIGHT else FurnitureAlign.LEFT
            FurnitureAlign.INNER -> if (side == PageSide.ODD) FurnitureAlign.LEFT else FurnitureAlign.RIGHT
            else -> align
        }

        /** 整数转中文数字：一 / 十一 / 一百零一口径；段首「一十」省作「十」。 */
        private fun toChinese(n: Int): String {
            if (n <= 0) return "零"
            val groups = mutableListOf<Int>()
            var v = n
            while (v > 0) {
                groups.add(v % 10000)
                v /= 10000
            }
            val sb = StringBuilder()
            var pendingZero = false
            for (g in groups.indices.reversed()) {
                val sec = groups[g]
                if (sec == 0) {
                    pendingZero = true
                    continue
                }
                if (pendingZero || (sb.isNotEmpty() && sec < 1000)) sb.append("零")
                sb.append(section(sec)).append(CN_BIG_UNITS[g])
                pendingZero = false
            }
            return sb.toString()
        }

        /** 万以内一节转中文；10..19 段首的「一十」省作「十」。 */
        private fun section(sec: Int): String {
            val digits = intArrayOf(sec / 1000, (sec / 100) % 10, (sec / 10) % 10, sec % 10)
            val sb = StringBuilder()
            var pendingZero = false
            for (i in 0..3) {
                val d = digits[i]
                if (d == 0) {
                    pendingZero = sb.isNotEmpty()
                    continue
                }
                if (pendingZero) sb.append("零")
                sb.append(CN_DIGITS[d]).append(CN_SMALL_UNITS[i])
                pendingZero = false
            }
            var out = sb.toString()
            if (sec in 10..19) out = out.removePrefix("一")
            return out
        }
    }
}

