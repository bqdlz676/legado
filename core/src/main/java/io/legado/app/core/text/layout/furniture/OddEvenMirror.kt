package io.legado.app.core.text.layout.furniture

/**
 * 页侧别：ODD 为对开右页，EVEN 为对开左页（横排 LTR 口径）。
 */
enum class PageSide { ODD, EVEN }

/**
 * 书写方向：横排 / 竖排。
 */
enum class WritingMode { HORIZONTAL, VERTICAL }

/**
 * 对开镜像：奇偶页书眉 / 页码左右互换；竖排时上下换成左右。
 *
 * 〔口径〕
 *  - 对开两页互为镜像：横排绕页面竖直中线水平翻转，对齐 LEFT ↔ RIGHT、
 *    OUTER ↔ INNER，CENTER 不动；竖排绕水平中线上下翻带，天头盒与地脚盒
 *    互换槽位。
 *  - 翻转是自逆操作：`mirror(mirror(set, sideA, mode), sideB, mode) == set`，
 *    连翻两次几何与方位都还原；[side] 记录目标页侧别，预留外侧 / 内侧解析，
 *    几何翻转本身与侧别无关。
 *  - 本件只翻几何与方位，不改内容文字与字号。
 */
object OddEvenMirror {

    /**
     * 生成对开另一页上的家具总成。
     *
     * @param set 基准总成。
     * @param side 目标页侧别（预留外侧 / 内侧解析）。
     * @param mode 书写方向。
     */
    fun mirror(set: FurnitureSet, side: PageSide, mode: WritingMode): FurnitureSet {
        val header = mirrorBox(set.header, set.pageRect, mode)
        val footer = mirrorBox(set.footer, set.pageRect, mode)
        val line = set.line?.let { mirrorLine(it, set.pageRect, mode) }
        var out = set.copy(header = header, footer = footer, line = line)
        if (mode == WritingMode.VERTICAL) {
            // 上下换左右：天头 / 地脚槽位对调，矩形已在 [flipRect] 内沿水平中线翻完。
            out = out.copy(header = out.footer, footer = out.header)
        }
        return out
    }

    private fun mirrorBox(
        box: FurnitureBox?,
        page: FurnitureRect,
        mode: WritingMode,
    ): FurnitureBox? {
        if (box == null) return null
        return box.copy(
            rect = flipRect(box.rect, page, mode),
            align = flipAlign(box.align),
        )
    }

    private fun mirrorLine(
        line: HeaderLine,
        page: FurnitureRect,
        mode: WritingMode,
    ): HeaderLine = line.copy(rect = flipRect(line.rect, page, mode))

    private fun flipRect(
        rect: FurnitureRect,
        page: FurnitureRect,
        mode: WritingMode,
    ): FurnitureRect {
        var r = rect.copy(x = page.right - (rect.x + rect.width))
        if (mode == WritingMode.VERTICAL) {
            r = r.copy(y = page.bottom - (r.y + r.height))
        }
        return r
    }

    private fun flipAlign(align: FurnitureAlign): FurnitureAlign = when (align) {
        FurnitureAlign.LEFT -> FurnitureAlign.RIGHT
        FurnitureAlign.RIGHT -> FurnitureAlign.LEFT
        FurnitureAlign.OUTER -> FurnitureAlign.INNER
        FurnitureAlign.INNER -> FurnitureAlign.OUTER
        FurnitureAlign.CENTER -> FurnitureAlign.CENTER
    }
}
