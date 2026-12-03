package io.legado.app.core.lexicon.allusion

/**
 * 典故条目：典面回查后的出典锚载体。
 *
 * 可空字段显式 null 语义：本单只解析典面 ↔ 典故两张关系表，表里没有释义 / 出典书 /
 * 出典行号 / 引文列，这些槽位一律先落 null，由后续义项层、出典正排层回填；
 * 索引层不补造事实（对齐 R1 纪律：不补释义、不造出处）。
 *
 * @property id 稳定主键，`al:#####`；关系表首列。
 * @property name 典故词形（条目正名）；同一 id 多行以首条非空为准。
 * @property meaning 一句话释义；本表无释义列，本层恒 null，待义项层回填。
 * @property sourceBook 出典书名；本表无出处列，本层恒 null，待出典正排层回填。
 * @property sourceLine 出典行号；本表无行号列，本层恒 null。
 * @property sourceQuote 出典引文；本表无引文列，本层恒 null。
 * @property tags 行级溯源标签：match_type / confidence / 来源桶，首现序去重；非空表。
 */
data class Allusion(
    val id: String,
    val name: String,
    val meaning: String? = null,
    val sourceBook: String? = null,
    val sourceLine: Int? = null,
    val sourceQuote: String? = null,
    val tags: List<String> = emptyList(),
) {
    /** 出典锚齐全度：sourceBook / sourceLine / sourceQuote 三项非空计数；排序层用。 */
    val anchorCompleteness: Int
        get() = (if (sourceBook != null) 1 else 0) +
            (if (sourceLine != null) 1 else 0) +
            (if (sourceQuote != null) 1 else 0)
}
