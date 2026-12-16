package io.legado.app.core.text.layout.linebreak

/**
 * 断点类型：标记一行在何处收束、以何种方式收束。
 *
 * [at] 为该行末字符在原文中的半开上界（不含）；行文本由
 * `source.substring(start, at)` 直摘，不补不删。
 */
sealed class BreakCandidate {

    /** 断点在原文中的半开上界。 */
    abstract val at: Int

    /**
     * 软断点：自然换行机会（汉字之间、空白之后、词单元之后），排版可在此折行。
     */
    data class Soft(override val at: Int) : BreakCandidate()

    /**
     * 硬边界：不可拆单元（西文词、数字串）的整体边界；单元内部不产生断点，
     * 折行只能落在单元之后。
     */
    data class Hard(override val at: Int) : BreakCandidate()

    /**
     * 强制断点：显式换行符 `\n` 产生的行界；不受版心宽约束，优先级高于一切
     * 软 / 硬折行。
     */
    data class Forced(override val at: Int) : BreakCandidate()

    /**
     * 紧急硬切：当前行内找不到任何合法断点，单个不可拆单元宽超版心，按宽硬切
     * 并打标；上层据此提示「不可断单元过长」，可回退调宽或上层分词。
     */
    data class Emergency(override val at: Int) : BreakCandidate()
}
