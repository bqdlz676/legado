package io.legado.app.ui.book.read.ink

/**
 * 剪贴板摘录格式三态。
 *
 * - [PLAIN]：纯文本，选区原文原样入剪贴板；
 * - [WITH_SOURCE]：原文 + 「—— 出处」尾行（` · ` 分段）；
 * - [MARKDOWN]：逐行 `> ` 引用块 + 空行 + 「— 出处」行（空格分段）。
 */
enum class ClipFormat { PLAIN, WITH_SOURCE, MARKDOWN }

/**
 * 选区摘录剪贴板文本格式化器（纯 JVM，仅依赖 kotlin.*，不读 `ReadBook`、不触 Android 剪贴板）。
 *
 * 出处段顺序：`《书名》` → 作者 → 章名 → `第N页`；任一来源为空则跳过该段。
 * 全部出处段均缺省时，不加尾行 / 出处行，正文原样返回。
 */
object InkClipText {

    /**
     * @param text 选区原文（可含 \n，必须是原文切片，不得 trim / 不得合并空行）
     * @param bookName 书名；空串则不写书名段
     * @param author 作者；空串则省略
     * @param chapterTitle 章名；空串则省略
     * @param page 页码（1 起）；<=0 视为未知，省略
     */
    fun format(
        f: ClipFormat,
        text: String,
        bookName: String,
        author: String,
        chapterTitle: String,
        page: Int,
    ): String = when (f) {
        ClipFormat.PLAIN -> text
        ClipFormat.WITH_SOURCE -> withSource(text, bookName, author, chapterTitle, page)
        ClipFormat.MARKDOWN -> markdown(text, bookName, author, chapterTitle, page)
    }

    /** 出处段拼装：非空段才入列；顺序 书名号书名 → 作者 → 章名 → 页码。 */
    private fun sourceSegments(
        bookName: String,
        author: String,
        chapterTitle: String,
        page: Int,
    ): List<String> {
        val segments = mutableListOf<String>()
        if (bookName.isNotEmpty()) segments += "《$bookName》"
        if (author.isNotEmpty()) segments += author
        if (chapterTitle.isNotEmpty()) segments += chapterTitle
        if (page > 0) segments += "第${page}页"
        return segments
    }

    /** 带出处：原文 + 换行 + 「—— 段A · 段B …」；出处段全空时原文原样返回。 */
    private fun withSource(
        text: String,
        bookName: String,
        author: String,
        chapterTitle: String,
        page: Int,
    ): String {
        val segments = sourceSegments(bookName, author, chapterTitle, page)
        if (segments.isEmpty()) return text
        return text + "\n—— " + segments.joinToString(" · ")
    }

    /** Markdown 引用：逐行加 `> `（空行同样加），空一行后出处行；出处全空时只留引用块。 */
    private fun markdown(
        text: String,
        bookName: String,
        author: String,
        chapterTitle: String,
        page: Int,
    ): String {
        val quoted = text.split('\n').joinToString("\n") { "> $it" }
        val segments = sourceSegments(bookName, author, chapterTitle, page)
        if (segments.isEmpty()) return quoted
        return quoted + "\n\n— " + segments.joinToString(" ")
    }
}
