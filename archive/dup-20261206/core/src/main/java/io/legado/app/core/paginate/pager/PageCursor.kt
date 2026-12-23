package io.legado.app.core.paginate.pager

/**
 * 页表游标：在不可变 [PageSlice] 表上维护当前位置，提供前后翻页 / 跳转 / 末页判定。
 *
 * 〔边界〕首尾不越界：已在首页时 [prev] 返回 `null` 并停在首页；已在末页时 [next]
 * 返回 `null` 并停在末页；[jump] 目标越界返回 `null` 且不改动当前位置。空页表所有
 * 取值方法返回 `null`，[isLast] 为 `false`，不抛越界异常。
 *
 * 〔纯度〕游标只持有下标与只读页表引用，不读 IO / 时钟；翻页不改页表内容。
 */
class PageCursor(private val pages: List<PageSlice>) {

    /** 当前页下标；空表保持 0，取值时由 [getOrNull] 兜底。 */
    private var index: Int = 0

    /** 当前页切片；空表返回 `null`。 */
    fun current(): PageSlice? = pages.getOrNull(index)

    /** 翻到下一页；已在末页返回 `null`，位置不动。 */
    fun next(): PageSlice? {
        if (index >= pages.lastIndex) return null
        index += 1
        return pages[index]
    }

    /** 翻到上一页；已在首页返回 `null`，位置不动。 */
    fun prev(): PageSlice? {
        if (index <= 0) return null
        index -= 1
        return pages[index]
    }

    /**
     * 跳转到指定页序号；越界返回 `null`，当前位置不动。
     *
     * @param target 目标页序号（0 起始）
     */
    fun jump(target: Int): PageSlice? {
        val slice = pages.getOrNull(target) ?: return null
        index = target
        return slice
    }

    /** 是否停在末页；空表为 `false`。 */
    fun isLast(): Boolean = pages.isNotEmpty() && index == pages.lastIndex
}
