package io.legado.app.core.text.layout.excerpt

/**
 * 书摘排序口径：按时间 / 章节 / 字数三种主键。
 *
 * 为什么主键收敛成枚举：排序口径是导出层可切换的用户选项，散字符串比较会让「同口径不同写法」
 * 在回执里对不上账；枚举穷尽三态，新增口径必须改本件，避免调用方各自拼比较器。
 */
enum class MarkOrder {

    /** 按划线时刻升序：先划的在前；同刻落兜底键。 */
    BY_TIME,

    /** 按章节升序，章内按字位升序：导出书摘按阅读顺序回源定位。 */
    BY_CHAPTER,

    /** 按覆盖字数降序：长摘录在前；同长按章节、字位兜底。 */
    BY_LENGTH,
}

/**
 * 划线排序：三种主键之外，同键一律用 `(chapterIndex, charStart, charEnd, createdAt)` 兜底，
 * 保证任意两条都有确定先后，结果是全序且稳定，不依赖入参原始顺序。
 */
object MarkSort {

    fun sort(marks: List<Mark>, order: MarkOrder): List<Mark> {
        val comparator = when (order) {
            MarkOrder.BY_TIME -> compareBy(
                { it.createdAt },
                { it.chapterIndex },
                { it.charStart },
                { it.charEnd },
            )
            MarkOrder.BY_CHAPTER -> compareBy(
                { it.chapterIndex },
                { it.charStart },
                { it.charEnd },
                { it.createdAt },
            )
            MarkOrder.BY_LENGTH -> compareByDescending<Mark> { it.length }
                .thenBy { it.chapterIndex }
                .thenBy { it.charStart }
                .thenBy { it.charEnd }
        }
        return marks.sortedWith(comparator)
    }
}
