package io.legado.app.core.text.layout.style

/**
 * 样式作用域：全局 → 书 → 章 → 段 → 行内，由低到高。
 *
 * 〔为什么把次序写进枚举〕层叠优先级不依赖调用方传入顺序；作用域本身携带 priority，
 * 链内条目可任意拼装，只有同作用域内的并列条目才按先后填记冲突。
 */
enum class StyleScope(val priority: Int) {
    GLOBAL(0),
    BOOK(1),
    CHAPTER(2),
    PARAGRAPH(3),
    INLINE(4);

    companion object {
        /** 由低到高的标准层叠序；[StyleCascade] 按它判定覆盖关系。 */
        val CascadeOrder: List<StyleScope> = entries.sortedBy { it.priority }
    }
}

/**
 * 一层已归属作用域的样式条目；一条样式链由若干 [StyleLayer] 组成。
 *
 * @param scope 本条目所属作用域。
 * @param style 本层提供的可空样式；null 字段视为不参与覆盖。
 */
data class StyleLayer(
    val scope: StyleScope,
    val style: ParagraphStyle,
)
