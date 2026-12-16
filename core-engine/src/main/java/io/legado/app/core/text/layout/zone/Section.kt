package io.legado.app.core.text.layout.zone

/**
 * 卷帙部分类别：序、凡例、目录、正文、附录、后记。
 * 六类之外的名称不进本枚举，由 [Section] 回落正文兜底。
 */
enum class SectionKind {
    PREFACE, GUIDE, TOC, BODY, APPENDIX, POSTSCRIPT;

    companion object {
        /** 名称归一：大小写不敏感匹配；查无返 null，交由 [Section] 回落 BODY。 */
        fun parse(raw: String?): SectionKind? =
            values().firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * 卷帙分区规格（不可变纯数据）：一部分的名称、类别、栏数与边距倍率。
 * 本件只做规格归一与非法回落，不算坐标、不画图、不持有绘制对象。
 *
 * 〔回落口径〕
 *  - kind 查无（空串 / 拼错 / 非六类）：判 [invalid]，归 [SectionKind.BODY] 并标 [assumed]——
 *    未知部分先按正文兜底排版，不把内容丢进空白态。
 *  - columns ≤0：判 [invalid]，回落 1 栏并标 [assumed]；栏数不能为 0，否则版心无处落字。
 *  - marginScale ≤0 或非数：判 [invalid]，回落 1.0；倍率为负 / 零会把边距算成反向、吃掉版心，
 *    1.0 即「在框架边距之外不再额外收边」。
 *
 * @property name 部分名（如「序」「凡例」），原样保留。
 * @property kind 归一后类别；未知归 BODY。
 * @property columns 归一后栏数（≥1）。
 * @property marginScale 归一后边距倍率（>0），1.0 为不收边。
 * @property invalid 任一输入非法、已走回落。
 * @property assumed 类别或栏数被本层代填默认值。
 */
data class Section(
    val name: String,
    val kind: SectionKind,
    val columns: Int,
    val marginScale: Double,
    val invalid: Boolean,
    val assumed: Boolean,
) {

    companion object {
        /** 边距倍率缺省：1.0 表示不再额外收进版心。 */
        const val DEFAULT_MARGIN_SCALE: Double = 1.0

        /**
         * 由原始名称、类别串、栏数、倍率拼规格；非法项逐项回落并留痕，回落值不回写输入。
         */
        fun of(name: String, kind: String, columns: Int, marginScale: Double): Section {
            val parsedKind = SectionKind.parse(kind)
            val kindAssumed = parsedKind == null
            val safeKind = parsedKind ?: SectionKind.BODY

            val columnsAssumed = columns <= 0
            val safeColumns = if (columnsAssumed) 1 else columns

            val scaleInvalid = marginScale <= 0.0 || marginScale.isNaN()
            val safeScale = if (scaleInvalid) DEFAULT_MARGIN_SCALE else marginScale

            return Section(
                name = name,
                kind = safeKind,
                columns = safeColumns,
                marginScale = safeScale,
                invalid = kindAssumed || columnsAssumed || scaleInvalid,
                assumed = kindAssumed || columnsAssumed,
            )
        }
    }
}
