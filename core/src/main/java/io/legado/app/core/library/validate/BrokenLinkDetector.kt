package io.legado.app.core.library.validate

import io.legado.app.core.library.model.BookMeta
import io.legado.app.core.library.model.ChapterMeta

/**
 * 断链检测：三类情况判为坏链，返回命中的 bookId 清单。
 *
 * 三判口径（任一命中即入清单，不互斥）：
 * - **无章节**：[chaps] 中查不到该书条目，或条目是空列表；
 * - **章节全空标题**：有章节，但每一章标题去空白后都为空（目录抓取残缺）；
 * - **来源为空**：[BookMeta.sourceUrl] 去空白后为空，无从回源。
 *
 * 为什么只判这三类：正文可达性需要联网请求，core 层不碰 IO；本件只基于本地快照做
 * 结构性判坏，联网探活由接线层另走。返回 id 升序，确定性输出；入参与入参映射不被修改。
 */
fun detectBroken(
    books: List<BookMeta>,
    chaps: Map<String, List<ChapterMeta>>,
): List<String> {
    val broken = mutableListOf<String>()
    for (book in books) {
        val chapters = chaps[book.id]
        val noChapters = chapters == null || chapters.isEmpty()
        val allBlankTitle = chapters != null &&
            chapters.isNotEmpty() &&
            chapters.all { it.title.isBlank() }
        val sourceEmpty = book.sourceUrl.isBlank()

        if (noChapters || allBlankTitle || sourceEmpty) {
            broken += book.id
        }
    }
    return broken.sorted()
}
