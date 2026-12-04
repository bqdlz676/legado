package io.legado.app.core.a2.quotex2

/**
 * 摘录出处：书名 + 章节 + 页码三要素。
 *
 * @param bookTitle 书名；空白判 invalid
 * @param chapter 章节；空白判 invalid
 * @param page 页码；可空，缺页码标 noPage 仍可用
 * @param noPage 页码缺失；定位不到具体页，但出处主体仍成立
 * @param invalid 书名或章节缺失；出处不可用
 */
data class Attach(
    val bookTitle: String,
    val chapter: String,
    val page: String?,
    val noPage: Boolean,
    val invalid: Boolean,
) {

    /** 出处可挂到摘录上的条件：主体两要素齐全；缺页码不构成拒收。 */
    val usable: Boolean get() = !invalid

    companion object {

        /**
         * 由三要素构造出处。
         *
         * 为什么页码可缺而书名章节不可缺：没有书名章节无法回源定位，出处形同虚设；
         * 页码是精确定位项，电子书章节内检索可补，缺它只降精度不废出处。
         */
        fun of(title: String?, chapter: String?, page: String?): Attach {
            val book = title?.trim().orEmpty()
            val chap = chapter?.trim().orEmpty()
            val pg = page?.trim().orEmpty().ifEmpty { null }
            val invalid = book.isEmpty() || chap.isEmpty()
            return Attach(
                bookTitle = book,
                chapter = chap,
                page = pg,
                noPage = pg == null,
                invalid = invalid,
            )
        }
    }
}
