package io.legado.app.core.text.layout.paraspacing

/**
 * 段落体裁：散文、诗行、列表、标题。未知体裁在 [ParaSpec] 内回落 [ParaKind.PROSE]。
 */
enum class ParaKind { PROSE, VERSE, LIST, HEADING }

/**
 * 段落规格（不可变纯数据）：体裁、段距行数、缩进字数、是否只缩首行。
 *
 * 〔归一钳制口径〕
 *  - 体裁串非四类：判 [invalid]，归 [ParaKind.PROSE] 标 [assumed]；未知体裁不擅自归诗行或标题。
 *  - [gapLines] <0：判 [invalid]，钳到 0 标 [clamped]；负段距会把上段正文拉进本段。
 *  - [indentChars] <0：判 [invalid]，归 0；负缩进把首行推出版心左沿。
 *  - [gapLines] 超可注入上限 [MAX_GAP_LINES]：标 [tooAiry] 并压到上限——段距过大会把一页正文
 *    挤成两段，留白越过分章就不再是排版节奏。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一入参两次构造必得同一字段结果。
 */
data class ParaSpec(
    /** 钳后体裁；未知回落 [ParaKind.PROSE]。 */
    val kind: ParaKind,
    /** 钳后段距行数；负钳 0、超上限压到 [MAX_GAP_LINES]。 */
    val gapLines: Int,
    /** 钳后缩进字数；负归 0。 */
    val indentChars: Int,
    /** true 只缩首行；false 整段每行缩进。 */
    val firstLineOnly: Boolean,
    /** 体裁、段距或缩进维度被兜底归一。 */
    val invalid: Boolean,
    /** 体裁按兜底口径归位。 */
    val assumed: Boolean,
    /** 段距负值被钳到 0。 */
    val clamped: Boolean,
    /** 段距超上限被压到上限。 */
    val tooAiry: Boolean,
) {

    companion object {

        /** 可注入段距行数上限：超过三行的段距已是分章断页，不再是段间留白。 */
        const val MAX_GAP_LINES: Int = 3

        /**
         * 由原始规格拼段落规格；非法维度按口径回落并留痕。
         *
         * @param kindRaw 体裁原文；四类名忽略大小写，其余一律判未知归散文。
         * @param gapLines 段距行数；<0 钳 0 标 [clamped]，超 [MAX_GAP_LINES] 标 [tooAiry] 压上限。
         * @param indentChars 缩进字数；<0 归 0。
         * @param firstLineOnly 是否只缩首行。
         */
        fun of(
            kindRaw: String,
            gapLines: Int,
            indentChars: Int,
            firstLineOnly: Boolean,
        ): ParaSpec {
            val known = ParaKind.entries.firstOrNull {
                it.name.equals(kindRaw, ignoreCase = true)
            }
            val kind = known ?: ParaKind.PROSE
            val assumed = known == null

            val gapNegative = gapLines < 0
            val clamped = gapNegative
            val safeGap = if (gapNegative) 0 else gapLines
            val tooAiry = safeGap > MAX_GAP_LINES
            val finalGap = if (tooAiry) MAX_GAP_LINES else safeGap

            val indentNegative = indentChars < 0
            val safeIndent = if (indentNegative) 0 else indentChars

            return ParaSpec(
                kind = kind,
                gapLines = finalGap,
                indentChars = safeIndent,
                firstLineOnly = firstLineOnly,
                invalid = assumed || gapNegative || indentNegative,
                assumed = assumed,
                clamped = clamped,
                tooAiry = tooAiry,
            )
        }
    }
}
