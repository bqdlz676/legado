package io.legado.app.core.text.layout.reflow

/**
 * 某一版式下的阅读位置：页序 + 页内行号 + 回收正文锚。
 *
 * 为什么位置同时带页/行与锚：渲染层只认页/行，切版回落只认锚；双向互逆在
 * [Locator] 内收口，上游不必自己做 页行↔锚 换算。
 */
data class Locator(
    val pageOrdinal: Int,
    val lineInPage: Int,
    val anchor: TextAnchor,
) {

    companion object {
        /** 位置 → 锚：直接回收位置携带的正文锚，不做页行反推。 */
        fun anchorOf(locator: Locator): TextAnchor = locator.anchor

        /**
         * 锚 → 位置：按版式映射表把锚落到页与行。
         *
         * 段不存在时返回章首位置（page 0 / line 0），由上层 [ReflowKeep] 标 chapterOnly；
         * 本方法不判回落标记，只做纯映射。段跨页时按段首行 + 段内行号累计回绕到后续页。
         */
        fun locatorOf(anchor: TextAnchor, layout: ReflowLayoutModel): Locator {
            val p = anchor.paragraphIndex
            if (p < 0 || p >= layout.paragraphCount() || layout.paragraphStartPage(p) < 0) {
                return Locator(pageOrdinal = 0, lineInPage = 0, anchor = anchor)
            }
            val linesPerPage = layout.linesPerPage().coerceAtLeast(1)
            val startPage = layout.paragraphStartPage(p)
            val startLine = layout.paragraphStartLineInPage(p).coerceAtLeast(0)
            val relLine = layout.lineInParagraph(p, anchor.charOffsetInParagraph).coerceAtLeast(0)
            val totalLine = startLine + relLine
            val page = startPage + totalLine / linesPerPage
            val lineInPage = totalLine % linesPerPage
            return Locator(pageOrdinal = page, lineInPage = lineInPage, anchor = anchor)
        }
    }
}

/**
 * 版式映射表（注入）：把正文锚翻译成该版式下的页与行。
 *
 * 为什么用接口而不是具体表：版式来源可以是分页器产物、竖排折行结果、横排重排结果，
 * 本层只依赖「段行数 / 每页行数 / 段首页 / 段内行表」四件事实，不持有排版引擎引用。
 */
interface ReflowLayoutModel {

    /** 本章段数；段索引越界时 [paragraphStartPage] 返回 -1 供回落判定。 */
    fun paragraphCount(): Int

    /** 段在该版式下占行数。 */
    fun paragraphLines(paragraphIndex: Int): Int

    /** 每页可容纳行数；页内行号上限为 linesPerPage()-1。 */
    fun linesPerPage(): Int

    /** 段首行所在页序（0-based）；段不存在返回 -1。 */
    fun paragraphStartPage(paragraphIndex: Int): Int

    /** 段首行在其页内的行序号（0-based）；段不存在返回 -1。 */
    fun paragraphStartLineInPage(paragraphIndex: Int): Int

    /**
     * 段内字符偏移对应的段内行号（0-based）。
     * 偏移落在段末行之外时返回超出段行数的行号，由调用方判无效并走回落。
     */
    fun lineInParagraph(paragraphIndex: Int, charOffset: Int): Int
}
