package io.legado.app.core.text.layout.orient

/**
 * 版心网格与字格尺寸：行列数 + 原点 + 单字格宽高。
 *
 * 〔口径〕原点为版心左上角（页面坐标系，y 轴向下）；横排行列与竖排列行共用同一套网格
 * 尺寸，模式差异只体现在 [GlyphCoord.toPage] 的镜像方向。空版心（行列数为 0 或字格
 * 尺寸非正）时所有映射安全返回，不造占位坐标。
 */
data class PageBox(
    val x0: Float,
    val y0: Float,
    val lineCount: Int,
    val charsPerLine: Int,
    val charWidth: Float,
    val charHeight: Float,
) {

    /** 版心是否为空：无行列或字格尺寸非正，映射一律走安全分支。 */
    val isEmpty: Boolean
        get() = lineCount <= 0 || charsPerLine <= 0 || charWidth <= 0f || charHeight <= 0f
}

/**
 * 单字坐标：行列序号 + 页面落点。
 *
 * 〔序号口径〕[lineIndex] 横排为行号（自上而下），竖排为列号（0 最右、自右向左递增）；
 * [charIndex] 横排为行内序号（自左向右），竖排为列内序号（自上而下）。[x]/[y] 为页面
 * 绝对坐标，由 [toPage] 按模式换算；直接构造时可为 0，待落位后回填。
 */
data class GlyphCoord(
    val lineIndex: Int,
    val charIndex: Int,
    val x: Float = 0f,
    val y: Float = 0f,
) {

    /**
     * 行列序号 → 页面绝对坐标。
     * 横排：x 随行内序号向右累加，y 随行号向下累加；
     * 竖排：列号 0 贴右沿，x 随列号递增向左镜像，y 随列内序号向下累加。
     * 空版心或序号越界时返回原点安全坐标，不抛。
     */
    fun toPage(box: PageBox, mode: WritingMode): GlyphCoord {
        if (box.isEmpty) return copy(x = box.x0, y = box.y0)
        val line = lineIndex.coerceIn(0, box.lineCount - 1)
        val char = charIndex.coerceIn(0, box.charsPerLine - 1)
        val px = when (mode) {
            WritingMode.HORIZONTAL -> box.x0 + char * box.charWidth
            WritingMode.VERTICAL -> box.x0 + (box.lineCount - 1 - line) * box.charWidth
        }
        val py = when (mode) {
            WritingMode.HORIZONTAL -> box.y0 + line * box.charHeight
            WritingMode.VERTICAL -> box.y0 + char * box.charHeight
        }
        return copy(x = px, y = py)
    }

    companion object {

        /**
         * 页面绝对坐标 → 行列序号（逆映射）。
         * 横排：y 格号为行号，x 格号为行内序号；竖排：x 格号镜像回列号，y 格号为列内序号。
         * 空版心返回 (0,0)；落点越界时序号钳到最近合法格，不猜半格归属。
         */
        fun fromPage(box: PageBox, x: Float, y: Float, mode: WritingMode): GlyphCoord {
            if (box.isEmpty) return GlyphCoord(0, 0, box.x0, box.y0)
            val col = ((x - box.x0) / box.charWidth).toInt().coerceIn(0, box.lineCount - 1)
            val row = ((y - box.y0) / box.charHeight).toInt().coerceIn(0, box.charsPerLine - 1)
            return when (mode) {
                WritingMode.HORIZONTAL -> GlyphCoord(row, col, x, y)
                WritingMode.VERTICAL -> GlyphCoord(box.lineCount - 1 - col, row, x, y)
            }
        }
    }
}
