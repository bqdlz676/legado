package io.legado.app.core.index.toc.nav

/**
 * 书签与已读标记在目录行的叠加纯规则内核。
 *
 * 为什么归 core/index：标记叠加是给定条目表与两组章序集合后的纯集合裁决，可在纯 JVM 下单测；
 * 本件不读时钟 / 网络、不写库，不引用平台包与视觉层包。标记写入、云同步归接线层。
 *
 * 〔口径冻结 · 禁与折叠冲突〕
 * - 标记只挂章序，不挂行可见性：折叠隐藏某章子树时，子章的已读 / 书签标记原样保留，展开后
 *   仍在；本件不读取、不修改任何折叠集合，折叠层也不清空标记。
 * - 已读与书签是两个独立布尔：同一章可同时已读且挂书签，互不覆盖、互不排斥。
 * - 集合内章序在条目表中不存在：不补行、不补标记；条目表内章序不在集合：标记为未读 / 未书签。
 * - 章序 < 0 视为非法回源键，加入集合时忽略；空表返回空标记列表，禁 `null` 兜底。
 */
object TocMark {

    /**
     * 行标记（不可变）。
     *
     * @param chapterNo 对应条目章序回源键。
     * @param read 是否已读。
     * @param bookmarked 是否挂书签。
     */
    data class RowMark(
        val chapterNo: Int,
        val read: Boolean,
        val bookmarked: Boolean,
    )

    /**
     * 叠加门面：按条目表顺序逐条出标记；两组集合各自独立判定。
     * 本函数纯：不就地改动入参集合，同输入两次调用标记序列逐条一致。
     */
    fun overlay(
        items: List<TocCursor.NavChapter>,
        readChapterNos: Set<Int>,
        bookmarkChapterNos: Set<Int>,
    ): List<RowMark> {
        val read = readChapterNos.filter { it >= 0 }.toSet()
        val marks = bookmarkChapterNos.filter { it >= 0 }.toSet()
        return items.map { item ->
            RowMark(
                chapterNo = item.chapterNo,
                read = item.chapterNo in read,
                bookmarked = item.chapterNo in marks,
            )
        }
    }

    /**
     * 按章序回查标记：折叠过滤掉可见行后，接线层仍可用章序从全量标记表取回原标记；
     * 查不到返回 null（非法章序同样返回 null）。
     */
    fun markFor(chapterNo: Int, marks: List<RowMark>): RowMark? {
        if (chapterNo < 0) return null
        return marks.firstOrNull { it.chapterNo == chapterNo }
    }
}
