package io.legado.app.core.share.target

/**
 * 导出文件名规则：书名_章节_时间戳；非法字符清洗、长度上限内保留时间戳尾段。
 *
 * 为什么归 core：文件名清洗与截断规则是纯字符串函数，不碰文件系统 / 时钟 / UI；
 * 本件不读系统钟（时间戳由入参 [nowMs] 注入）、不读全局状态，不 import `android.*`
 * 与 `io.legado.app.ui.*`（纯度闸机械判红）。落盘与重名冲突归接线层。
 *
 * 〔口径冻结〕
 * - 结构：`书名_章节_时间戳[.扩展名]`；书名 / 章节为空时省略该段，不留连续下划线。
 * - 非法字符（`/ \ : * ? " < > |`）与空白一律替换为 `_`；连续下划线折叠为一个，
 *   首尾下划线剥除。
 * - 总名（不含扩展名）超 [MAX_NAME_LENGTH] 时优先保留时间戳，书名段按余量截断；
 *   时间戳非负，负数按 0 处理。
 * - 扩展名只留字母数字；前导 `.` 自动去除，输出时统一补一个 `.`。
 * - 纯函数、确定性：同一入参两次调用结果逐字符一致。
 */
object FileNameRule {

    /** 文件名主干长度上限（字符，不含扩展名）；超过即按规则截断书名段。 */
    const val MAX_NAME_LENGTH: Int = 80

    /** 文件系统非法字符；出现即替换为下划线，避免落盘路径被切开。 */
    private val ILLEGAL_CHARS: Set<Char> = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /**
     * 拼导出文件名。
     *
     * @param bookTitle 书名段；空白省略。
     * @param chapterTitle 章节段；空白省略。
     * @param nowMs 生成时刻（毫秒时间戳，由接线层注入；负数按 0 处理）。
     * @param ext 扩展名；空白不加扩展名。
     */
    fun build(bookTitle: String, chapterTitle: String, nowMs: Long, ext: String): String {
        val book = clean(bookTitle)
        val chapter = clean(chapterTitle)
        val stamp = nowMs.coerceAtLeast(0).toString()
        val parts = listOf(book, chapter, stamp).filter { it.isNotEmpty() }
        var stem = parts.joinToString("_")
        if (stem.length > MAX_NAME_LENGTH) {
            stem = fitWithinLength(book, chapter, stamp)
        }
        val extension = cleanExt(ext)
        return if (extension.isEmpty()) stem else "$stem.$extension"
    }

    /** 超长兜底：时间戳必留；余量依次塞章节段、书名段，塞不下就只留时间戳。 */
    private fun fitWithinLength(book: String, chapter: String, stamp: String): String {
        var stem = stamp
        if (chapter.isNotEmpty()) {
            val room = MAX_NAME_LENGTH - stamp.length - 1
            if (room >= 1) stem = chapter.take(room) + "_" + stamp
        }
        if (book.isNotEmpty()) {
            val room = MAX_NAME_LENGTH - stem.length - 1
            if (room >= 1) stem = book.take(room) + "_" + stem
        }
        return stem
    }

    /** 清洗单段：非法字符 / 空白换下划线，连续下划线折叠，首尾剥除。 */
    private fun clean(raw: String): String {
        val mapped = raw.trim().map { ch ->
            if (ch in ILLEGAL_CHARS || ch.isWhitespace()) '_' else ch
        }.joinToString("")
        val collapsed = StringBuilder()
        var prev = '_'
        for (ch in mapped) {
            if (ch == '_' && prev == '_') continue
            collapsed.append(ch)
            prev = ch
        }
        return collapsed.toString().trim('_')
    }

    /** 扩展名清洗：去前导点，只留字母数字；空则返空串。 */
    private fun cleanExt(ext: String): String {
        val stripped = ext.trim().removePrefix(".")
        return stripped.filter { it.isLetterOrDigit() }
    }
}
