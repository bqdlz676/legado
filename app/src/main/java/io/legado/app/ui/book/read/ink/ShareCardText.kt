package io.legado.app.ui.book.read.ink

/**
 * 落文 · 书摘分享卡文本（D20，长计划 N-019 的纯逻辑部分）。
 *
 * 为什么把「拼一张分享卡上的字」单独抽出来：分享卡是会被截图外传的东西，
 * 它的四要素（书名 / 章名 / 原文 / 日期）与截断规则一旦写死在 Composable 里，
 * 就没法逐条验收，也没法在无 Android 环境下测。
 *
 * 不取系统时间：日期由调用方传入（阅读进度里的时间戳），本件保持纯函数、可复现。
 */
data class ShareCardData(
    val bookName: String,
    val chapterTitle: String,
    val excerpt: String,
    val dateText: String,
    /** 原文是否被截断（UI 据此决定是否加「…」与「全文」入口）。 */
    val truncated: Boolean,
)

object ShareCardText {

    /** 原文上限字数：卡片竖版宽 1080 时 120 字正好排满且不被系统分享预览裁掉。 */
    const val MAX_EXCERPT_CHARS = 120

    const val FALLBACK_BOOK = "未命名书籍"
    const val FALLBACK_CHAPTER = "未命名章节"
    const val FALLBACK_DATE = "日期未记"

    /**
     * 构造分享卡文本。
     *
     * 兜底口径（每一种都对应一次实测会遇到的情况）：
     * - 书名为空 → 「未命名书籍」（导入的书常见无名）；
     * - 章名为空 → 「未命名章节」；
     * - 原文为空或纯空白 → 返回 null，调用方据此禁用分享入口（不许分享一张只有标题的空卡）；
     * - 原文超长 → 按 [MAX_EXCERPT_CHARS] 截断并置 truncated=true；
     * - 日期空 → 「日期未记」（老书摘没有时间戳，不许显示 1970）。
     */
    fun build(
        bookName: String?,
        chapterTitle: String?,
        excerpt: String?,
        dateText: String?,
        maxChars: Int = MAX_EXCERPT_CHARS,
    ): ShareCardData? {
        val body = excerpt?.trim().orEmpty()
        if (body.isEmpty()) return null
        val limit = maxChars.coerceAtLeast(1)
        val truncated = body.length > limit
        return ShareCardData(
            bookName = bookName?.trim().takeUnless { it.isNullOrEmpty() } ?: FALLBACK_BOOK,
            chapterTitle = chapterTitle?.trim().takeUnless { it.isNullOrEmpty() } ?: FALLBACK_CHAPTER,
            excerpt = if (truncated) body.take(limit) + "…" else body,
            dateText = dateText?.trim().takeUnless { it.isNullOrEmpty() } ?: FALLBACK_DATE,
            truncated = truncated,
        )
    }

    /**
     * 卡片正文四行拼装（书名 / 章名 / 原文 / 日期），供纯文本分享与单测使用。
     * 为什么保留纯文本形态：没有图片通道时（无障碍、剪贴板）也要能分享出去，不许只有图一条路。
     */
    fun toPlainText(data: ShareCardData): String = buildString {
        append("《").append(data.bookName).append("》")
        append('\n').append(data.chapterTitle)
        append('\n').append(data.excerpt)
        append('\n').append(data.dateText)
    }
}
