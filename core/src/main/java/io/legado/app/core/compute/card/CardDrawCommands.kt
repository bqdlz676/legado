package io.legado.app.core.compute.card

/**
 * 为什么需要它：core 不能碰 android Canvas，也不能把绘制决策留在「心里」；本件把版式丈量结果
 * 与换行行序列翻译成中性指令列表（矩形 / 线 / 文本），坐标一律整数 px、颜色一律 Long
 * 0xAARRGGBB，ui2 侧自行翻译为平台绘制调用，core 不关心落地画笔、字体与皮肤取色。
 */

/** 文本对齐方式：指令层只给锚点，实际排版宽度由接线层度量后归位。 */
enum class TextAlign { Start, Center, End }

/** 中性绘制指令封闭集合；坐标相对卡片左上角，整数 px；颜色为 0xAARRGGBB 长整数。 */
sealed class DrawCommand {

    /** 填充矩形；[color] 为 0xAARRGGBB。 */
    data class DrawRect(
        val x: Int, val y: Int, val width: Int, val height: Int, val color: Long,
    ) : DrawCommand()

    /** 线段；[strokePx] 线宽（px），[color] 为 0xAARRGGBB。 */
    data class DrawLine(
        val x1: Int, val y1: Int, val x2: Int, val y2: Int,
        val color: Long, val strokePx: Int,
    ) : DrawCommand()

    /** 文本落位；[y] 为文本顶边，[text] 已切行不再换行，[color] 为 0xAARRGGBB。 */
    data class DrawText(
        val x: Int, val y: Int, val text: String,
        val color: Long, val sizePx: Int, val align: TextAlign,
    ) : DrawCommand()
}

/** 指令组装入口：版式 + 文本序列 → 有序中性指令列表；不访问画布，不改写入参。 */
object CardCommandBuilder {

    /** 绢帛底色（0xAARRGGBB）。 */
    const val COLOR_PAPER: Long = 0xFFF7F1E3L

    /** 正文墨色（0xAARRGGBB）。 */
    const val COLOR_INK: Long = 0xFF2B2620L

    /** 暖金分隔色（0xAARRGGBB）。 */
    const val COLOR_GOLD: Long = 0xFFB8893BL

    /** 出处次级墨色（0xAARRGGBB）。 */
    const val COLOR_MUTED: Long = 0xFF6E6355L

    /** 首行缩进（px）：对应 [TextWrap.INDENT_UNITS] 两个汉字身。 */
    const val INDENT_PX: Int = 16

    /** 书名 / 正文 / 出处指令字号（px），与单行高同值口径。 */
    const val TITLE_SIZE_PX: Int = CardPlates.TITLE_LINE_PX
    const val BODY_SIZE_PX: Int = CardPlates.BODY_LINE_PX
    const val FOOTER_SIZE_PX: Int = CardPlates.FOOTER_LINE_PX

    /**
     * 组装指令序列：首条恒为满卡面底色矩形；书名 / 正文行 / 出处分隔线与落款依次追加；
     * 空文本段不产生对应指令。
     * @param plate 已丈量版式。
     * @param title 书名字符串；空白不产出书名指令。
     * @param bodyLines 正文换行行序列（来自 [TextWrap.wrap]）。
     * @param footer 出处落款；空白不产出行与文本指令。
     */
    fun build(
        plate: CardPlate,
        title: String,
        bodyLines: List<WrappedLine>,
        footer: String,
    ): List<DrawCommand> {
        val cmds = mutableListOf<DrawCommand>()
        cmds += DrawCommand.DrawRect(0, 0, plate.widthPx, plate.heightPx, COLOR_PAPER)

        if (title.isNotEmpty()) {
            cmds += DrawCommand.DrawText(
                plate.paddingPx, plate.paddingPx, title,
                COLOR_INK, TITLE_SIZE_PX, TextAlign.Start,
            )
        }

        var y = plate.bodyTopPx
        for (line in bodyLines) {
            if (line.text.isEmpty()) continue
            val x = plate.paddingPx + if (line.isFirst) INDENT_PX else 0
            cmds += DrawCommand.DrawText(x, y, line.text, COLOR_INK, BODY_SIZE_PX, TextAlign.Start)
            y += CardPlates.BODY_LINE_PX
        }

        if (footer.isNotEmpty()) {
            cmds += DrawCommand.DrawLine(
                plate.paddingPx, plate.footerTopPx,
                plate.widthPx - plate.paddingPx, plate.footerTopPx,
                COLOR_GOLD, 1,
            )
            cmds += DrawCommand.DrawText(
                plate.paddingPx, plate.footerTopPx + 4, footer,
                COLOR_MUTED, FOOTER_SIZE_PX, TextAlign.Start,
            )
        }
        return cmds
    }
}
