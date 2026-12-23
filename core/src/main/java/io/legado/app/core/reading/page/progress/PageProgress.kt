package io.legado.app.core.reading.page.progress

/**
 * 单章分页进度：当前页 / 总页数 / 本页首字符下标；构造即夹取。
 *
 * 〔夹取口径〕
 * - totalPages ≤ 0：空章，currentPage 记 0、totalPages 记 0、firstCharIndex 记 0。
 * - currentPage 夹到 `[0, totalPages - 1]`；firstCharIndex 负值夹到 0。
 * - 不可变纯数据，比较 / 换算只读本类字段。
 */
data class PageProgress(
    val currentPage: Int,
    val totalPages: Int,
    val firstCharIndex: Int,
) {

    companion object {
        /** 空章进度：全零，避免 0 被误读成「第 0 页有内容」。 */
        val Empty: PageProgress = PageProgress(0, 0, 0)

        /** 组装并夹取；脏入参贴到最近合法位置，不抛异常。 */
        fun of(currentPage: Int, totalPages: Int, firstCharIndex: Int): PageProgress {
            if (totalPages <= 0) return PageProgress(0, 0, firstCharIndex.coerceAtLeast(0))
            val current = currentPage.coerceIn(0, totalPages - 1)
            val first = firstCharIndex.coerceAtLeast(0)
            return PageProgress(current, totalPages, first)
        }
    }
}
