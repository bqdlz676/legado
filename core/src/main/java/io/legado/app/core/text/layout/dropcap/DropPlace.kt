package io.legado.app.core.text.layout.dropcap

/**
 * 首行落位结果：下沉盒位置、首行被挤出字数、是否悬空（下沉区过宽）。
 *
 * @property dropcapChar 下沉字原文。
 * @property boxLeftX 盒左沿 x（px）。
 * @property boxWidthPx 盒宽（px）。
 * @property boxHeightPx 盒高（px）。
 * @property squeezedChars 首行被挤出到次行的正文字数。
 * @property void 首行剩余宽放不下一个整字：下沉区过宽，本层不硬排，留痕由上层降下沉行数。
 */
data class DropPlacement(
    val dropcapChar: Char,
    val boxLeftX: Float,
    val boxWidthPx: Float,
    val boxHeightPx: Float,
    val squeezedChars: Int,
    val void: Boolean,
)

/**
 * 首字落位核算：算下沉盒格占与首行正文能留下的字数。
 *
 * 〔字宽口径〕本层不引用测量兄弟包：表内按全宽 = 正文字号、半宽（ASCII 可印字）= 0.5 倍字号
 * 估算，组合附加符记零宽；真实比例宽由上层测量器回灌。
 * 〔悬空口径〕盒右沿以右放不下首行第一个整字时标 [DropPlacement.void]，不凑字排半格。
 */
object DropPlace {

    /**
     * 落位核算。
     *
     * @param dropcapChar 下沉字。
     * @param firstLineChars 首行正文（不含下沉字本身）。
     * @param spec 下沉规格。
     * @param lineWidthPx 首行满行宽（px）。
     */
    fun place(
        dropcapChar: Char,
        firstLineChars: List<Char>,
        spec: DropSpec,
        lineWidthPx: Float,
    ): DropPlacement {
        val boxLeftX = 0f
        val boxWidthPx = spec.columns * spec.bodySizePx
        val boxHeightPx = spec.sinkLines * spec.lineHeightPx
        val remaining = lineWidthPx - boxWidthPx

        if (firstLineChars.isEmpty()) {
            return DropPlacement(
                dropcapChar = dropcapChar,
                boxLeftX = boxLeftX,
                boxWidthPx = boxWidthPx,
                boxHeightPx = boxHeightPx,
                squeezedChars = 0,
                void = false,
            )
        }

        val firstCharWidth = charWidth(firstLineChars.first(), spec.bodySizePx)
        if (remaining < firstCharWidth) {
            return DropPlacement(
                dropcapChar = dropcapChar,
                boxLeftX = boxLeftX,
                boxWidthPx = boxWidthPx,
                boxHeightPx = boxHeightPx,
                squeezedChars = firstLineChars.size,
                void = true,
            )
        }

        var fit = 0
        var cursor = 0f
        for (ch in firstLineChars) {
            val w = charWidth(ch, spec.bodySizePx)
            if (cursor + w > remaining) break
            cursor += w
            fit += 1
        }
        return DropPlacement(
            dropcapChar = dropcapChar,
            boxLeftX = boxLeftX,
            boxWidthPx = boxWidthPx,
            boxHeightPx = boxHeightPx,
            squeezedChars = firstLineChars.size - fit,
            void = false,
        )
    }

    /** 单字估算宽：全宽 = 字号，半宽 = 0.5 字号，附加符零宽；表外保守落全宽。 */
    private fun charWidth(ch: Char, bodySizePx: Float): Float {
        if (isCombining(ch)) return 0f
        val code = ch.code
        val half = code in 0x20..0x7E
        return if (half) bodySizePx * 0.5f else bodySizePx
    }

    private fun isCombining(ch: Char): Boolean {
        val code = ch.code
        return code in 0x0300..0x036F ||
            code in 0x1AB0..0x1AFF ||
            code in 0x20D0..0x20FF ||
            code == 0x200C ||
            code == 0x200D
    }
}
