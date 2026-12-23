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

    // ── 分享卡背景四档（切片-25:48：纸白 / 暗色 / 护眼 / 宣纸纹理 + 极淡暖金渐变 0.05） ──

    /** 暗色档底色（0xAARRGGBB）：传统深墨褐，近黑不发死，给暖金辉光留余地。 */
    const val COLOR_DARK_BG: Long = 0xFF211D18L

    /** 护眼档底色（0xAARRGGBB）：低饱和浅豆绿，长读不刺眼。 */
    const val COLOR_EYE_CARE_BG: Long = 0xFFE7EBDDL

    /** 宣纸档底色（0xAARRGGBB）：暖米黄宣纸白，较绢帛底再偏一度暖黄。 */
    const val COLOR_XLUAN_BG: Long = 0xFFF4EDD9L

    /** 暗色档正文亮墨（0xAARRGGBB）：暖白偏米，压在深褐底上保可读。 */
    const val COLOR_DARK_INK: Long = 0xFFEDE5D3L

    /** 暗色档出处次级亮墨（0xAARRGGBB）。 */
    const val COLOR_DARK_MUTED: Long = 0xFFB7AB95L

    /** 暗色档暖金提亮（0xAARRGGBB）：深底上金饰需提亮一档，否则发闷。 */
    const val COLOR_DARK_GOLD: Long = 0xFFD9B26AL

    /** 顶部暖金辉光不透明度：规格切片-25:48 给定 opacity 0.05，单源收口，渲染层不得另写 alpha。 */
    const val GOLD_GLOW_ALPHA: Float = 0.05f

    /** 宣纸纹理纤维强度倍率：相对纸白档疏密的系数，1.0 为基准；宣纸档加密经纬线近似宣纸肌理。 */
    const val XLUAN_TEXTURE_STRENGTH: Float = 1.4f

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

    /**
     * 背景档回落：null 或非法值一律归 [ShareCardBackground.PAPER]，调用方不必判空。
     * 为什么需要：旧链路 / 旧存档不带背景档，缺省必须回纸白，不得落暗档或崩。
     */
    fun backgroundOrPaper(raw: ShareCardBackground?): ShareCardBackground =
        raw ?: ShareCardBackground.PAPER

    /**
     * 取一档背景的封闭配色映射；null / 非法回落纸白档。
     * 浅色档（纸白 / 护眼 / 宣纸）文字用墨色与次阶墨；暗色档整组换亮墨与提亮金。
     */
    fun palette(background: ShareCardBackground?): ShareCardPalette =
        when (backgroundOrPaper(background)) {
            ShareCardBackground.PAPER -> ShareCardPalette(
                background = ShareCardBackground.PAPER,
                bg = COLOR_PAPER,
                ink = COLOR_INK,
                muted = COLOR_MUTED,
                gold = COLOR_GOLD,
                textureStrength = 1f,
            )
            ShareCardBackground.DARK -> ShareCardPalette(
                background = ShareCardBackground.DARK,
                bg = COLOR_DARK_BG,
                ink = COLOR_DARK_INK,
                muted = COLOR_DARK_MUTED,
                gold = COLOR_DARK_GOLD,
                textureStrength = 1f,
            )
            ShareCardBackground.EYE_CARE -> ShareCardPalette(
                background = ShareCardBackground.EYE_CARE,
                bg = COLOR_EYE_CARE_BG,
                ink = COLOR_INK,
                muted = COLOR_MUTED,
                gold = COLOR_GOLD,
                textureStrength = 1f,
            )
            ShareCardBackground.XLUAN_TEXTURE -> ShareCardPalette(
                background = ShareCardBackground.XLUAN_TEXTURE,
                bg = COLOR_XLUAN_BG,
                ink = COLOR_INK,
                muted = COLOR_MUTED,
                gold = COLOR_GOLD,
                textureStrength = XLUAN_TEXTURE_STRENGTH,
            )
        }

    /**
     * 指令色按当前档映射：内核指令只发契约四色（墨 / 次阶 / 金 / 纸），渲染层落笔前把文字 /
     * 金饰换成本档可读色；非契约色原样返回，不另造第二套指令色。
     */
    fun resolveTextColor(commandColor: Long, palette: ShareCardPalette): Long = when (commandColor) {
        COLOR_PAPER -> palette.bg
        COLOR_INK -> palette.ink
        COLOR_MUTED -> palette.muted
        COLOR_GOLD -> palette.gold
        else -> commandColor
    }
}

/**
 * 一档背景对应的封闭配色映射（纯数值，不持 Paint / View / Context）。
 * @property background 档位。
 * @property bg 满卡面底色（0xAARRGGBB）。
 * @property ink 书名 / 正文文字色（0xAARRGGBB）。
 * @property muted 出处次级文字色（0xAARRGGBB）。
 * @property gold 暖金饰 / 分隔线 / 金点色（0xAARRGGBB）。
 * @property textureStrength 纤维纹理强度倍率：1.0 基准，>1 加密经纬线。
 */
data class ShareCardPalette(
    val background: ShareCardBackground,
    val bg: Long,
    val ink: Long,
    val muted: Long,
    val gold: Long,
    val textureStrength: Float,
)

/**
 * 分享卡背景封闭档位（切片-25:48）。缺省 / 非法值回落 [ShareCardBackground.PAPER]，
 * 由 [CardCommandBuilder.backgroundOrPaper] 收口。
 */
enum class ShareCardBackground {
    /** 纸白：既有绢帛底 [CardCommandBuilder.COLOR_PAPER]。 */
    PAPER,

    /** 暗色：夜读深墨褐底，配亮文字。 */
    DARK,

    /** 护眼：浅豆沙绿底，配墨色文字。 */
    EYE_CARE,

    /** 宣纸纹理：暖米黄宣纸底，叠加密纤维纹近似宣纸肌理。 */
    XLUAN_TEXTURE,
}
