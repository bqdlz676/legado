package io.legado.app.core.library.validate

import io.legado.app.core.library.model.BookMeta

/**
 * 书库重复书识别：按「标题 + 作者」归一化后分组，组内 ≥2 才输出。
 *
 * 归一化口径（三步，顺序固定）：
 * 1. **全角转半角**：全角拉丁字母/数字/符号（U+FF01..U+FF5E）按偏移折回 ASCII 半角，
 *    全角空格（U+3000）折普通空格；
 * 2. **去空白**：剔除所有空白字符（含折过来的空格）；
 * 3. **忽略大小写**：统一小写后拼组键。
 *
 * 为什么归一化必须处理全角：中文站点录入常混全角字母数字与全角空格（如作者名里的
 * 全角拉丁字母、书名号内全角间隔），不折半角就会把同一本书拆成两组，去重清单漏报；
 * 忽略大小写同理，英文书名/作者存在大小写混录。本件只做字符级规整，不做繁简转换、
 * 不做书名号剥除，那是更上游的文本规整职责。
 *
 * 输出确定性：组内 id 升序；外层键按归一化串升序落入 LinkedHashMap，同输入两次结果逐序一致。
 */
fun findDuplicates(books: List<BookMeta>): Map<String, List<String>> {
    val byKey = LinkedHashMap<String, MutableList<String>>()
    for (book in books) {
        val key = normalize(book.title, book.author)
        byKey.getOrPut(key) { mutableListOf() }.add(book.id)
    }

    val out = LinkedHashMap<String, List<String>>()
    for (key in byKey.keys.sorted()) {
        val ids = byKey.getValue(key).sorted()
        if (ids.size >= 2) {
            out[key] = ids
        }
    }
    return out
}

/** 拼归一化组键：折半角 → 去空白 → 小写，标题与作者之间用全角竖线分隔，避免互相串键。 */
private fun normalize(title: String, author: String): String {
    val t = halfWidth(title).filterNot { it.isWhitespace() }.lowercase()
    val a = halfWidth(author).filterNot { it.isWhitespace() }.lowercase()
    return "$t｜$a"
}

/** 全角字符折半角：U+FF01..U+FF5E 减 0xFEE0 回到 ASCII；U+3000 折普通空格；其余原样保留。 */
private fun halfWidth(raw: String): String = buildString(raw.length) {
    for (ch in raw) {
        val code = ch.code
        when (code) {
            in FULLWIDTH_FIRST..FULLWIDTH_LAST -> append(Char(code - FULLWIDTH_OFFSET))
            FULLWIDTH_SPACE -> append(' ')
            else -> append(ch)
        }
    }
}

private const val FULLWIDTH_FIRST: Int = 0xFF01
private const val FULLWIDTH_LAST: Int = 0xFF5E
private const val FULLWIDTH_OFFSET: Int = 0xFEE0
private const val FULLWIDTH_SPACE: Int = 0x3000
