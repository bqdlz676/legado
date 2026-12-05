package io.legado.app.core.a2.pad2

/**
 * 对齐填充内核（纯计算）。
 *
 * 职责边界：只吃 `String` 与目标宽度，不读文件、不接 IO、不持线程；
 * 显示宽度测算 → 体例分侧 → 填充令牌重复 → 宽度不足兜底，全部纯函数。
 * 实际排版绘制归上层引擎，本件只给补齐串与回执。
 *
 * 宽度口径自包含：CJK / 全角 / emoji 记双宽，组合附加符与控制符记零宽；
 * 与既有 `a2/align2`、`a2/width2` 互不 import。
 */
object Padder2 {

    /** 默认填充令牌：半角空格。 */
    const val DEFAULT_FILL: String = " "

    /**
     * 对齐填充主入口。
     *
     * @param text 源串
     * @param targetWidth 目标显示宽度；负值判 INVALID
     * @param align 对齐体例
     * @param fill 填充令牌，允许多码点；空串 / 零宽令牌判 INVALID
     */
    fun pad(
        text: String,
        targetWidth: Int,
        align: PadAlign2 = PadAlign2.LEFT,
        fill: String = DEFAULT_FILL,
    ): PadResult2 {
        if (targetWidth < 0) return invalid(text, targetWidth, fill, align)
        if (fill.isEmpty()) return invalid(text, targetWidth, fill, align)

        val fillWidth = displayWidth(fill)
        if (fillWidth <= 0) return invalid(text, targetWidth, fill, align)

        val sourceWidth = displayWidth(text)
        if (sourceWidth >= targetWidth) {
            // 目标宽度不足：不做填充，原样返回，记 CLAMPED。
            return PadResult2(text, text, targetWidth, sourceWidth, 0, 0, fill, align, PadMark2.CLAMPED)
        }

        val deficit = targetWidth - sourceWidth
        val (leftWidth, rightWidth) = when (align) {
            PadAlign2.LEFT -> 0 to deficit
            PadAlign2.RIGHT -> deficit to 0
            PadAlign2.CENTER -> {
                val left = deficit / 2
                left to (deficit - left)
            }
        }
        val leftPad = repeatsFor(leftWidth, fillWidth)
        val rightPad = repeatsFor(rightWidth, fillWidth)
        val padded = fill.repeat(leftPad) + text + fill.repeat(rightPad)

        val overshoot = displayWidth(padded) > targetWidth
        val mark = if (overshoot) PadMark2.ASSUMED else PadMark2.PLAIN
        return PadResult2(text, padded, targetWidth, sourceWidth, leftPad, rightPad, fill, align, mark)
    }

    /** 覆盖指定宽度所需的令牌重复次数；宽度非正时返 0。 */
    private fun repeatsFor(width: Int, fillWidth: Int): Int =
        if (width <= 0) 0 else (width + fillWidth - 1) / fillWidth

    /** 整串显示宽度。 */
    fun displayWidth(text: String): Int {
        var total = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            total += widthOf(cp)
            i += Character.charCount(cp)
        }
        return total
    }

    /** 单码点宽度判定。 */
    private fun widthOf(cp: Int): Int = when {
        isControl(cp) -> 0
        isCombining(cp) -> 0
        isEmoji(cp) -> 2
        isWide(cp) -> 2
        else -> 1
    }

    private fun invalid(text: String, targetWidth: Int, fill: String, align: PadAlign2): PadResult2 = PadResult2(
        original = text,
        padded = text,
        targetWidth = targetWidth,
        sourceWidth = displayWidth(text),
        leftPad = 0,
        rightPad = 0,
        fill = fill,
        align = align,
        mark = PadMark2.INVALID,
    )

    private fun isControl(cp: Int): Boolean = cp in 0x0000..0x001F || cp in 0x007F..0x009F

    private fun isCombining(cp: Int): Boolean = when {
        cp in 0x0300..0x036F -> true
        cp in 0x1AB0..0x1AFF -> true
        cp in 0x1DC0..0x1DFF -> true
        cp in 0x20D0..0x20FF -> true
        cp in 0xFE20..0xFE2F -> true
        cp in 0xFE00..0xFE0F -> true
        cp == 0x200B || cp == 0x200C || cp == 0x200D -> true
        else -> false
    }

    private fun isEmoji(cp: Int): Boolean = when {
        cp in 0x1F300..0x1F9FF -> true
        cp in 0x1FA00..0x1FAFF -> true
        cp in 0x2600..0x26FF -> true
        cp in 0x2700..0x27BF -> true
        cp in 0x1F1E6..0x1F1FF -> true
        else -> false
    }

    private fun isWide(cp: Int): Boolean = when {
        cp in 0x1100..0x115F -> true
        cp in 0x2E80..0x2EF3 -> true
        cp in 0x2F00..0x2FDF -> true
        cp in 0x3000..0x303E -> true
        cp in 0x3040..0x30FF -> true
        cp in 0x3100..0x312F -> true
        cp in 0x3130..0x318F -> true
        cp in 0x3190..0x319F -> true
        cp in 0x31C0..0x31EF -> true
        cp in 0x3200..0x32FF -> true
        cp in 0x3300..0x33FF -> true
        cp in 0x3400..0x4DBF -> true
        cp in 0x4E00..0x9FFF -> true
        cp in 0xA000..0xA4CF -> true
        cp in 0xAC00..0xD7AF -> true
        cp in 0xF900..0xFAFF -> true
        cp in 0xFE30..0xFE4F -> true
        cp in 0xFF00..0xFF60 -> true
        cp in 0xFFE0..0xFFE6 -> true
        cp in 0x20000..0x2A6DF -> true
        cp in 0x2A700..0x2B73F -> true
        cp in 0x2B740..0x2B81F -> true
        cp in 0x2B820..0x2CEAF -> true
        cp in 0x2F800..0x2FA1F -> true
        else -> false
    }
}
