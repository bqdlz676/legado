package io.legado.app.core.text.layout.style

/**
 * 段落对齐方向。对齐不是数值，层叠时不能按浮点数比大小，先收束成枚举再进覆盖链。
 */
enum class ParagraphAlign {
    LEFT, CENTER, RIGHT, JUSTIFY
}

/**
 * 可层叠的段落样式字段名；层叠、折算、统计三处都按它记账，避免字段名散落成字符串。
 */
enum class StyleField {
    FIRST_LINE_INDENT,
    LEFT_INDENT,
    RIGHT_INDENT,
    LINE_GAP,
    LETTER_GAP,
    ALIGN,
    FONT_SIZE_SCALE,
    SPACE_BEFORE,
    SPACE_AFTER;

    companion object {
        /** 全字段固定次序；遍历与统计口径一致。 */
        val All: List<StyleField> = entries
    }
}

/**
 * 段落样式可空字段集合；null 表示「继承下层」，与显式 0 区分开。
 *
 * 〔为什么全可空〕层叠覆盖只认非空字段：空字段不得把下层已生效的值顶掉；显式 0（顶格、
 * 零间隙）是真实排版意图，必须能从 null 继承态里分出来。缩进/间距以字数为记账单位，
 * 像素折算归 [StyleResolver]，本件不碰字号与字宽。
 */
data class ParagraphStyle(
    val firstLineIndent: Float? = null,
    val leftIndent: Float? = null,
    val rightIndent: Float? = null,
    val lineGap: Float? = null,
    val letterGap: Float? = null,
    val align: ParagraphAlign? = null,
    val fontSizeScale: Float? = null,
    val spaceBefore: Float? = null,
    val spaceAfter: Float? = null,
) {
    /** 按字段取记账值；层叠遍历统一走这一条出口。 */
    fun fieldValue(field: StyleField): Any? = when (field) {
        StyleField.FIRST_LINE_INDENT -> firstLineIndent
        StyleField.LEFT_INDENT -> leftIndent
        StyleField.RIGHT_INDENT -> rightIndent
        StyleField.LINE_GAP -> lineGap
        StyleField.LETTER_GAP -> letterGap
        StyleField.ALIGN -> align
        StyleField.FONT_SIZE_SCALE -> fontSizeScale
        StyleField.SPACE_BEFORE -> spaceBefore
        StyleField.SPACE_AFTER -> spaceAfter
    }

    companion object {
        /** 空样式链兜底：全字段 null，表达「本层不提供任何覆盖」。 */
        val Empty: ParagraphStyle = ParagraphStyle()
    }
}
