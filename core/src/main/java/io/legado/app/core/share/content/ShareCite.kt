package io.legado.app.core.share.content

/**
 * 出处行生成：书名 · 章节 · 进度三段拼接；缺字段逐段回落，不产出空行 / 空分隔符。
 *
 * 为什么归 core：出处人话渲染是纯字符串规则，不碰存储 / 网络 / UI；本件不读时钟、
 * 不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸机械判红）。
 * 章节口径对齐 `core/annotate/AnnotationExport`：章节序号 0 起始，有章标题优先用标题，
 * 无标题把序号翻成「第 N 章」；本件不重写批注锚定 / 去重逻辑，只消费已钉稳的摘录字段。
 *
 * 〔口径冻结〕
 * - 三段各自独立判空：书名空白 → 不出书名段；章节序号 < 0 且标题空白 → 不出章节段；
 *   进度标签空白 → 不出进度段；任一段缺失都不留悬挂的「 · 」分隔符。
 * - 三段全缺返回空串；调用方（排版件）见空串即整行省略，不补「出处：」占位行。
 * - 进度只收人话标签（如「第 12 页 / 共 40 页」「62%」），本件不做页码 / 百分比换算；
 *   换算归阅读进度层，缺标签按缺失回落。
 */
object ShareCite {

    /** 段间分隔符；只在两段都非空时插入，首尾不悬挂。 */
    private const val SEPARATOR: String = " · "

    /** 书名包裹括号；书名段统一用书名号，避免与章节段视觉混淆。 */
    private const val BOOK_OPEN: String = "《"
    private const val BOOK_CLOSE: String = "》"

    /**
     * 渲染出处行；入参全空时返回空串。
     *
     * 纯函数、确定性：同一入参两次调用结果逐字符一致；不改动入参字符串。
     *
     * @param bookTitle 书名；空白省略书名段。
     * @param chapterIndex 章节序号（0 起始）；负数视为章节缺失。
     * @param chapterTitle 章标题；非空优先于序号兜底。
     * @param progressLabel 进度人话标签；空白省略进度段。
     */
    fun render(
        bookTitle: String,
        chapterIndex: Int,
        chapterTitle: String,
        progressLabel: String,
    ): String {
        val segments = mutableListOf<String>()
        if (bookTitle.isNotBlank()) {
            segments += BOOK_OPEN + bookTitle.trim() + BOOK_CLOSE
        }
        renderChapter(chapterIndex, chapterTitle)?.let { segments += it }
        if (progressLabel.isNotBlank()) {
            segments += progressLabel.trim()
        }
        return segments.joinToString(SEPARATOR)
    }

    /**
     * 章节段：标题非空用标题；空标题把 0 起始序号翻成「第 N 章」；序号非法返 `null`。
     * 序号为负视为脏数据回落省略章节段，不渲染「第零章」——0 是合法序号（首章）。
     */
    private fun renderChapter(chapterIndex: Int, chapterTitle: String): String? {
        if (chapterTitle.isNotBlank()) return chapterTitle.trim()
        if (chapterIndex < 0) return null
        return "第" + chineseNumeral(chapterIndex + 1) + "章"
    }

    /** 小序号转中文数字：1→一 … 99→九十九；超出范围退回阿拉伯数字，不硬凑生造读法。 */
    private fun chineseNumeral(n: Int): String {
        if (n <= 0) return n.toString()
        val digits = "零一二三四五六七八九"
        if (n < 10) return digits[n].toString()
        if (n < 20) return "十" + if (n % 10 == 0) "" else digits[n % 10]
        val tens = n / 10
        val ones = n % 10
        if (tens > 9) return n.toString()
        return digits[tens] + "十" + if (ones == 0) "" else digits[ones]
    }
}
