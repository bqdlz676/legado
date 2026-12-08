package io.legado.app.help

/**
 * 章节正文改动后找回手动高亮区间。
 * 为什么靠锚点文字找回：正文重排后下标会漂移，死记原下标会错位；用选中时的文字片段在新文本里定位更稳。
 */
object HighlightAnchor {

    /** 高亮区间起止；保存原始下标，锚点找回失败时回退原区间。 */
    data class Anchor(val start: Int, val end: Int)

    /**
     * 按锚点文字在新文本里重新定位区间；找不到返回 null，重复短语缺上下文则回退原区间。
     * 为什么不擅动重复短语：同一短语出现多次又无周边上下文，无法判断该落哪一处，保留原区间比乱跳安全。
     */
    fun reanchor(text: String, start: Int, end: Int, bookText: String): Anchor? {
        // Image and HTML selections can use a different display-text width.
        if (bookText.isEmpty() || end - start != bookText.length) return Anchor(start, end)
        if (text.isEmpty()) return null
        if (start in 0..text.length - bookText.length && text.startsWith(bookText, start)) {
            return Anchor(start, start + bookText.length)
        }
        val hit = text.indexOf(bookText)
        if (hit < 0) return null
        // Moving between repeated phrases is unsafe without surrounding context.
        if (text.indexOf(bookText, hit + 1) >= 0) return Anchor(start, end)
        return Anchor(hit, hit + bookText.length)
    }

    /**
     * 跳转定位取找回后的起点；找回失败回退原下标。
     * 为什么回退原下标：锚点片段已不在正文里时，跳转不跑偏到别处，保持用户原点击位置。
     */
    fun jumpPos(text: String, start: Int, bookText: String): Int {
        if (bookText.isEmpty()) return start
        return reanchor(text, start, start + bookText.length, bookText)?.start ?: start
    }
}
